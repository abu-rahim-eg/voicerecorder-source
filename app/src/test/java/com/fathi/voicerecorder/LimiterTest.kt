package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class LimiterTest {
 private val K=OrderedAudioEffects.Kind.LIMITER
 private val rate=44100
 private fun wav(ch:Array<FloatArray>):File{
  val root=java.nio.file.Files.createTempDirectory("li").toFile();val f=File(root,"s.wav");val n=ch.size;val frames=ch[0].size
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(frames*n*4).order(ByteOrder.LITTLE_ENDIAN)
   for(i in 0 until frames)for(c in 0 until n)b.putFloat(ch[c][i]);raf.write(b.array());WavIO.header(raf,frames.toLong()*n*4,rate,n,32)}
  return f}
 private fun read(f:File):Array<FloatArray>{val info=WavIO.read(f);val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);val n=info.channels;val frames=(info.dataSize/info.frameSize).toInt()
  return Array(n){c->FloatArray(frames){b.getFloat((info.dataOffset+(it*n+c)*4L).toInt())}}}
 private fun amp(x:FloatArray,hz:Double,from:Int,to:Int):Double{var re=0.0;var im=0.0;for(i in from until to){val a=2*PI*hz*i/rate;re+=x[i]*cos(a);im-=x[i]*sin(a)};return 2*sqrt(re*re+im*im)/(to-from)}
 private fun db(v:Double)=20*log10(maxOf(v,1e-12))
 private fun run(ch:Array<FloatArray>,p:Limiter.Parameters):Array<FloatArray>{val f=wav(ch);val o=File(f.parentFile,"o.wav");Limiter.render(f,o,p);return read(o)}
 private fun peak(x:FloatArray,from:Int=0,to:Int=x.size):Double{var m=0.0;for(i in from until to)m=maxOf(m,abs(x[i].toDouble()));return m}
 private fun lin(d:Double)=Math.pow(10.0,d/20)
 /** Quiet tone with a loud burst from 0.5 s to 1.0 s. */
 private fun loud(frames:Int=66150,burst:Double=0.95,base:Double=0.1):FloatArray=FloatArray(frames){val t=it.toDouble()/rate
  ((if(it in 22050 until 44100)burst else base)*sin(2*PI*440*t)).toFloat()}
 private val six=Limiter.Parameters(ceilingDb=-6.0)

 @Test fun ceilingIsHeldAndLengthKept(){
  val x=loud();val y=run(arrayOf(x),six)[0];assertEquals(x.size,y.size)
  assertTrue("peak ${peak(y)}",peak(y)<=lin(-6.0)+1e-4);assertTrue(peak(y,22050,44100)>lin(-6.0)*0.8)}
 @Test fun belowTheCeilingIsTransparentAndAligned(){
  val x=FloatArray(30000){(0.1*sin(2*PI*1000*it/rate)).toFloat()}
  for(look in listOf(0.0,3.0,10.0)){val y=run(arrayOf(x),Limiter.Parameters(lookaheadMs=look))[0];assertEquals(x.size,y.size)
   var worst=0.0;for(i in x.indices)worst=maxOf(worst,abs((x[i]-y[i]).toDouble()));assertTrue("look $look error $worst",worst<1e-5)}}
 @Test fun mixZeroIsIdentityAndHalfIsHalfway(){
  val x=loud();val z=run(arrayOf(x),six.copy(mixPct=0))[0];var worst=0.0;for(i in x.indices)worst=maxOf(worst,abs((x[i]-z[i]).toDouble()));assertTrue(worst<1e-5)
  val full=run(arrayOf(x),six)[0];val half=run(arrayOf(x),six.copy(mixPct=50))[0]
  for(i in 30000..30100)assertEquals(((x[i]+full[i])/2).toDouble(),half[i].toDouble(),1e-4)}
 @Test fun auditionPlaysWhatIsTakenOut(){
  val x=loud();val y=run(arrayOf(x),six)[0];val a=run(arrayOf(x),six.copy(audition=true))[0]
  var worst=0.0;for(i in x.indices)worst=maxOf(worst,abs((x[i]-y[i]-a[i]).toDouble()));assertTrue("worst $worst",worst<1e-4)
  assertTrue(peak(a,0,20000)<1e-4)}
 @Test fun inputGainRaisesAndUnityTakesItBackOff(){
  val x=FloatArray(30000){(0.05*sin(2*PI*1000*it/rate)).toFloat()}
  val up=run(arrayOf(x),Limiter.Parameters(inputGainDb=6.0))[0]
  assertEquals(db(amp(x,1000.0,10000,20000))+6,db(amp(up,1000.0,10000,20000)),0.1)
  val u=run(arrayOf(x),Limiter.Parameters(inputGainDb=6.0,unity=true))[0]
  assertEquals(db(amp(x,1000.0,10000,20000)),db(amp(u,1000.0,10000,20000)),0.1)}
 @Test fun channelLinkSharesTheReduction(){
  val l=loud();val r=FloatArray(l.size){(0.1*sin(2*PI*300*it/rate)).toFloat()}
  val linked=run(arrayOf(l,r),six.copy(linkPct=100))[1];val free=run(arrayOf(l,r),six.copy(linkPct=0))[1]
  assertTrue(db(amp(linked,300.0,30000,40000))<db(amp(r,300.0,30000,40000))-3)
  assertEquals(db(amp(r,300.0,30000,40000)),db(amp(free,300.0,30000,40000)),0.2)}
 @Test fun truePeakCatchesPeaksBetweenSamples(){
  val x=FloatArray(66150){(1.0*sin(2*PI*(rate/4.0)*it/rate+PI/4)).toFloat()}
  val on=run(arrayOf(x),six.copy(truePeak=true,oversample=2,lookaheadMs=3.0))[0];val off=run(arrayOf(x),six.copy(truePeak=false))[0]
  val a=amp(on,rate/4.0,20000,40000);val b=amp(off,rate/4.0,20000,40000)
  assertTrue("on ${db(a)}",a<=lin(-6.0)*1.03);assertTrue("off ${db(b)}",b>lin(-6.0)*1.2)}
 @Test fun ditherLandsOnTheBitGridAndNoiseShapingStillDoes(){
  val x=FloatArray(20000){(0.2*sin(2*PI*500*it/rate)).toFloat()}
  for(p in listOf(Limiter.Parameters(dither=1),Limiter.Parameters(dither=1,noiseShaping=true),Limiter.Parameters(dither=2))){
   val y=run(arrayOf(x),p)[0];val scale=if(p.dither==1)32768.0 else 8388608.0
   for(i in 1000 until 1100){val v=y[i]*scale;assertEquals(Math.rint(v),v,1e-3)}
   var worst=0.0;for(i in x.indices)worst=maxOf(worst,abs((x[i]-y[i]).toDouble()));assertTrue("worst $worst",worst<4.0/scale+1e-6)}}
 @Test fun dcFilterRemovesAnOffset(){
  val x=FloatArray(66150){(0.2+0.1*sin(2*PI*1000*it/rate)).toFloat()}
  val y=run(arrayOf(x),Limiter.Parameters(dcFilter=true))[0];var sum=0.0;for(i in 40000 until 60000)sum+=y[i];assertEquals(0.0,sum/20000,0.01)
  var s2=0.0;for(i in 40000 until 60000)s2+=x[i];assertTrue(s2/20000>0.19)}
 @Test fun midSideKeepsTheCeilingAndNeedsStereo(){
  val l=loud();val r=FloatArray(l.size){(0.5*sin(2*PI*700*it/rate)).toFloat()}
  val y=run(arrayOf(l,r),six.copy(midSide=true))
  assertTrue(peak(y[0])<=lin(-6.0)+1e-4);assertTrue(peak(y[1])<=lin(-6.0)+1e-4)
  try{six.copy(midSide=true).validateFor(rate,1);fail()}catch(_:IllegalArgumentException){}}
 @Test fun everyAlgorithmHoldsTheCeiling(){
  val x=loud(30000);for(a in 0..7){val y=run(arrayOf(x),six.copy(algorithm=a))[0];assertTrue("algo $a ${peak(y)}",peak(y)<=lin(-6.5+if(a==7)0.0 else 0.5)+1e-4)}}
 @Test fun validationRefusesOutOfRange(){
  fun bad(p:Limiter.Parameters){try{p.validate();fail()}catch(_:IllegalArgumentException){}}
  bad(Limiter.Parameters(algorithm=8));bad(Limiter.Parameters(ceilingDb=0.5));bad(Limiter.Parameters(lookaheadMs=10.5));bad(Limiter.Parameters(attackMs=-1.0))
  bad(Limiter.Parameters(releaseMs=5.0));bad(Limiter.Parameters(linkPct=101));bad(Limiter.Parameters(oversample=6));bad(Limiter.Parameters(inputGainDb=25.0))
  bad(Limiter.Parameters(dither=3));bad(Limiter.Parameters(mixPct=101));bad(Limiter.Parameters(ceilingDb=Double.NaN));Limiter.Parameters().validate()}
 @Test fun defaultsMatchTheSpec(){val p=Limiter.Parameters();for(d in SpecControls.limiter)assertEquals(d.id,d.default,SpecControls.limiterValue(p,d.id),1e-9)}
 @Test fun fileRoundTripKeepsEverySetting(){
  val c=OrderedAudioEffects().add(listOf(K));val p=Limiter.Parameters(5,-3.5,false,7.5,2.3,false,250.0,35,true,4,6.5,true,true,true,2,true,60)
  val ch=c.replace(c.items.single().copy(lim=p));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))}
 private fun asV12(b:ByteArray):ByteArray{val old=b.copyOf(b.size-245)+legacyDeesserBytes(Deesser.Legacy());old[7]=12;return old}
 /** Encodes a valid chain, then writes a legacy oversampling number into the stored dynamics block. */
 private fun storedOversampling(c:OrderedAudioEffects,factor:Int):ByteArray{
  val base=c.items.single()
  fun bytes(v:Int)=OrderedEffectsFile.encode(c.replace(base.copy(dynamics=base.dynamics.copy(oversampling=v))))
  val one=bytes(1);val eight=bytes(8);val offset=one.indices.first{one[it]!=eight[it]}
  val out=one.copyOf();out[offset]=factor.toByte();return out}
 @Test fun olderFileLoadsMigratedLimiter(){
  val c=OrderedAudioEffects().add(listOf(K))
  val dyn=DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,ceilingDb=-3.0,lookaheadMs=5.0,attackMs=0.0,releaseMs=150.0,truePeakGuard=true,oversampling=1,mix=0.5)
  val l=OrderedEffectsFile.decode(asV12(storedOversampling(c.replace(c.items.single().copy(dynamics=dyn)),4))).items.single().lim
  assertEquals(-3.0,l.ceilingDb,0.0);assertEquals(5.0,l.lookaheadMs,0.0);assertEquals(0.0,l.attackMs,0.0);assertEquals(150.0,l.releaseMs,0.0);assertFalse(l.autoRelease)
  assertTrue(l.truePeak);assertEquals(2,l.oversample);assertEquals(50,l.mixPct);assertEquals("",l.notice);l.validate()}
 @Test fun olderFileWithOutOfRangeValuesSaysWhatMoved(){
  val c=OrderedAudioEffects().add(listOf(K))
  val l=Limiter.fromLegacy(DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,ceilingDb=-40.0,lookaheadMs=50.0,releaseMs=5.0))
  assertEquals(-30.0,l.ceilingDb,0.0);assertEquals(10.0,l.lookaheadMs,0.0);assertEquals(10.0,l.releaseMs,0.0)
  assertTrue(l.notice,l.notice.startsWith("Limiter opened from an older file"));assertTrue(l.notice.contains("ceiling minus 40 decibels moved to minus 30 decibels"));l.validate()}
 @Test fun olderSaturationOversamplingMapsToOffOrEightTimes(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.SATURATION))
  val four=OrderedEffectsFile.decode(asV12(storedOversampling(c,4))).items.single().dynamics
  assertEquals(8,four.oversampling);assertTrue(four.notice.contains("eight times oversampling"));four.validate(48000)
  val two=OrderedEffectsFile.decode(asV12(storedOversampling(c,2))).items.single().dynamics
  assertEquals(1,two.oversampling);assertTrue(two.notice.contains("oversampling off"));two.validate(48000)
  val already=OrderedEffectsFile.decode(asV12(storedOversampling(c,1))).items.single().dynamics
  assertEquals(1,already.oversampling);assertEquals("",already.notice)
  val eight=OrderedEffectsFile.decode(asV12(storedOversampling(c,8))).items.single().dynamics
  assertEquals(8,eight.oversampling);assertEquals("",eight.notice)}
 @Test fun olderFileOtherKindsGetDefaultLimiter(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));assertEquals(c,OrderedEffectsFile.decode(asV12(OrderedEffectsFile.encode(c))))}
 @Test fun spokenLinesAndSettingOneControl(){
  val d=SpecControls.limiter;assertEquals("allround",d.first{it.id=="algorithm"}.spoken(3.0));assertEquals("4 times",d.first{it.id=="oversample"}.spoken(2.0))
  assertEquals("-1.0 decibels",SpecFormat.apply(d.first{it.id=="ceiling"}.template,-1.0));assertEquals("auto",d.first{it.id=="releaseMode"}.spoken(0.0))
  assertTrue(SpecControls.limiterReadAll(Limiter.Parameters()).startsWith("Reading 17 settings. Algorithm: allround."))
  val q=SpecControls.withLimiter(Limiter.Parameters(notice="x"),"ceiling",-99.0);assertEquals(-30.0,q.ceilingDb,0.0);assertEquals("",q.notice)
  assertFalse(SpecControls.withLimiter(Limiter.Parameters(),"releaseMode",1.0).autoRelease)}
 @Test fun theTableMatchesTheSharedSpecFile(){
  val spec=MiniJson.parse(File("src/test/resources/processors_v1.json").readText()) as Map<*,*>
  val li=(spec["processors"] as List<*>).map{it as Map<*,*>}.first{it["id"]=="limiter"}["controls"] as List<*>
  assertEquals(li.size,SpecControls.limiter.size)
  li.forEachIndexed{i,raw->val c=raw as Map<*,*>;val d=SpecControls.limiter[i]
   assertEquals(c["id"],d.id);assertEquals(c["label"],d.label);assertEquals(c["kind"],d.kind)
   assertEquals(d.id,(c["min"] as Number).toDouble(),d.min,1e-9);assertEquals(d.id,(c["max"] as Number).toDouble(),d.max,1e-9);assertEquals(d.id,(c["default"] as Number).toDouble(),d.default,1e-9)
   assertEquals(d.id,(c["step"] as Number).toDouble(),d.step,1e-9);assertEquals(d.id,(c["page_step"] as Number).toDouble(),d.pageStep,1e-9)
   if(d.kind=="choice")assertEquals(c["choices"],d.choices)
   if(d.kind=="number"){assertEquals(c["spoken_template"],d.template);assertEquals(d.id,((c["spoken_values"] as Map<*,*>)["default"]),d.spoken(d.default))}}}
 @Test fun monoWorks(){val x=loud(30000);val y=run(arrayOf(x),six)[0];assertEquals(x.size,y.size);assertTrue(peak(y)<=lin(-6.0)+1e-4)}
}
