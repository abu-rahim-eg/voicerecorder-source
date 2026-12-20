package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** De-esser with two sibilance targets, Sibilant Sh (lower) and Sibilant S (higher), to processors_v1.json.
 * Each target has its own band-pass detector around its centre, threshold, ratio, attack, release, most reduction, mix,
 * listen, level detector type (peak or RMS), hold, soft knee, program-dependent release and auto make-up. The reduction is applied by short-time spectral gain, only around the target's centre (narrow or wide) or
 * to the whole signal (full). The two gains multiply. Look-ahead delays the audio so the gain arrives before the sound.
 * Same number of frames out as in, all latency compensated.
 * It reacts to energy in a frequency region, not to letters: ص and other sounds in the same region also trigger it.
 * Gain resolution is one hop (256 samples), so an attack shorter than that behaves like the hop. */
internal object Deesser {
 const val FRAME=1024
 const val HOP=256
 const val KNEE_DB=6.0
 private const val RING=16384
 private const val MASK=RING-1
 private const val MAX_LOOK_SAMPLES=4000
 /** Single vocal listens to the mid with a narrower detector and a slower release so speech does not lisp.
  * Allround listens to the stereo energy of the band with a wider detector and a faster release, for music and several sources. */
 enum class Detect(val label:String,val description:String){
  SINGLE_VOCAL("single vocal","single vocal: listens to the middle of the picture with a narrow detector and a slower release, so speech does not lisp"),
  ALLROUND("allround","allround: listens to the stereo energy of the band with a wider detector and a faster release, for music and many voices")}
 /** Peak follows the sharpest instant of the sibilance; RMS follows the average energy over about ten milliseconds. */
 enum class LevelDetector(val label:String,val description:String){
  PEAK("peak","peak: follows the sharpest instant of the sibilance and reacts to a single needle"),
  RMS("rms","rms: follows the average energy over about ten milliseconds and moves more smoothly")}
 enum class Width(val label:String,val description:String,val halfOctaves:Double,val edgeOctaves:Double,val q:Double){
  NARROW("narrow","narrow: a tight band of a third of an octave around the centre",1.0/6,1.0/6,4.0),
  WIDE("wide","wide: a band of one octave around the same centre",0.5,1.0/3,1.4),
  FULL("full","full: the whole sound is lowered when the centre band triggers, like the old de-esser",0.0,0.0,1.4)}

 data class Target(
  val on:Boolean=true,val freqHz:Double=6500.0,val width:Width=Width.WIDE,val thresholdDb:Double=-30.0,val ratio:Double=4.0,
  val maxReductionDb:Double=10.0,val attackMs:Double=2.0,val releaseMs:Double=80.0,val mixPct:Int=100,val listen:Boolean=false,
  val detector:LevelDetector=LevelDetector.PEAK,val holdMs:Double=0.0,val kneeDb:Double=6.0,
  val programRelease:Boolean=false,val autoMakeup:Boolean=false
 ) {
  fun validate(name:String) {
   require(listOf(freqHz,thresholdDb,ratio,maxReductionDb,attackMs,releaseMs).all{it.isFinite()}){"Every "+name+" setting has to be a real number. Nothing was changed."}
   require(freqHz in 3000.0..12000.0){SettingsRefusal.say(name+" centre frequency", "from 3000 hertz to 12 kilohertz")}
   require(thresholdDb in -60.0..0.0){SettingsRefusal.say(name+" threshold", "from minus 60 to 0 decibels")}
   require(ratio in 1.0..20.0){SettingsRefusal.say(name+" ratio", "from 1 to 20")}
   require(maxReductionDb in 0.0..30.0){SettingsRefusal.say(name+" most reduction", "from 0 to 30 decibels")}
   require(attackMs in 0.1..50.0){SettingsRefusal.say(name+" attack", "from a tenth of a millisecond to 50 milliseconds")}
   require(releaseMs in 10.0..1000.0){SettingsRefusal.say(name+" release", "from 10 milliseconds to 1 second")}
   require(mixPct in 0..100){SettingsRefusal.say(name+" mix", "from 0 to 100 percent")}
   require(holdMs in 0.0..500.0){SettingsRefusal.say(name+" hold", "from 0 to 500 milliseconds")}
   require(kneeDb in 0.0..24.0){SettingsRefusal.say(name+" knee", "from 0 to 24 decibels")}
  }
  val works:Boolean get()=on && mixPct>0 && maxReductionDb>0.0
 }

 data class Parameters(
  val sh:Target=Target(true,3500.0,Width.WIDE,-30.0,4.0,8.0,2.0,80.0,100,false),
  val s:Target=Target(),
  val detect:Detect=Detect.SINGLE_VOCAL,val lookaheadMs:Double=2.0,val stereoLinkPct:Int=100,val midSide:Boolean=false,val oversample:Boolean=false,
  /** Spoken once when a file saved by an older version is opened. Not stored in the file. */
  val notice:String=""
 ) {
  fun validate() {
   sh.validate("Sibilant Sh");s.validate("Sibilant S")
   require(lookaheadMs.isFinite() && lookaheadMs in 0.0..15.0){"De-esser look-ahead must be 0 to 15 milliseconds"}
   require(stereoLinkPct in 0..100){"De-esser stereo link must be 0 to 100 percent"}
  }
  fun validateFor(rate:Int,channels:Int) {
   validate()
   require(rate in 8000..192000 && channels in 1..2)
   if(sh.on)require(sh.freqHz<rate*0.45){SettingsRefusal.say("Sibilant Sh centre frequency", "below 45 percent of this file's sample rate, which is "+Math.round(rate*0.45)+" hertz")}
   if(s.on)require(s.freqHz<rate*0.45){SettingsRefusal.say("Sibilant S centre frequency", "below 45 percent of this file's sample rate, which is "+Math.round(rate*0.45)+" hertz")}
   if(midSide)require(channels==2){"De-esser mid and side needs a stereo file. This one has 1 channel."}
  }
  /** True when nothing would change. */
  val isIdentity:Boolean get()=!sh.works && !s.works
  val targets:List<Target> get()=listOf(sh,s)
 }

 /** The settings of the single band de-esser of file formats 12 and 13. Kept only to open those files. */
 data class Legacy(
  val freqHz:Double=6500.0,val thresholdDb:Double=-30.0,val ratio:Double=4.0,val maxReductionDb:Double=10.0,
  val detect:Detect=Detect.SINGLE_VOCAL,val splitBand:Boolean=true,val lowHz:Double=2500.0,val highHz:Double=9000.0,
  val lookaheadMs:Double=2.0,val attackMs:Double=2.0,val releaseMs:Double=80.0,val stereoLinkPct:Int=100,
  val midSide:Boolean=false,val oversample:Boolean=false,val listen:Boolean=false,val mixPct:Int=100,val notes:List<String> = emptyList()
 )

 /** The old single band becomes the Sibilant S target. Sibilant Sh starts off. Said once on open. */
 fun migrate(o:Legacy):Parameters {
  val octaves=if(o.splitBand && o.highHz>o.lowHz)Math.log(o.highHz/o.lowHz)/Math.log(2.0) else 0.0
  val width=if(!o.splitBand)Width.FULL else if(octaves<=0.67)Width.NARROW else Width.WIDE
  val s=Target(true,o.freqHz.coerceIn(3000.0,12000.0),width,o.thresholdDb,o.ratio,o.maxReductionDb,o.attackMs,o.releaseMs,o.mixPct,o.listen)
  val sh=Target().copy(on=false,freqHz=3500.0,maxReductionDb=8.0)
  val extra=if(o.notes.isEmpty())"" else o.notes.joinToString(", ")+". "
  val notice="De-esser opened from an older file. "+extra+"The old band is now Sibilant S, width "+width.label+". Sibilant Sh is off."
  return Parameters(sh,s,o.detect,o.lookaheadMs,o.stereoLinkPct,o.midSide,o.oversample,notice)
 }

 /** Builds the settings from the oldest saved de-esser (before the filter list had its own block). Out of range values are moved and said. */
 fun fromLegacy(d:DynamicsAudio.Parameters):Parameters {
  val notes=ArrayList<String>()
  fun fit(name:String,value:Double,lo:Double,hi:Double,say:(Double)->String):Double{
   val v=value.coerceIn(lo,hi)
   if(v!=value)notes.add(name+" "+say(value)+" moved to "+say(v))
   return v
  }
  val freq=fit("centre frequency",d.frequencyHz,3000.0,12000.0){Math.round(it).toString()+" hertz"}
  val threshold=fit("threshold",d.thresholdDb,-60.0,0.0){SpokenLevel.halfLevel(it)}
  val ratio=fit("ratio",d.ratio,1.0,20.0){Math.round(it).toString()+" to one"}
  val maxReduction=fit("most reduction",d.maximumReductionDb,0.0,30.0){SpokenLevel.halfLevel(it)}
  val attack=fit("attack",d.attackMs,0.1,50.0){SpokenLevel.tenthsPhrase((it*10).roundToInt())}
  val release=fit("release",d.releaseMs,10.0,1000.0){SpokenLevel.tenthsPhrase((it*10).roundToInt())}
  val low=freq.coerceIn(500.0,8000.0)
  return migrate(Legacy(freq,threshold,ratio,maxReduction,Detect.SINGLE_VOCAL,d.deessMode==DynamicsAudio.DeessMode.SPLIT_BAND,low,16000.0,0.0,attack,release,100,false,false,false,(d.mix*100.0).roundToInt().coerceIn(0,100),notes))
 }

 /** Weight of each frequency bin for one target. 1 inside the band, raised cosine edges. Full is 1 everywhere. */
 fun binWeights(t:Target,rate:Int):DoubleArray {
  val bins=FRAME/2+1
  if(t.width==Width.FULL)return DoubleArray(bins){1.0}
  val hw=t.width.halfOctaves;val edge=t.width.edgeOctaves
  return DoubleArray(bins){k->
   val f=k*rate.toDouble()/FRAME
   if(f<=0.0)0.0 else {
    val d=abs(Math.log(f/t.freqHz)/Math.log(2.0))
    when{d<=hw->1.0;d>=hw+edge->0.0;else->0.5+0.5*cos(PI*(d-hw)/edge)}
   }
  }
 }

 fun interface Sink { fun put(frame:FloatArray) }

 /** Streaming processor. Output frame count equals input frame count after finish(). */
 class Engine(private val rate:Int,private val channels:Int,private val p:Parameters) {
  private val n=FRAME;private val h=HOP;private val bins=n/2+1
  private val lead=n-h
  private val look=min((p.lookaheadMs*rate/1000.0).roundToInt(),MAX_LOOK_SAMPLES)
  private val tg=p.targets
  private val listenAny=tg.any{it.on && it.listen}
  private val used=BooleanArray(2){i->val t=tg[i];if(listenAny)t.on && t.listen else t.on && t.works}
  private val weights:Array<DoubleArray>
  private val window=DoubleArray(n){sqrt(0.5-0.5*cos(2*PI*it/n))}
  private val dry=Array(channels){DoubleArray(RING)}
  private val delayed=Array(channels){DoubleArray(RING)}
  private val reduction=Array(2){Array(channels){DoubleArray(RING)}}
  private val buf=Array(channels){DoubleArray(n)}
  private val acc=Array(channels){DoubleArray(n)}
  private val re=DoubleArray(n);private val im=DoubleArray(n)
  private val mask=DoubleArray(bins)
  private val detectors:Array<Array<BiquadFilter>>
  private val envelope=Array(2){DoubleArray(channels)};private val smooth=Array(2){DoubleArray(channels)}
  private val hist=Array(2){Array(channels){DoubleArray(3)}}
  private val attackCoefficient=DoubleArray(2);private val releaseCoefficient=DoubleArray(2)
  private val releaseScale=DoubleArray(2);private val holdSamples=IntArray(2)
  private val meanSquare=Array(2){DoubleArray(channels)};private val holdLeft=Array(2){IntArray(channels)}
  private val makeupAverage=Array(2){DoubleArray(channels)}
  private val rmsDecay=exp(-1.0/(rate*0.010));private val makeupDecay=exp(-1.0/(rate*0.200))
  private val decay=exp(-1.0/(rate*0.0005))
  private val link=p.stereoLinkPct/100.0
  private var time=0L;private var realIn=0L;private var fill=lead;private var skip=lead+look;private var emitted=0L
  private val x=DoubleArray(channels);private val level=Array(2){DoubleArray(channels)};private val out=FloatArray(channels)
  private val band=DoubleArray(channels);private val peakNow=DoubleArray(channels)
  var maximumReductionDb=0.0; private set
  var shMaximumDb=0.0; private set
  var sMaximumDb=0.0; private set
  var peak=0.0; private set
  init{
   p.validateFor(rate,channels)
   weights=Array(2){binWeights(tg[it],rate)}
   val single=p.detect==Detect.SINGLE_VOCAL
   val qScale=if(single)1.5 else 0.7
   val aScale=if(single)1.0 else 0.8
   val rScale=if(single)1.5 else 0.6
   detectors=Array(2){i->Array(channels){BiquadFilter().also{f->f.configureBandpass(tg[i].freqHz.toFloat(),(tg[i].width.q*qScale).toFloat(),rate)}}}
   for(i in 0 until 2){
    attackCoefficient[i]=exp(-1.0/(rate*(tg[i].attackMs*aScale).coerceAtLeast(0.05)/1000.0))
    releaseCoefficient[i]=exp(-1.0/(rate*(tg[i].releaseMs*rScale).coerceAtLeast(1.0)/1000.0))
    releaseScale[i]=rScale
    holdSamples[i]=((tg[i].holdMs*rate/1000.0).roundToInt()).coerceAtLeast(0)
   }
  }
  fun push(frame:FloatArray,sink:Sink){require(frame.size==channels);process(frame,true,sink)}
  fun finish(sink:Sink){val zero=FloatArray(channels);repeat(look+n+h){process(zero,false,sink)}}
  private fun process(frame:FloatArray,real:Boolean,sink:Sink){
   val t=time;val slot=(t and MASK.toLong()).toInt()
   for(c in 0 until channels)dry[c][slot]=frame[c].toDouble()
   if(p.midSide){x[0]=(frame[0].toDouble()+frame[1])/2.0;x[1]=(frame[0].toDouble()-frame[1])/2.0}
   else for(c in 0 until channels)x[c]=frame[c].toDouble()
   val single=p.detect==Detect.SINGLE_VOCAL
   val mid=if(channels==2 && single)(if(p.midSide)x[0] else (x[0]+x[1])/2.0) else 0.0
   for(i in 0 until 2){
    if(!used[i]){for(c in 0 until channels)reduction[i][c][slot]=0.0;continue}
    val tt=tg[i]
    for(c in 0 until channels){
     val input=if(channels==2 && single)mid else x[c]
     val b=detectors[i][c].process(input.toFloat()).toDouble()
     band[c]=b;var pk=abs(b)
     if(p.oversample){
      val hh=hist[i][c];val s0=hh[0];val s1=hh[1];val s2=hh[2];val s3=b
      for(quarter in 1..3){
       val u=quarter/4.0
       val v=0.5*((2*s1)+(-s0+s2)*u+(2*s0-5*s1+4*s2-s3)*u*u+(-s0+3*s1-3*s2+s3)*u*u*u)
       pk=max(pk,abs(v))
      }
      hh[0]=s1;hh[1]=s2;hh[2]=s3
     }
     if(tt.detector==LevelDetector.RMS){meanSquare[i][c]=rmsDecay*meanSquare[i][c]+(1.0-rmsDecay)*b*b;envelope[i][c]=sqrt(meanSquare[i][c])}
     else envelope[i][c]=max(pk,envelope[i][c]*decay)
     peakNow[c]=envelope[i][c]
    }
    for(c in 0 until channels){
     var e=peakNow[c]
     if(channels==2 && !single){val mean=(peakNow[0]*peakNow[0]+peakNow[1]*peakNow[1])/2.0;e=sqrt((1-link)*peakNow[c]*peakNow[c]+link*mean)}
     val levelDb=20*log10(max(e,1e-9))
     val required=min(tt.maxReductionDb,DynamicsAudio.compressionReduction(levelDb,tt.thresholdDb,tt.ratio,tt.kneeDb))
     if(required>=smooth[i][c]){
      holdLeft[i][c]=holdSamples[i]
      smooth[i][c]=attackCoefficient[i]*smooth[i][c]+(1-attackCoefficient[i])*required
     } else if(holdLeft[i][c]>0){
      holdLeft[i][c]--
     } else {
      val coefficient=if(tt.programRelease){
       val depth=(smooth[i][c]/tt.maxReductionDb.coerceAtLeast(0.001)).coerceIn(0.0,1.0)
       exp(-1.0/(rate*(tt.releaseMs*releaseScale[i]*(1.0+3.0*depth)).coerceAtLeast(1.0)/1000.0))
      } else releaseCoefficient[i]
      smooth[i][c]=coefficient*smooth[i][c]+(1-coefficient)*required
     }
     level[i][c]=smooth[i][c]
     makeupAverage[i][c]=makeupDecay*makeupAverage[i][c]+(1.0-makeupDecay)*smooth[i][c]
    }
    for(c in 0 until channels){
     val g=level[i][c]
     reduction[i][c][slot]=g
     maximumReductionDb=max(maximumReductionDb,g)
     if(i==0)shMaximumDb=max(shMaximumDb,g) else sMaximumDb=max(sMaximumDb,g)
    }
   }
   for(c in 0 until channels){
    delayed[c][slot]=x[c]
    buf[c][fill]=if(t>=look)delayed[c][((t-look) and MASK.toLong()).toInt()] else 0.0
   }
   fill++;time++;if(real)realIn++
   if(fill==n){frame(t,sink);for(c in 0 until channels)System.arraycopy(buf[c],h,buf[c],0,n-h);fill=n-h}
  }
  private fun frame(lastTime:Long,sink:Sink){
   val centre=lastTime-(n-1)+n/2
   for(c in 0 until channels){
    java.util.Arrays.fill(mask,1.0)
    for(i in 0 until 2){
     if(!used[i])continue
     var deepest=0.0
     for(u in (centre-h/2) until (centre+h/2)){if(u>=0)deepest=max(deepest,reduction[i][c][(u and MASK.toLong()).toInt()])}
     val applied=if(tg[i].autoMakeup)max(0.0,deepest-0.5*makeupAverage[i][c]) else deepest
     val gain=10.0.pow(-applied/20.0)
     val mixed=1.0-(1.0-gain)*(tg[i].mixPct/100.0)
     for(k in 0 until bins)mask[k]*=1.0-(1.0-mixed)*weights[i][k]
    }
    for(i in 0 until n){re[i]=buf[c][i]*window[i];im[i]=0.0}
    AudioFft.transform(re,im)
    for(k in 0 until bins){
     val m=mask[k]
     re[k]*=m;im[k]*=m
     if(k in 1 until n-k){val mirror=n-k;re[mirror]=re[k];im[mirror]=-im[k]}
    }
    AudioFft.transform(re,im,true)
    for(i in 0 until n)acc[c][i]+=re[i]*window[i]
   }
   for(i in 0 until h){
    if(skip>0){skip--;continue}
    if(emitted>=realIn)continue
    emit(i,sink)
   }
   for(c in 0 until channels){System.arraycopy(acc[c],h,acc[c],0,n-h);java.util.Arrays.fill(acc[c],n-h,n,0.0)}
  }
  private fun emit(i:Int,sink:Sink){
   val e=(emitted and MASK.toLong()).toInt()
   val none=!used[0] && !used[1]
   val w0=acc[0][i]/2.0;val w1=if(channels==2)acc[1][i]/2.0 else 0.0
   val wet0:Double;val wet1:Double
   if(p.midSide){wet0=w0+w1;wet1=w0-w1}else{wet0=w0;wet1=w1}
   for(c in 0 until channels){
    val d=dry[c][e];val w=if(c==0)wet0 else wet1
    val value=if(none)(if(listenAny)0.0 else d) else if(listenAny)d-w else w
    require(value.isFinite()){"De-esser output exceeded float range"}
    out[c]=value.toFloat();peak=max(peak,abs(out[c].toDouble()))
   }
   emitted++
   sink.put(out)
  }
 }

 data class Report(val maximumReductionDb:Double,val samplePeak:Double,val shMaximumDb:Double=0.0,val sMaximumDb:Double=0.0)

 fun render(input:File,output:File,p:Parameters,cancelled:()->Boolean={false}):Report {
  p.validate()
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile){"Choose a new de-esser output"}
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"De-esser working input must be nonempty float WAV"}
  require(info.channels in 1..2){"De-esser needs a mono or stereo file"}
  val engine=Engine(info.sampleRate,info.channels,p)
  val identity=snapshot.identity
  val temporary=File.createTempFile(".deesser_render_",".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temporary,"rw").use{target->
    source.seek(info.dataOffset);target.write(ByteArray(44))
    val bytes=ByteArray(4096*info.frameSize);val readBuffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val outBytes=ByteArray(64*1024);val out=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
    val sink=Sink{f->
     if(out.position()+4*info.channels>out.capacity()){target.write(outBytes,0,out.position());out.clear()}
     for(c in 0 until info.channels)out.putFloat(f[c])
    }
    val frame=FloatArray(info.channels)
    var remaining=info.dataSize
    while(remaining>0){
     if(cancelled())throw CancellationException("De-esser render cancelled")
     val count=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,count)
     for(offset in 0 until count step info.frameSize){
      for(c in 0 until info.channels){val v=readBuffer.getFloat(offset+c*4);require(v.isFinite()){"De-esser input has non-finite samples"};frame[c]=v}
      engine.push(frame,sink)
     }
     remaining-=count
    }
    engine.finish(sink)
    target.write(outBytes,0,out.position())
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity){"De-esser input changed"}
   if(cancelled())throw CancellationException("De-esser render cancelled")
   Files.move(temporary.toPath(),output.toPath())
   return Report(engine.maximumReductionDb,engine.peak,engine.shMaximumDb,engine.sMaximumDb)
  } finally { temporary.delete() }
 }
}
