package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Limiter to processors_v1.json (17 controls), used by the ordered filter list.
 * Look-ahead peak window, linked or independent channels, optional true peak reading (interpolated peaks at the chosen
 * oversampling), automatic or manual release, input gain, unity, DC filter, audition, dither with optional noise shaping,
 * mid and side, and an overall mix. Same number of frames out as in. Latency is compensated.
 * The ceiling is held on every sample after the gain stage. The true peak reading is an interpolated estimate, not proof,
 * and dither can add up to about one and a half steps of the chosen bit depth. */
internal object Limiter {
 private const val RING=8192
 private const val MASK=RING-1
 private const val TAPS=16
 private const val LAG=7
 val ALGORITHMS=listOf("transparent","punchy","dynamic","allround","aggressive","modern","bus","safe")
 /** My definition of each algorithm, not the spec's. attackScale multiplies the attack time. Auto release goes from
 * fastMs on short peaks to slowMs on long ones. marginDb keeps the ceiling a little lower. */
 data class Preset(val attackScale:Double,val fastMs:Double,val slowMs:Double,val marginDb:Double,val description:String)
 val PRESETS=listOf(
  Preset(1.5,50.0,600.0,0.0,"transparent: gentle attack, slow release, least audible"),
  Preset(0.5,20.0,200.0,0.0,"punchy: fast attack and release, keeps drums lively"),
  Preset(1.0,30.0,800.0,0.0,"dynamic: quick on short peaks, very slow on long ones"),
  Preset(1.0,40.0,400.0,0.0,"allround: balanced for most material"),
  Preset(0.25,10.0,120.0,0.0,"aggressive: fastest attack and release, loudest result"),
  Preset(0.75,25.0,300.0,0.0,"modern: fairly fast, tight and loud"),
  Preset(2.0,80.0,1000.0,0.0,"bus: slow and smooth, glues a mix together"),
  Preset(1.0,100.0,1000.0,0.5,"safe: slow release and half a decibel of extra headroom")
 )
 val OVERSAMPLE_FACTORS=intArrayOf(1,2,4,8,16,32)

 data class Parameters(
  val algorithm:Int=3,val ceilingDb:Double=-1.0,val truePeak:Boolean=true,val lookaheadMs:Double=3.0,val attackMs:Double=0.5,
  val autoRelease:Boolean=true,val releaseMs:Double=120.0,val linkPct:Int=100,val midSide:Boolean=false,val oversample:Int=2,
  val inputGainDb:Double=0.0,val unity:Boolean=false,val dcFilter:Boolean=false,val audition:Boolean=false,
  val dither:Int=0,val noiseShaping:Boolean=false,val mixPct:Int=100,
  /** Spoken once when a file saved by an older version is opened. Not stored in the file. */
  val notice:String=""
 ) {
  fun validate() {
   require(listOf(ceilingDb,lookaheadMs,attackMs,releaseMs,inputGainDb).all{it.isFinite()}){"Every limiter setting has to be a real number. Nothing was changed."}
   require(algorithm in 0..7){SettingsRefusal.say("limiter algorithm", "one of the eight it offers")}
   require(ceilingDb in -30.0..0.0){SettingsRefusal.say("output ceiling", "from minus 30 to 0 decibels")}
   require(lookaheadMs in 0.0..10.0){SettingsRefusal.say("look-ahead", "from 0 to 10 milliseconds")}
   require(attackMs in 0.0..10.0){SettingsRefusal.say("attack", "from 0 to 10 milliseconds")}
   require(releaseMs in 10.0..1000.0){SettingsRefusal.say("release", "from 10 milliseconds to 1 second")}
   require(linkPct in 0..100){SettingsRefusal.say("channel link", "from 0 to 100 percent")}
   require(oversample in 0..5){SettingsRefusal.say("oversampling", "off or 2 to 32 times")}
   require(inputGainDb in -24.0..24.0){SettingsRefusal.say("input gain", "from minus 24 to 24 decibels")}
   require(dither in 0..2){SettingsRefusal.say("dither", "off, 16 bit or 24 bit")}
   require(mixPct in 0..100){SettingsRefusal.say("mix", "from 0 to 100 percent")}
  }
  fun validateFor(rate:Int,channels:Int) {
   validate()
   require(rate in 8000..192000){"This file's sample rate is not one Studio Pro can work with. Nothing was changed."}
   require(channels in 1..2){"This file has a channel count the limiter cannot work with. Nothing was changed."}
   if(midSide)require(channels==2){"Mid and side needs a stereo file, and this one has "+channels+" channel"+(if(channels==1)"" else "s")+". Nothing was changed."}
  }
 }

 /** Builds the new settings from an older saved limiter. Out of range values are moved to the nearest end and said. */
 fun fromLegacy(d:DynamicsAudio.Parameters):Parameters {
  val notes=ArrayList<String>()
  fun fit(name:String,value:Double,lo:Double,hi:Double,say:(Double)->String):Double{
   val v=value.coerceIn(lo,hi)
   if(v!=value)notes.add(name+" "+say(value)+" moved to "+say(v))
   return v
  }
  val ceiling=fit("ceiling",d.ceilingDb,-30.0,0.0){SpokenLevel.halfLevel(it)}
  val look=fit("look-ahead",d.lookaheadMs,0.0,10.0){SpokenLevel.tenthsPhrase((it*10).roundToInt())}
  val attack=fit("attack",d.attackMs,0.0,10.0){SpokenLevel.tenthsPhrase((it*10).roundToInt())}
  val release=fit("release",d.releaseMs,10.0,1000.0){SpokenLevel.tenthsPhrase((it*10).roundToInt())}
  val factor=if(d.oversampling>=32)5 else if(d.oversampling>=16)4 else if(d.oversampling>=8)3 else if(d.oversampling>=4)2 else if(d.oversampling>=2)1 else 0
  val mix=(d.mix.coerceIn(0.0,1.0)*100).roundToInt()/5*5
  val note=if(notes.isEmpty())"" else "Limiter opened from an older file. "+notes.joinToString(", ")+"."
  return Parameters(ceilingDb=Math.round(ceiling*10)/10.0,truePeak=d.truePeakGuard,lookaheadMs=Math.round(look*2)/2.0,attackMs=Math.round(attack*10)/10.0,
   autoRelease=false,releaseMs=Math.round(release/10)*10.0,oversample=factor,mixPct=mix,notice=note)
 }

 data class Report(val maximumReductionDb:Double,val samplePeak:Double)

 fun interface Sink { fun put(frame:FloatArray) }

 /** One pass streaming engine. push every input frame, then finish. */
 class Engine(private val rate:Int,private val n:Int,private val p:Parameters) {
  private val preset=PRESETS[p.algorithm]
  private val look=(p.lookaheadMs*rate/1000).toInt()
  private val delay=look+LAG
  private val ceilingLin=10.0.pow((p.ceilingDb-preset.marginDb)/20)
  private val factor=if(p.truePeak)OVERSAMPLE_FACTORS[p.oversample] else 1
  private val inGain=10.0.pow(p.inputGainDb/20)
  private val unityGain=if(p.unity)10.0.pow(-p.inputGainDb/20) else 1.0
  private val attackCoef=if(p.attackMs==0.0)0.0 else exp(-1.0/(p.attackMs*preset.attackScale*rate/1000))
  private val link=p.linkPct/100.0
  private val mix=p.mixPct/100.0
  private val dcR=1.0-2*Math.PI*5.0/rate
  private val dcX=DoubleArray(n);private val dcY=DoubleArray(n)
  private val sg=Array(n){DoubleArray(RING)};private val org=Array(n){DoubleArray(RING)}
  private val h=Array(n){DoubleArray(TAPS)}
  private val dqIdx=Array(n){LongArray(RING)};private val dqVal=Array(n){DoubleArray(RING)};private val dqHead=IntArray(n);private val dqTail=IntArray(n)
  private val gain=DoubleArray(n){1.0}
  private var arrived=0L;private var real=Long.MAX_VALUE;private var episode=0L
  private val rnd=java.util.Random(12345L);private val ditherErr=DoubleArray(n)
  var maximumReductionDb=0.0;private set
  var peak=0.0;private set
  private val d=DoubleArray(n);private val out=FloatArray(n)

  /** Windowed sinc taps for the points between two samples, one row per fraction k/factor. */
  private val kernel=Array(factor){k->val t=k.toDouble()/factor;DoubleArray(TAPS){m->val x=m-(LAG)-t
   if(abs(x)>=TAPS/2.0)0.0 else {val sinc=if(abs(x)<1e-12)1.0 else Math.sin(Math.PI*x)/(Math.PI*x);sinc*0.5*(1+Math.cos(Math.PI*x/(TAPS/2.0)))}}}

  private fun toDetect(l:Double,r:Double,c:Int):Double=if(p.midSide && n==2)(if(c==0)(l+r)/2 else (l-r)/2) else if(c==0)l else r

  fun push(frame:FloatArray,sink:Sink) {
   val slot=(arrived and MASK.toLong()).toInt()
   for(c in 0 until n){
    val x=frame[c].toDouble();org[c][slot]=x
    var y=x
    if(p.dcFilter){y=x-dcX[c]+dcR*dcY[c];dcX[c]=x;dcY[c]=y}
    sg[c][slot]=y*inGain
   }
   for(c in 0 until n){
    val v=if(n==2)toDetect(sg[0][slot],sg[1][slot],c) else sg[0][slot]
    val q=h[c];System.arraycopy(q,1,q,0,TAPS-1);q[TAPS-1]=v
   }
   if(arrived>=LAG){
    val index=arrived-LAG
    for(c in 0 until n){
     val q=h[c];var pk=abs(q[LAG+1])
     // the segment between the two middle taps is read here, so every gap between samples is covered once
     for(k in 1 until factor){val w=kernel[k];var s=0.0;for(m in 0 until TAPS)s+=q[m]*w[m];s=abs(s);if(s>pk)pk=s}
     var head=dqHead[c];var tail=dqTail[c]
     while(tail!=head && dqVal[c][(tail-1) and MASK]<=pk)tail--
     dqIdx[c][tail and MASK]=index;dqVal[c][tail and MASK]=pk;tail++
     dqHead[c]=head;dqTail[c]=tail
    }
   }
   val i=arrived-delay
   arrived++
   if(i>=0 && i<real)emit(i,sink)
  }

  private fun emit(i:Long,sink:Sink) {
   val slot=(i and MASK.toLong()).toInt()
   val desired=DoubleArray(n);val safe=DoubleArray(n)
   for(c in 0 until n){
    while(dqHead[c]!=dqTail[c] && dqIdx[c][dqHead[c] and MASK]<i)dqHead[c]++
    val future=if(dqHead[c]==dqTail[c])0.0 else dqVal[c][dqHead[c] and MASK]
    desired[c]=if(future>ceilingLin)ceilingLin/future else 1.0
    val v=if(n==2)toDetect(sg[0][slot],sg[1][slot],c) else sg[0][slot]
    d[c]=v;safe[c]=if(abs(v)>ceilingLin)ceilingLin/abs(v) else 1.0
   }
   if(n==2){
    val m=min(desired[0],desired[1]);val s=min(safe[0],safe[1])
    for(c in 0 until 2){desired[c]=link*m+(1-link)*desired[c];safe[c]=link*s+(1-link)*safe[c]}
   }
   val lowest=gain.minOrNull() ?: 1.0
   if(lowest<0.995)episode++ else episode=0
   val epsMs=episode*1000.0/rate
   val relMs=if(p.autoRelease)preset.fastMs+(preset.slowMs-preset.fastMs)*min(1.0,epsMs/300.0) else p.releaseMs
   val relCoef=exp(-1.0/(relMs*rate/1000))
   val wet=DoubleArray(n)
   for(c in 0 until n){
    val coef=if(desired[c]<gain[c])attackCoef else relCoef
    gain[c]=coef*gain[c]+(1-coef)*desired[c]
    val applied=min(gain[c],safe[c])
    if(applied>0)maximumReductionDb=max(maximumReductionDb,-20*log10(applied))
    wet[c]=d[c]*applied
   }
   val left:Double;val right:Double
   if(n==2 && p.midSide){left=wet[0]+wet[1];right=wet[0]-wet[1]} else {left=wet[0];right=if(n==2)wet[1] else 0.0}
   val lr=doubleArrayOf(left,right)
   for(c in 0 until n)lr[c]*=unityGain
   var pk=0.0;for(c in 0 until n)pk=max(pk,abs(lr[c]))
   val cap=if(pk>ceilingLin)ceilingLin/pk else 1.0
   for(c in 0 until n){
    lr[c]*=cap
    var v=if(p.audition)sg[c][slot]-lr[c] else org[c][slot]*(1-mix)+lr[c]*mix
    if(p.dither>0){
     val lsb=if(p.dither==1)1.0/32768 else 1.0/8388608
     val u=if(p.noiseShaping)v-ditherErr[c] else v
     val tpdf=(rnd.nextDouble()-rnd.nextDouble())*lsb
     val qv=Math.round((u+tpdf)/lsb)*lsb
     ditherErr[c]=if(p.noiseShaping)qv-u else 0.0
     v=qv
    }
    out[c]=v.toFloat();peak=max(peak,abs(v))
   }
   sink.put(out)
  }

  fun finish(sink:Sink) {
   real=arrived
   val zero=FloatArray(n)
   repeat(delay){push(zero,sink)}
  }
 }

 fun render(input:File,output:File,p:Parameters,cancelled:()->Boolean={false}):Report {
  p.validate()
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile){"Choose a new limiter output"}
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Limiter working input must be nonempty float WAV"}
  require(info.channels in 1..2){"Limiter needs a mono or stereo file"}
  p.validateFor(info.sampleRate,info.channels)
  val engine=Engine(info.sampleRate,info.channels,p)
  val identity=snapshot.identity
  val temporary=File.createTempFile(".limiter2_render_",".wav.part",output.absoluteFile.parentFile)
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
     if(cancelled())throw CancellationException("Limiter render cancelled")
     val count=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,count)
     for(offset in 0 until count step info.frameSize){
      for(c in 0 until info.channels){val v=readBuffer.getFloat(offset+c*4);require(v.isFinite()){"Limiter input has non-finite samples"};frame[c]=v}
      engine.push(frame,sink)
     }
     remaining-=count
    }
    engine.finish(sink)
    target.write(outBytes,0,out.position())
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity){"Limiter input changed"}
   if(cancelled())throw CancellationException("Limiter render cancelled")
   Files.move(temporary.toPath(),output.toPath())
   return Report(engine.maximumReductionDb,engine.peak)
  } finally { temporary.delete() }
 }
}
