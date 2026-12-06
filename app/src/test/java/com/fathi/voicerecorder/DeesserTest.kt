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

/** The single band de-esser block of file formats 12 and 13, as the older writer made it. */
internal fun legacyDeesserBytes(old:Deesser.Legacy):ByteArray{
 val bytes=java.io.ByteArrayOutputStream();java.io.DataOutputStream(bytes).use{o->
  listOf(old.freqHz,old.thresholdDb,old.ratio,old.maxReductionDb).forEach{o.writeDouble(it)};o.writeUTF(old.detect.name);o.writeBoolean(old.splitBand)
  listOf(old.lowHz,old.highHz,old.lookaheadMs,old.attackMs,old.releaseMs).forEach{o.writeDouble(it)};o.writeInt(old.stereoLinkPct);o.writeBoolean(old.midSide);o.writeBoolean(old.oversample);o.writeBoolean(old.listen);o.writeInt(old.mixPct)}
 return bytes.toByteArray()}

class DeesserTest {
 private val K=OrderedAudioEffects.Kind.DEESSER
 private val rate=44100
 private fun wav(ch:Array<FloatArray>):File{
  val root=java.nio.file.Files.createTempDirectory("de").toFile();val f=File(root,"s.wav");val n=ch.size;val frames=ch[0].size
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(frames*n*4).order(ByteOrder.LITTLE_ENDIAN)
   for(i in 0 until frames)for(c in 0 until n)b.putFloat(ch[c][i]);raf.write(b.array());WavIO.header(raf,frames.toLong()*n*4,rate,n,32)}
  return f}
 private fun read(f:File):Array<FloatArray>{val info=WavIO.read(f);val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);val n=info.channels;val frames=(info.dataSize/info.frameSize).toInt()
  return Array(n){c->FloatArray(frames){b.getFloat((info.dataOffset+(it*n+c)*4L).toInt())}}}
 private fun amp(x:FloatArray,hz:Double,from:Int,to:Int):Double{var re=0.0;var im=0.0;for(i in from until to){val a=2*PI*hz*i/rate;re+=x[i]*cos(a);im-=x[i]*sin(a)};return 2*sqrt(re*re+im*im)/(to-from)}
 private fun db(v:Double)=20*log10(maxOf(v,1e-12))
 /** A steady low tone with a loud burst at the given frequency from 0.5 s to 1.0 s. */
 private fun voice(burstHz:Double=7000.0,frames:Int=66150,burst:Double=0.3,low:Double=0.3):FloatArray=FloatArray(frames){val t=it.toDouble()/rate
  (low*sin(2*PI*200*t)+(if(it in 22050 until 44100)burst*sin(2*PI*burstHz*t) else 0.0)).toFloat()}
 private fun run(ch:Array<FloatArray>,p:Deesser.Parameters):Array<FloatArray>{val f=wav(ch);val o=File(f.parentFile,"o.wav");Deesser.render(f,o,p);return read(o)}
 private val off=Deesser.Target(on=false)
 private val strongS=Deesser.Target(true,7000.0,Deesser.Width.WIDE,-30.0,10.0,20.0)
 private val strongSh=Deesser.Target(true,3500.0,Deesser.Width.WIDE,-30.0,10.0,20.0)
 private val onlyS=Deesser.Parameters(sh=off,s=strongS)
 private val onlySh=Deesser.Parameters(sh=strongSh,s=off)
 private fun same(a:FloatArray,b:FloatArray,tol:Double){var worst=0.0;for(i in a.indices)worst=maxOf(worst,abs((a[i]-b[i]).toDouble()));assertTrue("worst $worst",worst<tol)}

 @Test fun sibilantSLowersTheBurstAndKeepsTheLowTone(){
  val x=voice();val y=run(arrayOf(x),onlyS)[0];assertEquals(x.size,y.size)
  val before=amp(x,7000.0,30000,40000);val after=amp(y,7000.0,30000,40000)
  assertTrue("burst ${db(before)} -> ${db(after)}",db(after)<db(before)-6)
  assertEquals(db(amp(x,200.0,30000,40000)),db(amp(y,200.0,30000,40000)),0.5)}
 @Test fun fullWidthLowersTheWholeSignal(){
  val x=voice();val y=run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(width=Deesser.Width.FULL)))[0]
  assertTrue(db(amp(y,200.0,30000,40000))<db(amp(x,200.0,30000,40000))-6)
  assertTrue(db(amp(y,7000.0,30000,40000))<db(amp(x,7000.0,30000,40000))-6)}
 @Test fun narrowAndWideBothKeepTheLowToneAndNarrowTouchesLess(){
  val x=voice(7000.0);val narrow=run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(width=Deesser.Width.NARROW)))[0]
  assertEquals(db(amp(x,200.0,30000,40000)),db(amp(narrow,200.0,30000,40000)),0.5)
  assertTrue(db(amp(narrow,7000.0,30000,40000))<db(amp(x,7000.0,30000,40000))-6)}
 @Test fun theTwoTargetsAreIndependent(){
  val s7=voice(7000.0);val sh35=voice(3500.0)
  val shOn7=run(arrayOf(s7),onlySh)[0];val sOn7=run(arrayOf(s7),onlyS)[0]
  assertEquals(db(amp(s7,7000.0,30000,40000)),db(amp(shOn7,7000.0,30000,40000)),1.0)
  assertTrue(db(amp(sOn7,7000.0,30000,40000))<db(amp(s7,7000.0,30000,40000))-6)
  val shOn35=run(arrayOf(sh35),onlySh)[0];val sOn35=run(arrayOf(sh35),onlyS)[0]
  assertTrue(db(amp(shOn35,3500.0,30000,40000))<db(amp(sh35,3500.0,30000,40000))-6)
  assertEquals(db(amp(sh35,3500.0,30000,40000)),db(amp(sOn35,3500.0,30000,40000)),1.0)}
 @Test fun belowThresholdIsTransparentAndKeepsAlignment(){
  val x=FloatArray(30000){(0.02*sin(2*PI*1000*it/rate)).toFloat()}
  for(look in listOf(0.0,2.0,15.0)){val y=run(arrayOf(x),Deesser.Parameters(sh=strongSh,s=strongS,lookaheadMs=look))[0];assertEquals(x.size,y.size);same(x,y,1e-4)}}
 @Test fun bothOffZeroMixAndZeroReductionAreIdentity(){
  val x=voice(7000.0,30000)
  same(x,run(arrayOf(x),Deesser.Parameters(sh=off,s=off))[0],1e-6)
  same(x,run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(mixPct=0)))[0],1e-6)
  same(x,run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(maxReductionDb=0.0)))[0],1e-6)}
 @Test fun halfMixIsHalfwayBetweenDryAndFull(){
  val x=voice();val full=run(arrayOf(x),onlyS)[0];val half=run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(mixPct=50)))[0]
  val a=amp(x,7000.0,30000,40000);val f=amp(full,7000.0,30000,40000);val h=amp(half,7000.0,30000,40000)
  assertTrue("a $a f $f h $h",h<a*0.95 && h>f*1.05)}
 @Test fun listenPlaysWhatTheTargetTakesOut(){
  val x=voice(7000.0,40000);val result=run(arrayOf(x),onlyS)[0];val listen=run(arrayOf(x),Deesser.Parameters(sh=off,s=strongS.copy(listen=true)))[0]
  var worst=0.0;for(i in x.indices)worst=maxOf(worst,abs((x[i]-result[i]-listen[i]).toDouble()));assertTrue("worst $worst",worst<1e-4)
  assertTrue(db(amp(listen,7000.0,30000,40000))>db(amp(x,7000.0,30000,40000))-8);assertTrue(db(amp(listen,200.0,30000,40000))<db(amp(x,200.0,30000,40000))-30)}
 @Test fun listenOfOneTargetIgnoresTheOther(){
  val x=voice(3500.0,40000);val both=Deesser.Parameters(sh=strongSh.copy(listen=true),s=strongS)
  val a=run(arrayOf(x),both)[0];val shAlone=run(arrayOf(x),Deesser.Parameters(sh=strongSh.copy(listen=true),s=off))[0];same(a,shAlone,1e-4)}
 @Test fun allroundLinksTheChannelsAndLinkZeroKeepsThemApart(){
  val l=voice();val r=FloatArray(l.size){(0.3*sin(2*PI*200*it/rate)).toFloat()}
  val pr=Deesser.Parameters(sh=off,s=strongS.copy(width=Deesser.Width.FULL),detect=Deesser.Detect.ALLROUND)
  val linked=run(arrayOf(l,r),pr.copy(stereoLinkPct=100))[1];val free=run(arrayOf(l,r),pr.copy(stereoLinkPct=0))[1]
  assertTrue(db(amp(linked,200.0,30000,40000))<db(amp(r,200.0,30000,40000))-3)
  assertEquals(db(amp(r,200.0,30000,40000)),db(amp(free,200.0,30000,40000)),0.5)}
 @Test fun singleVocalListensToTheMiddleSoBothChannelsMove(){
  val l=voice();val r=FloatArray(l.size){(0.3*sin(2*PI*200*it/rate)).toFloat()}
  val y=run(arrayOf(l,r),Deesser.Parameters(sh=off,s=strongS.copy(width=Deesser.Width.FULL),stereoLinkPct=0))
  assertTrue(db(amp(y[1],200.0,30000,40000))<db(amp(r,200.0,30000,40000))-3)}
 @Test fun midSideAndMonoWork(){
  val l=voice();val r=l.copyOf();val y=run(arrayOf(l,r),onlyS.copy(midSide=true))
  assertTrue(db(amp(y[0],7000.0,30000,40000))<db(amp(l,7000.0,30000,40000))-6)
  try{onlyS.copy(midSide=true).validateFor(rate,1);fail()}catch(_:IllegalArgumentException){}
  assertEquals(l.size,run(arrayOf(l),onlyS)[0].size)}
 @Test fun validationRefusesOutOfRange(){
  fun bad(p:Deesser.Parameters){try{p.validate();fail()}catch(_:IllegalArgumentException){}}
  bad(Deesser.Parameters(s=Deesser.Target(freqHz=2000.0)));bad(Deesser.Parameters(sh=Deesser.Target(thresholdDb=1.0)));bad(Deesser.Parameters(s=Deesser.Target(ratio=21.0)))
  bad(Deesser.Parameters(s=Deesser.Target(maxReductionDb=31.0)));bad(Deesser.Parameters(sh=Deesser.Target(attackMs=0.0)));bad(Deesser.Parameters(s=Deesser.Target(releaseMs=5.0)))
  bad(Deesser.Parameters(s=Deesser.Target(mixPct=101)));bad(Deesser.Parameters(lookaheadMs=16.0));bad(Deesser.Parameters(stereoLinkPct=101));bad(Deesser.Parameters(s=Deesser.Target(freqHz=Double.NaN)))
  Deesser.Parameters().validate()
  try{Deesser.Parameters(s=Deesser.Target(freqHz=8000.0)).validateFor(16000,1);fail()}catch(_:IllegalArgumentException){}
  Deesser.Parameters(s=Deesser.Target(on=false,freqHz=8000.0),sh=Deesser.Target(on=false)).validateFor(16000,1)}
 @Test fun defaultsMatchTheSpec(){val p=Deesser.Parameters();for(d in SpecControls.deesser)assertEquals(d.id,d.default,SpecControls.deesserValue(p,d.id),1e-9);assertEquals(35,SpecControls.deesser.size)}
 @Test fun fileRoundTripKeepsEverySetting(){
  val c=OrderedAudioEffects().add(listOf(K))
  val p=Deesser.Parameters(Deesser.Target(false,4000.0,Deesser.Width.NARROW,-20.0,6.0,12.5,0.7,300.0,35,true),Deesser.Target(true,9000.5,Deesser.Width.FULL,-41.0,2.5,3.0,9.5,40.0,60,false),Deesser.Detect.ALLROUND,5.5,35,true,true)
  val ch=c.replace(c.items.single().copy(deess=p));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))}
 /** A file of format 12 or 13 as an older version wrote it: the single band block, with the limiter block after it for 13. */
 private fun asOld(c:OrderedAudioEffects,old:Deesser.Legacy,version:Int):ByteArray{
  val b=OrderedEffectsFile.encode(c);val limiter=b.copyOfRange(b.size-67,b.size);val base=b.copyOf(b.size-245)
  val out=base+legacyDeesserBytes(old)+(if(version>=13)limiter else ByteArray(0));out[7]=version.toByte();return out}
 private fun asV11(c:OrderedAudioEffects):ByteArray{val b=OrderedEffectsFile.encode(c);val old=b.copyOf(b.size-245*c.items.size);old[7]=11;return old}
 @Test fun format13BandBecomesSibilantSAndShIsOff(){
  val c=OrderedAudioEffects().add(listOf(K))
  for(v in listOf(12,13)){
   val old=Deesser.Legacy(7000.0,-25.0,6.0,12.0,Deesser.Detect.ALLROUND,true,5000.0,10000.0,3.0,4.0,90.0,70,true,true,true,80)
   val p=OrderedEffectsFile.decode(asOld(c,old,v)).items.single().deess
   assertFalse(p.sh.on);assertTrue(p.s.on);assertEquals(7000.0,p.s.freqHz,0.0);assertEquals(Deesser.Width.WIDE,p.s.width);assertEquals(-25.0,p.s.thresholdDb,0.0);assertEquals(6.0,p.s.ratio,0.0);assertEquals(12.0,p.s.maxReductionDb,0.0)
   assertEquals(4.0,p.s.attackMs,0.0);assertEquals(90.0,p.s.releaseMs,0.0);assertEquals(80,p.s.mixPct);assertTrue(p.s.listen);assertEquals(Deesser.Detect.ALLROUND,p.detect);assertEquals(3.0,p.lookaheadMs,0.0);assertEquals(70,p.stereoLinkPct);assertTrue(p.midSide);assertTrue(p.oversample)
   assertTrue(p.notice,p.notice.contains("The old band is now Sibilant S, width wide. Sibilant Sh is off."));p.validate()}
  val narrow=OrderedEffectsFile.decode(asOld(c,Deesser.Legacy(7000.0,splitBand=true,lowHz=6000.0,highHz=7500.0),13)).items.single().deess
  assertEquals(Deesser.Width.NARROW,narrow.s.width)
  val whole=OrderedEffectsFile.decode(asOld(c,Deesser.Legacy(7000.0,splitBand=false),13)).items.single().deess
  assertEquals(Deesser.Width.FULL,whole.s.width)}
 @Test fun format13FileOfAnotherKindKeepsItsOtherSettings(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.LIMITER));val old=Deesser.Legacy()
  val loaded=OrderedEffectsFile.decode(asOld(c,old,13));assertEquals(c,loaded)}
 @Test fun olderFileLoadsMigratedDeesserAndSaysWhatMoved(){
  val c=OrderedAudioEffects().add(listOf(K))
  val dyn=DynamicsAudio.Parameters(DynamicsAudio.Kind.DEESSER,thresholdDb=-70.0,ratio=30.0,attackMs=0.0,releaseMs=5.0,frequencyHz=1500.0,maximumReductionDb=35.0,deessMode=DynamicsAudio.DeessMode.WIDEBAND,mix=0.5)
  val loaded=OrderedEffectsFile.decode(asV11(c.replace(c.items.single().copy(dynamics=dyn)))).items.single().deess
  assertEquals(3000.0,loaded.s.freqHz,0.0);assertEquals(-60.0,loaded.s.thresholdDb,0.0);assertEquals(20.0,loaded.s.ratio,0.0);assertEquals(30.0,loaded.s.maxReductionDb,0.0)
  assertEquals(0.1,loaded.s.attackMs,0.0);assertEquals(10.0,loaded.s.releaseMs,0.0);assertEquals(50,loaded.s.mixPct);assertEquals(Deesser.Width.FULL,loaded.s.width);assertFalse(loaded.sh.on)
  assertTrue(loaded.notice,loaded.notice.contains("centre frequency 1500 hertz moved to 3000 hertz"));assertTrue(loaded.notice.startsWith("De-esser opened from an older file"))
  loaded.validate()}
 @Test fun olderFileOtherKindsGetDefaultDeesser(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));assertEquals(c,OrderedEffectsFile.decode(asV11(c)))}
 @Test fun spokenLinesFollowTheSpecTemplates(){
  assertEquals("4 :1",SpecFormat.apply("%.4g :1",4.0));assertEquals("-30.0 decibels",SpecFormat.apply("%+.1f decibels",-30.0));assertEquals("6500 hertz",SpecFormat.apply("%.0f hertz",6500.0))
  val d=SpecControls.deesser;assertEquals("single vocal",d.first{it.id=="mode"}.spoken(0.0));assertEquals("wide",d.first{it.id=="s_width"}.spoken(1.0));assertEquals("full",d.first{it.id=="sh_width"}.spoken(2.0));assertEquals("off",d.first{it.id=="midSide"}.spoken(0.0))
  assertEquals("Sibilant S centre frequency",d.first{it.id=="s_freq"}.label);assertEquals("Sibilant Sh centre frequency",d.first{it.id=="sh_freq"}.label)
  assertTrue(SpecControls.deesserReadAll(Deesser.Parameters()).startsWith("Reading 35 settings. Sibilant Sh on: on. Sibilant Sh centre frequency: 3500 hertz."))}
 @Test fun settingOneControlTouchesOnlyThatControlAndClearsTheNotice(){
  val p=Deesser.Parameters(notice="x");val q=SpecControls.withDeesser(p,"s_freq",100.0)
  assertEquals(3000.0,q.s.freqHz,0.0);assertEquals("",q.notice);assertEquals(p.sh,q.sh)
  val r=SpecControls.withDeesser(p,"sh_width",2.0);assertEquals(Deesser.Width.FULL,r.sh.width);assertEquals(p.s,r.s)}
 @Test fun theTableMatchesTheSharedSpecFile(){
  val spec=MiniJson.parse(File("src/test/resources/processors_v1.json").readText()) as Map<*,*>
  val de=(spec["processors"] as List<*>).map{it as Map<*,*>}.first{it["id"]=="deesser"}["controls"] as List<*>
  assertEquals(de.size,SpecControls.deesser.size)
  de.forEachIndexed{i,raw->val c=raw as Map<*,*>;val d=SpecControls.deesser[i]
   assertEquals(c["id"],d.id);assertEquals(c["label"],d.label);assertEquals(c["kind"],d.kind)
   assertEquals(d.id,(c["min"] as Number).toDouble(),d.min,1e-9);assertEquals(d.id,(c["max"] as Number).toDouble(),d.max,1e-9);assertEquals(d.id,(c["default"] as Number).toDouble(),d.default,1e-9)
   assertEquals(d.id,(c["step"] as Number).toDouble(),d.step,1e-9);assertEquals(d.id,(c["page_step"] as Number).toDouble(),d.pageStep,1e-9)
   assertEquals(d.id,c["scale"]=="log",d.log)
   if(d.kind=="choice")assertEquals(c["choices"],d.choices)
   if(d.kind=="number"){assertEquals(c["spoken_template"],d.template);assertEquals(d.id,((c["spoken_values"] as Map<*,*>)["default"]),d.spoken(d.default))}}}
}

/** Small JSON reader for tests, because the Android unit test classpath has no working JSON library. */
object MiniJson {
 fun parse(text:String):Any?{val p=Reader(text);val v=p.value();p.skip();require(p.i==text.length);return v}
 private class Reader(val s:String){var i=0
  fun skip(){while(i<s.length && s[i].isWhitespace())i++}
  fun value():Any?{skip();return when(s[i]){'{'->obj();'['->arr();'"'->str();'t'->{i+=4;true};'f'->{i+=5;false};'n'->{i+=4;null};else->num()}}
  fun obj():Map<String,Any?>{i++;val m=LinkedHashMap<String,Any?>();skip();if(s[i]=='}'){i++;return m};while(true){skip();val k=str();skip();i++;m[k]=value();skip();if(s[i]==','){i++;continue};i++;return m}}
  fun arr():List<Any?>{i++;val l=ArrayList<Any?>();skip();if(s[i]==']'){i++;return l};while(true){l.add(value());skip();if(s[i]==','){i++;continue};i++;return l}}
  fun str():String{i++;val b=StringBuilder();while(s[i]!='"'){if(s[i]=='\\'){i++;when(s[i]){'n'->b.append('\n');'t'->b.append('\t');'u'->{b.append(s.substring(i+1,i+5).toInt(16).toChar());i+=4};else->b.append(s[i])}}else b.append(s[i]);i++};i++;return b.toString()}
  fun num():Number{val st=i;while(i<s.length && (s[i].isDigit()||s[i] in "+-.eE"))i++;return s.substring(st,i).toDouble()}
 }
}
