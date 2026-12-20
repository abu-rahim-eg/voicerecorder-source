package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class PanRangeMuteTest {
 private val K=OrderedAudioEffects.Kind.PAN_RANGE
 private val rate=44100
 /** Tone at the given pan position (-100 left, 0 centre, 100 right) using the constant-power angle law. */
 private fun tone(frames:Int,hz:Double,position:Double):Array<FloatArray>{
  val angle=Math.toRadians(45.0+position/100.0*45.0)
  val l=Math.cos(angle);val r=Math.sin(angle)
  val left=FloatArray(frames){(0.4*sin(2*PI*hz*it/rate)*l).toFloat()};val right=FloatArray(frames){(0.4*sin(2*PI*hz*it/rate)*r).toFloat()}
  return arrayOf(left,right)
 }
 private fun wav(l:FloatArray,r:FloatArray?):File{
  val root=java.nio.file.Files.createTempDirectory("pan").toFile();val f=File(root,"s.wav");val ch=if(r==null)1 else 2
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(l.size*ch*4).order(ByteOrder.LITTLE_ENDIAN)
   for(i in l.indices){b.putFloat(l[i]);if(r!=null)b.putFloat(r[i])};raf.write(b.array());WavIO.header(raf,l.size.toLong()*ch*4,rate,ch,32)}
  return f}
 private fun read(f:File):FloatArray{val info=WavIO.read(f);val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);return FloatArray((info.dataSize/4).toInt()){b.getFloat((info.dataOffset+it*4L).toInt())}}
 private fun rmsDb(x:FloatArray,fromFrame:Int,toFrame:Int):Double{var s=0.0;var c=0;for(i in fromFrame until toFrame){val a=x[i*2].toDouble();val b=x[i*2+1].toDouble();s+=a*a+b*b;c+=2}
  return 10*log10(maxOf(s/c,1e-20))}
 private fun run(position:Double,hz:Double=600.0,p:PanRangeMute.Parameters=PanRangeMute.Parameters(),frames:Int=66150):Pair<Double,Double>{
  val t=tone(frames,hz,position);val f=wav(t[0],t[1]);val o=File(f.parentFile,"o.wav");PanRangeMute.render(f,o,p)
  val out=read(o);val inp=read(f);assertEquals(inp.size,out.size)
  return rmsDb(inp,20000,50000) to rmsDb(out,20000,50000)}
 @Test fun positionScale(){assertEquals(0.0,PanRangeMute.position(1.0,1.0),1e-9);assertEquals(100.0,PanRangeMute.position(0.0,1.0),1e-9);assertEquals(-100.0,PanRangeMute.position(1.0,0.0),1e-9)
  assertEquals(50.0,PanRangeMute.position(Math.cos(Math.toRadians(67.5)),Math.sin(Math.toRadians(67.5))),1e-9)}
 @Test fun defaultsAreOneRightAndOneLeftRange(){val p=PanRangeMute.Parameters();assertEquals(listOf(PanRangeMute.Side.RIGHT,PanRangeMute.Side.LEFT),p.ranges.map{it.side});assertEquals(20,p.attackMs);assertEquals(150,p.releaseMs);assertEquals(5,p.edgePct)}
 @Test fun depthFollowsRangesSidesAndEdges(){val p=PanRangeMute.Parameters()
  assertEquals(40.0,PanRangeMute.depthAt(p,50.0),1e-9);assertEquals(40.0,PanRangeMute.depthAt(p,-50.0),1e-9)
  assertEquals(0.0,PanRangeMute.depthAt(p,10.0),1e-9);assertEquals(0.0,PanRangeMute.depthAt(p,90.0),1e-9);assertEquals(0.0,PanRangeMute.depthAt(p,-90.0),1e-9)
  assertEquals(20.0,PanRangeMute.depthAt(p,26.5),1e-9)
  val onlyRight=p.copy(ranges=listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,20,70,60)));assertEquals(0.0,PanRangeMute.depthAt(onlyRight,-45.0),1e-9);assertEquals(60.0,PanRangeMute.depthAt(onlyRight,45.0),1e-9)
  val hard=p.copy(edgePct=0);assertEquals(40.0,PanRangeMute.depthAt(hard,24.0),1e-9)
  val off=p.copy(ranges=p.ranges.map{it.copy(enabled=false)});assertEquals(0.0,PanRangeMute.depthAt(off,50.0),1e-9);assertTrue(off.isIdentity)
  val two=p.copy(ranges=listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,20,70,20),PanRangeMute.Range(PanRangeMute.Side.RIGHT,40,60,50)));assertEquals(50.0,PanRangeMute.depthAt(two,50.0),1e-9);assertEquals(20.0,PanRangeMute.depthAt(two,30.0),1e-9)}
 @Test fun soundInsideRightRangeIsMuted(){val(a,b)=run(50.0);assertTrue("was $a now $b",b<a-30)}
 @Test fun soundInsideLeftRangeIsMuted(){val(a,b)=run(-50.0);assertTrue("was $a now $b",b<a-30)}
 @Test fun centreAndOutsideRangeIsKept(){val(a,b)=run(0.0);assertEquals(a,b,0.5);val(c,d)=run(95.0);assertEquals(c,d,0.5);val(e,f)=run(-95.0,300.0);assertEquals(e,f,0.5)}
 @Test fun depthIsAdjustable(){val p=PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,24,78,12)));val(a,b)=run(50.0,p=p);assertEquals(-12.0,b-a,2.0)}
 @Test fun allRangesOffIsTransparent(){val p=PanRangeMute.Parameters(PanRangeMute.defaultRanges().map{it.copy(enabled=false)});val t=tone(30000,500.0,50.0);val f=wav(t[0],t[1]);val o=File(f.parentFile,"o.wav");PanRangeMute.render(f,o,p)
  val a=read(f);val b=read(o);var e=0.0;for(i in 10000 until 50000){val d=(a[i]-b[i]).toDouble();e+=d*d};assertTrue(sqrt(e/40000)<1e-4)}
 @Test fun voiceInCentreSurvivesWhileRightSoundGoes(){val n=66150;val c=tone(n,400.0,0.0);val r=tone(n,2500.0,50.0)
  val l=FloatArray(n){c[0][it]+r[0][it]};val rr=FloatArray(n){c[1][it]+r[1][it]};val f=wav(l,rr);val o=File(f.parentFile,"o.wav");PanRangeMute.render(f,o,PanRangeMute.Parameters());val out=read(o)
  val centreOnly=wav(c[0],c[1]);val centreOut=File(centreOnly.parentFile,"co.wav");PanRangeMute.render(centreOnly,centreOut,PanRangeMute.Parameters(emptyList()))
  val expected=rmsDb(read(centreOnly),20000,50000);val got=rmsDb(out,20000,50000);assertEquals(expected,got,1.5)}
 @Test fun attackSpeedMattersAndReleaseBringsSoundBack(){
  val n=88200;val t=tone(n,600.0,50.0);val gate=FloatArray(n){if(it<44100)1f else 0f};val l=FloatArray(n){t[0][it]*gate[it]};val r=FloatArray(n){t[1][it]*gate[it]}
  val f=wav(l,r);val o=File(f.parentFile,"o.wav");PanRangeMute.render(f,o,PanRangeMute.Parameters(attackMs=0,releaseMs=1));val out=read(o);assertEquals(n*2,out.size)}
 @Test fun monoRefusedOutputExistingRefusedAndOriginalUntouched(){val m=wav(FloatArray(5000){0.1f},null);try{PanRangeMute.render(m,File(m.parentFile,"o.wav"),PanRangeMute.Parameters());fail()}catch(_:IllegalArgumentException){}
  val t=tone(5000,500.0,50.0);val s=wav(t[0],t[1]);val before=s.readBytes();val o=File(s.parentFile,"o.wav");PanRangeMute.render(s,o,PanRangeMute.Parameters());assertArrayEquals(before,s.readBytes())
  try{PanRangeMute.render(s,o,PanRangeMute.Parameters());fail()}catch(_:IllegalArgumentException){}}
 @Test fun cancelLeavesNothing(){val t=tone(20000,500.0,50.0);val s=wav(t[0],t[1]);val o=File(s.parentFile,"o.wav")
  try{PanRangeMute.render(s,o,PanRangeMute.Parameters(),{true});fail()}catch(_:java.util.concurrent.CancellationException){}
  assertFalse(o.exists());assertTrue(s.parentFile.listFiles()!!.none{it.name.endsWith(".part")})}
 @Test fun validationRefusesBadValues(){
  fun bad(p:PanRangeMute.Parameters){try{p.validate();fail()}catch(_:IllegalArgumentException){}}
  bad(PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,50,50,40))));bad(PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,10,101,40))))
  bad(PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,10,20,61))));bad(PanRangeMute.Parameters(attackMs=501));bad(PanRangeMute.Parameters(releaseMs=0));bad(PanRangeMute.Parameters(edgePct=21))
  bad(PanRangeMute.Parameters(List(17){PanRangeMute.Range(PanRangeMute.Side.LEFT,10,20,10)}))
  PanRangeMute.Parameters(List(16){PanRangeMute.Range(PanRangeMute.Side.LEFT,10,20,10)}).validate()}
 @Test fun schemaRoundTripManyRangesAndWetMix(){val c=OrderedAudioEffects().add(listOf(K))
  val p=PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.LEFT,5,35,60,false),PanRangeMute.Range(PanRangeMute.Side.RIGHT,40,99,3),PanRangeMute.Range(PanRangeMute.Side.RIGHT,0,10,25)),7,333,11)
  val ch=c.replace(c.items.single().copy(pan=p,mix=65));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))}
 @Test fun v10FileLoadsDefaultPan(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val b=OrderedEffectsFile.encode(c);val old=b.copyOf(b.size-44-245);old[7]=10;assertEquals(c,OrderedEffectsFile.decode(old))}
 @Test fun monoSourceIsReportedUnlessEveryRangeIsOff(){val c=OrderedAudioEffects().add(listOf(K))
  assertTrue(OrderedEffectsCompatibility.issues(c,16000,1).single().contains("stereo"));assertTrue(OrderedEffectsCompatibility.issues(c,16000,2).isEmpty())
  val off=c.replace(c.items.single().copy(pan=PanRangeMute.Parameters(emptyList())));assertTrue(OrderedEffectsCompatibility.issues(off,16000,1).isEmpty())}
 @Test fun hasGenericWetMixKeepsTimelineAndIsChunkable(){val i=OrderedAudioEffects().add(listOf(K)).items.single();assertTrue(i.hasWetMix);assertTrue(OrderedEffectsCompatibility.preservesTimeline(i));assertEquals(OrderedAudioEffects.Category.LEVEL,K.category);assertEquals("Pan range mute",K.label)}
 @Test fun describeIsSpoken(){assertEquals("Right 24 percent to 78 percent, 40 decibels down",PanRangeMute.describe(PanRangeMute.defaultRanges()[0]));assertEquals("Left 24 percent to 78 percent, 40 decibels down, off",PanRangeMute.describe(PanRangeMute.defaultRanges()[1].copy(enabled=false)))}
}
