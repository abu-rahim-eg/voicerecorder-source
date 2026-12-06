package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

class PanRangeSoloTest {
 private val rate=44100
 private fun tone(frames:Int,hz:Double,position:Double):Array<FloatArray>{
  val angle=Math.toRadians(45.0+position/100.0*45.0)
  val l=cos(angle);val r=sin(angle)
  return arrayOf(FloatArray(frames){(0.4*sin(2*PI*hz*it/rate)*l).toFloat()},FloatArray(frames){(0.4*sin(2*PI*hz*it/rate)*r).toFloat()})
 }
 private fun wav(l:FloatArray,r:FloatArray?,rateHz:Int=rate):File{
  val root=java.nio.file.Files.createTempDirectory("panrange-solo").toFile();val f=File(root,"s.wav");val ch=if(r==null)1 else 2
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(l.size*ch*4).order(ByteOrder.LITTLE_ENDIAN)
   for(i in l.indices){b.putFloat(l[i]);if(r!=null)b.putFloat(r[i])};raf.write(b.array());WavIO.header(raf,l.size.toLong()*ch*4,rateHz,ch,32)}
  return f}
 private fun wav16(l:FloatArray,r:FloatArray):File{
  val root=java.nio.file.Files.createTempDirectory("panrange-solo16").toFile();val f=File(root,"s16.wav")
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(l.size*4).order(ByteOrder.LITTLE_ENDIAN)
   for(i in l.indices){b.putShort((l[i]*32767f).toInt().toShort());b.putShort((r[i]*32767f).toInt().toShort())}
   raf.write(b.array());WavIO.header(raf,l.size.toLong()*4,rate,2,16)}
  return f}
 private fun read(f:File):FloatArray{val info=WavIO.read(f);val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);return FloatArray((info.dataSize/4).toInt()){b.getFloat((info.dataOffset+it*4L).toInt())}}
 private fun frames(f:File):Long{val info=WavIO.read(f);return info.dataSize/info.frameSize}
 private fun rmsDb(x:FloatArray,fromFrame:Int,toFrame:Int):Double{var s=0.0;var c=0
  for(i in fromFrame until minOf(toFrame,x.size/2)){val a=x[i*2].toDouble();val b=x[i*2+1].toDouble();s+=a*a+b*b;c+=2}
  return 10*log10(maxOf(s/c,1e-20))}
 private val rightOnly=PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.RIGHT,24,78,40)))
 private val leftOnly=PanRangeMute.Parameters(listOf(PanRangeMute.Range(PanRangeMute.Side.LEFT,24,78,40)))
 private fun solo(position:Double,p:PanRangeMute.Parameters):Pair<Double,Double>{
  val t=tone(rate*4,600.0,position);val s=wav(t[0],t[1]);val o=File(s.parentFile,"solo.wav")
  PanRangeSolo.render(s,o,p)
  return rmsDb(read(s),0,rate*4) to rmsDb(read(o),0,rate*4)}

 @Test fun rightRangeSoloPlaysTheRemovedRightTone(){
  val(a,b)=solo(50.0,rightOnly);assertTrue("input $a solo $b",b>a-6)
  val(c,d)=solo(50.0,leftOnly);assertTrue("input $c solo $d",d<c-30)}
 @Test fun leftRangeSoloPlaysTheRemovedLeftTone(){
  val(a,b)=solo(-50.0,leftOnly);assertTrue("input $a solo $b",b>a-6)
  val(c,d)=solo(-50.0,rightOnly);assertTrue("input $c solo $d",d<c-30)}
 @Test fun centredToneIsNotInTheSoloOfRangesOutsideTheCentre(){
  val(a,b)=solo(0.0,PanRangeMute.Parameters());assertTrue("input $a solo $b",b<a-20)}
 @Test fun soloMatchesTheFilterDifference(){
  val p=PanRangeMute.Parameters();val t=tone(rate*4,600.0,50.0);val s=wav(t[0],t[1])
  val filtered=File(s.parentFile,"filtered.wav");PanRangeMute.render(s,filtered,p)
  val direct=File(s.parentFile,"direct.wav")
  ResidualPreview.render(s,filtered,direct,ResidualPreview.Alignment(rate,2,frames(s)))
  val soloFile=File(s.parentFile,"solo.wav");PanRangeSolo.render(s,soloFile,p)
  val directDb=rmsDb(read(direct),0,rate*4);val soloDb=rmsDb(read(soloFile),0,rate*4)
  assertTrue("difference $directDb solo $soloDb",Math.abs(directDb-soloDb)<0.5)}
 @Test fun soloCoversTheWholeFile(){
  val t=tone(rate*7,600.0,50.0);val s=wav(t[0],t[1])
  val o=File(s.parentFile,"solo.wav");PanRangeSolo.render(s,o,PanRangeMute.Parameters())
  assertEquals(frames(s),frames(o))
  val whole=rmsDb(read(o),0,rate*6);val first=rmsDb(read(o),0,rate);val last=rmsDb(read(o),rate*6,rate*7)
  assertTrue("whole $whole first $first last $last",Math.abs(first-last)<2.0)}
 @Test fun progressReachesOneHundredAndNeverGoesBack(){
  val t=tone(rate*40,600.0,50.0);val s=wav(t[0],t[1]);val o=File(s.parentFile,"solo.wav")
  val seen=mutableListOf<Int>();PanRangeSolo.render(s,o,PanRangeMute.Parameters(),{seen.add(it)})
  assertTrue(seen.isNotEmpty());assertEquals(100,seen.last())
  assertEquals(seen.sorted(),seen);assertTrue("reports "+seen,seen.size>=2)}
 @Test fun refusals(){
  val t=tone(rate,500.0,50.0);val stereo=wav(t[0],t[1]);val mono=wav(t[0],null)
  try{PanRangeSolo.render(mono,File(mono.parentFile,"o.wav"),PanRangeMute.Parameters());fail()}catch(e:IllegalArgumentException){assertTrue(e.message!!.contains("stereo"))}
  val existing=File(stereo.parentFile,"taken.wav");existing.writeBytes(ByteArray(4))
  try{PanRangeSolo.render(stereo,existing,PanRangeMute.Parameters());fail()}catch(_:IllegalArgumentException){}
  val off=PanRangeMute.Parameters(PanRangeMute.defaultRanges().map{it.copy(enabled=false)})
  try{PanRangeSolo.render(stereo,File(stereo.parentFile,"o2.wav"),off);fail()}catch(_:IllegalArgumentException){}
  PanRangeSolo.render(stereo,File(stereo.parentFile,"o4.wav"),PanRangeMute.Parameters())}
 @Test fun cancelLeavesNothing(){
  val t=tone(rate*6,500.0,50.0);val s=wav(t[0],t[1]);val o=File(s.parentFile,"solo.wav")
  try{PanRangeSolo.render(s,o,PanRangeMute.Parameters(),{},{true});fail()}catch(_:java.util.concurrent.CancellationException){}
  assertFalse(o.exists());assertTrue(s.parentFile.listFiles()!!.none{it.name.endsWith(".part")})}
 @Test fun fingerprintFollowsEverySetting(){
  val s=File("/tmp/example.wav");val p=PanRangeMute.Parameters()
  assertEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy()))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy(attackMs=21)))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy(releaseMs=151)))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy(edgePct=6)))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy(ranges=p.ranges.mapIndexed{i,r->if(i==0)r.copy(depthDb=41) else r})))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(s,p.copy(ranges=p.ranges.mapIndexed{i,r->if(i==1)r.copy(enabled=false) else r})))
  assertNotEquals(PanRangeSolo.fingerprint(s,p),PanRangeSolo.fingerprint(File("/tmp/other.wav"),p))}
 @Test fun describeIsSpoken(){assertEquals("What range 1 removes, the whole file",PanRangeSolo.describe("range 1"))}

 @Test fun sixteenBitRecordingWorks(){
  val t=tone(rate*2,600.0,50.0);val s=wav16(t[0],t[1]);assertEquals(16,WavIO.read(s).bits)
  val o=File(s.parentFile,"solo.wav");PanRangeSolo.render(s,o,rightOnly)
  assertEquals(32,WavIO.read(o).bits);assertEquals(rate*2L,frames(o))
  val removed=rmsDb(read(o),0,rate*2);assertTrue("removed $removed",removed>-20)
  val other=File(s.parentFile,"solo2.wav");PanRangeSolo.render(s,other,leftOnly)
  assertTrue("left only "+rmsDb(read(other),0,rate*2),rmsDb(read(other),0,rate*2)<-40)
  assertTrue(s.parentFile.listFiles()!!.none{it.name.startsWith(".panrange_float_")})}
}
