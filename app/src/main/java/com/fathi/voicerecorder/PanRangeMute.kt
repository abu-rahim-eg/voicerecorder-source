package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Mutes sound by its position in the stereo picture, using a list of ranges.
 * Position scale: 0 is the centre, 100 is fully on one speaker. It is linear in the constant-power pan angle,
 * so 50 is about 45 percent of the way from the centre to the speaker, not half the loudness.
 * Each frequency bin of each short frame gets its own position from the left/right level ratio.
 * It separates by stereo position only. A mono file has no position, and two sounds at the same position
 * are muted together. Stereo float WAV only, same length out as in. */
internal object PanRangeMute {
 const val MAX_RANGES=16
 const val FRAME=2048
 const val HOP=512
 enum class Side(val label:String){LEFT("Left"),RIGHT("Right")}
 data class Range(val side:Side,val startPct:Int,val endPct:Int,val depthDb:Int,val enabled:Boolean=true) {
  fun validate() {
   require(startPct in 0..100 && endPct in 0..100 && startPct<endPct){"Pan range must go from a lower to a higher position, 0 to 100"}
   require(depthDb in 0..60){"Mute depth must be 0 to 60 decibels"}
  }
 }
 data class Parameters(val ranges:List<Range> = defaultRanges(),val attackMs:Int=20,val releaseMs:Int=150,val edgePct:Int=5) {
  fun validate() {
   require(ranges.size<=MAX_RANGES){"At most $MAX_RANGES pan ranges"}
   ranges.forEach{it.validate()}
   require(attackMs in 0..500){"Mute attack must be 0 to 500 milliseconds"}
   require(releaseMs in 1..2000){"Mute release must be 1 to 2000 milliseconds"}
   require(edgePct in 0..20){"Edge softness must be 0 to 20"}
  }
  /** True when nothing would change: no enabled range with a depth above zero. */
  val isIdentity:Boolean get()=ranges.none{it.enabled && it.depthDb>0}
 }
 fun defaultRanges():List<Range> = listOf(Range(Side.RIGHT,24,78,40),Range(Side.LEFT,24,78,40))

 /** Position of one bin: -100 fully left, 0 centre, +100 fully right. */
 fun position(left:Double,right:Double):Double {
  val angle=Math.toDegrees(atan2(right,left))
  return ((angle-45.0)/45.0*100.0).coerceIn(-100.0,100.0)
 }
 /** Mute depth in dB (positive number) that the ranges ask for at this position. The deepest range wins. */
 fun depthAt(p:Parameters,position:Double):Double {
  var best=0.0
  for(r in p.ranges){
   if(!r.enabled || r.depthDb==0)continue
   val q=if(r.side==Side.RIGHT)position else -position
   if(q<r.startPct || q>r.endPct)continue
   var fraction=1.0
   if(p.edgePct>0){
    if(r.startPct>0)fraction=min(fraction,(q-r.startPct)/p.edgePct)
    if(r.endPct<100)fraction=min(fraction,(r.endPct-q)/p.edgePct)
   }
   best=max(best,r.depthDb*fraction.coerceIn(0.0,1.0))
  }
  return best
 }
 /** Spoken form of one range, for example "Right 24 percent to 78 percent, 40 decibels down". The two numbers are
  * places in the file, so each says it is a percent, and the depth is said in words, not as "dB". */
 fun describe(r:Range):String=r.side.label+" "+r.startPct+" percent to "+r.endPct+" percent, "+r.depthDb+" decibels down"+(if(r.enabled)"" else ", off")

 fun interface Sink { fun put(left:Float,right:Float) }

 /** Streaming processor. Same number of frames out as in after finish(). Latency is internal and compensated. */
 class Engine(private val rate:Int,private val p:Parameters) {
  private val n=FRAME;private val h=HOP;private val bins=n/2+1
  private val window=DoubleArray(n){sqrt(0.5-0.5*cos(2*PI*it/n))}
  private val bufL=DoubleArray(n);private val bufR=DoubleArray(n)
  private val accL=DoubleArray(n);private val accR=DoubleArray(n)
  private val re1=DoubleArray(n);private val im1=DoubleArray(n);private val re2=DoubleArray(n);private val im2=DoubleArray(n)
  private val currentDb=DoubleArray(bins)
  private val attackCoefficient=coefficient(p.attackMs);private val releaseCoefficient=coefficient(p.releaseMs)
  private var fill=n-h;private var skip=n-h
  private var totalIn=0L;private var emitted=0L
  init{require(rate in 8000..192000);p.validate()}
  private fun coefficient(ms:Int):Double=if(ms<=0)0.0 else exp(-(h*1000.0/rate)/ms)
  fun push(l:Float,r:Float,sink:Sink){totalIn++;add(l.toDouble(),r.toDouble(),sink)}
  private fun add(l:Double,r:Double,sink:Sink){
   bufL[fill]=l;bufR[fill]=r;fill++
   if(fill==n){frame(sink);System.arraycopy(bufL,h,bufL,0,n-h);System.arraycopy(bufR,h,bufR,0,n-h);fill=n-h}
  }
  fun finish(sink:Sink){repeat(n+h){add(0.0,0.0,sink)}}
  private fun frame(sink:Sink){
   for(i in 0 until n){re1[i]=bufL[i]*window[i];im1[i]=0.0;re2[i]=bufR[i]*window[i];im2[i]=0.0}
   AudioFft.transform(re1,im1);AudioFft.transform(re2,im2)
   for(k in 0 until bins){
    val magnitudeL=hypot(re1[k],im1[k]);val magnitudeR=hypot(re2[k],im2[k])
    val target=if(magnitudeL*magnitudeL+magnitudeR*magnitudeR<1e-14)0.0 else -depthAt(p,position(magnitudeL,magnitudeR))
    val coefficient=if(target<currentDb[k])attackCoefficient else releaseCoefficient
    currentDb[k]=target+(currentDb[k]-target)*coefficient
    val gain=10.0.pow(currentDb[k]/20.0)
    re1[k]*=gain;im1[k]*=gain;re2[k]*=gain;im2[k]*=gain
    if(k in 1 until n-k){val m=n-k;re1[m]=re1[k];im1[m]=-im1[k];re2[m]=re2[k];im2[m]=-im2[k]}
   }
   AudioFft.transform(re1,im1,true);AudioFft.transform(re2,im2,true)
   for(i in 0 until n){accL[i]+=re1[i]*window[i];accR[i]+=re2[i]*window[i]}
   for(i in 0 until h){
    if(skip>0){skip--}
    else if(emitted<totalIn){sink.put((accL[i]/2.0).toFloat(),(accR[i]/2.0).toFloat());emitted++}
   }
   System.arraycopy(accL,h,accL,0,n-h);System.arraycopy(accR,h,accR,0,n-h)
   java.util.Arrays.fill(accL,n-h,n,0.0);java.util.Arrays.fill(accR,n-h,n,0.0)
  }
 }

 fun render(input:File,output:File,p:Parameters,cancelled:()->Boolean={false}) {
  p.validate()
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Pan range mute working input must be float WAV"}
  require(info.channels==2){"Pan range mute needs a stereo file. This one has "+info.channels+" channel."}
  val identity=snapshot.identity
  val temporary=File.createTempFile(".panrange_render_",".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temporary,"rw").use{target->
    source.seek(info.dataOffset);target.write(ByteArray(44))
    val engine=Engine(info.sampleRate,p)
    val bytes=ByteArray(64*1024);val readBuffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val outBytes=ByteArray(64*1024+8*(FRAME/HOP)*HOP);val out=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
    val sink=Sink{l,r->
     if(out.position()+8>out.capacity()){target.write(outBytes,0,out.position());out.clear()}
     out.putFloat(l);out.putFloat(r)
    }
    var remaining=info.dataSize
    while(remaining>0){
     if(cancelled())throw CancellationException("Pan range mute render cancelled")
     val count=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,count)
     for(i in 0 until count step 8){
      val l=readBuffer.getFloat(i);val r=readBuffer.getFloat(i+4)
      require(l.isFinite() && r.isFinite()){"Pan range mute input has non-finite samples"}
      engine.push(l,r,sink)
     }
     remaining-=count
    }
    engine.finish(sink)
    target.write(outBytes,0,out.position())
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity){"Pan range mute input changed"}
   if(cancelled())throw CancellationException("Pan range mute render cancelled")
   Files.move(temporary.toPath(),output.toPath())
  } finally { temporary.delete() }
 }
}
