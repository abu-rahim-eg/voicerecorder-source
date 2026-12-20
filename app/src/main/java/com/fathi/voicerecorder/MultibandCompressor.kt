package com.fathi.voicerecorder
import kotlin.math.*

/** Three-band offline dynamics. LR split, phase-matched dry path, finite look-ahead storage. */
internal object MultibandCompressor {
 data class Band(val thresholdDb:Double=-24.0,val ratio:Double=2.0,val attackMs:Double=10.0,val releaseMs:Double=150.0,val kneeDb:Double=6.0,val makeupDb:Double=0.0,val bypass:Boolean=false,val solo:Boolean=false,val stereoLink:Boolean=true){
  fun validate(){require(listOf(thresholdDb,ratio,attackMs,releaseMs,kneeDb,makeupDb).all{it.isFinite()});require(thresholdDb in -80.0..0.0 && ratio in 1.0..40.0 && attackMs in 0.0..1000.0 && releaseMs in 1.0..5000.0 && kneeDb in 0.0..24.0 && makeupDb in -24.0..24.0)}
 }
 data class Parameters(val lowHz:Int=120,val highHz:Int=4000,val slope:Int=24,val bands:List<Band> = List(3){Band()},val detector:DynamicsAudio.Detector=DynamicsAudio.Detector.RMS,val rmsMs:Int=10,val mix:Int=100,val outputDb:Double=0.0,val autoMakeup:Boolean=false,val linkBands:Boolean=false,val detectorHighpassHz:Int=0,val lookaheadMs:Int=0,val limiter:Boolean=false,val ceilingDb:Double=-1.0){
  /** Every limit names itself and its range, so a refusal says which value is wrong instead of "failed requirement". */
  fun validate(rate:Int){
   require(rate in 8000..192000){"The multiband compressor needs a rate from 8 kilohertz to 192 kilohertz"}
   require(lowHz in 20..20000 && highHz in 40..30000 && lowHz<highHz && highHz<rate*.49){"Crossovers must be ordered and below 49% of input rate"}
   require(slope in listOf(12,24,48) && bands.size==3){"The slope is 12, 24 or 48 decibels per octave, in three bands"}
   bands.forEach{it.validate()}
   require(rmsMs in 1..200){"The detector window runs from 1 to 200 milliseconds"}
   require(mix in 0..100){"The wet mix runs from 0 to 100 percent"}
   require(outputDb.isFinite() && outputDb in -60.0..24.0){"Output gain runs from minus 60 to 24 decibels"}
   require(detectorHighpassHz in 0..2000){"The detector high pass runs from 0 to 2 kilohertz"}
   require(lookaheadMs in 0..50){"The look-ahead runs from 0 to 50 milliseconds"}
   require(ceilingDb.isFinite() && ceilingDb in -24.0..0.0){"The limiter ceiling runs from minus 24 to 0 true peak decibels"}
  }
  fun replaceBand(index:Int,band:Band):Parameters {require(index in 0..2);band.validate();return copy(bands=if(linkBands)bands.map{it.copy(thresholdDb=band.thresholdDb,ratio=band.ratio,attackMs=band.attackMs,releaseMs=band.releaseMs,kneeDb=band.kneeDb,makeupDb=band.makeupDb)}else bands.mapIndexed{i,b->if(i==index)band else b})}
 }
 fun preset(name:String):Parameters {
  val values=when(name){"Voice"->listOf(doubleArrayOf(-24.0,2.0,25.0,150.0),doubleArrayOf(-22.0,2.5,12.0,100.0),doubleArrayOf(-26.0,2.0,5.0,80.0));"Podcast"->listOf(doubleArrayOf(-26.0,2.5,20.0,180.0),doubleArrayOf(-24.0,3.0,10.0,120.0),doubleArrayOf(-28.0,2.0,4.0,90.0));"Music"->listOf(doubleArrayOf(-18.0,1.5,35.0,220.0),doubleArrayOf(-18.0,1.5,25.0,180.0),doubleArrayOf(-20.0,1.3,12.0,140.0));else->error("Unknown multiband preset")}
  return Parameters(bands=values.map{Band(it[0],it[1],it[2],it[3])})
 }
 /** Cascaded doubled Butterworth half-order sections give LR12/24/48. */
 internal class Pass(rate:Int,hz:Int,slope:Int,private val high:Boolean){
  private val first=slope==12;private val k=tan(PI*hz/rate);private val a=(k-1)/(k+1);private val b=if(high)1/(1+k)else k/(1+k)
  private val x=DoubleArray(2);private val y=DoubleArray(2)
  private val sections:List<BiquadFilter> = if(first)emptyList()else (if(slope==24)listOf(sqrt(.5),sqrt(.5))else listOf(.541196100146197,1.306562964876377,.541196100146197,1.306562964876377)).map{q->BiquadFilter().apply{configure(EqBand(0,hz.toFloat(),0f,q.toFloat(),if(high)FilterType.HIGH_PASS else FilterType.LOW_PASS),rate,q)}}
  fun process(value:Float):Float {var v=value.toDouble();if(first){for(i in 0..1){val out=b*v+(if(high)-b else b)*x[i]-a*y[i];x[i]=v;y[i]=out;v=out};return v.toFloat()};var f=value;for(s in sections)f=s.process(f);return f}
 }
 internal class Split(rate:Int,hz:Int,slope:Int){private val low=Pass(rate,hz,slope,false);private val high=Pass(rate,hz,slope,true);private val sign=if(slope==12)-1 else 1;fun process(x:Float):FloatArray=floatArrayOf(low.process(x),high.process(x)*sign)}
 internal class Crossover(rate:Int,channels:Int,p:Parameters){
  private val first=Array(channels){Split(rate,p.lowHz,p.slope)};private val second=Array(channels){Split(rate,p.highHz,p.slope)};private val phase=Array(channels){Split(rate,p.highHz,p.slope)}
  fun process(frame:FloatArray):Array<FloatArray>{val out=Array(3){FloatArray(frame.size)};for(ch in frame.indices){val a=first[ch].process(frame[ch]);val b=second[ch].process(a[1]);val c=phase[ch].process(a[0]);out[0][ch]=c[0]+c[1];out[1][ch]=b[0];out[2][ch]=b[1]};return out}
 }
 data class Report(val maximumReductionDb:List<Double>,val samplePeak:Double)
 internal fun process(count:Long,rate:Int,channels:Int,p:Parameters,cancelled:()->Boolean,read:()->FloatArray,write:(FloatArray)->Unit):Report {
  p.validate(rate);require(channels in 1..2 && count>0)
  val crossover=Crossover(rate,channels,p);val ahead=p.lookaheadMs*rate/1000;val capacity=ahead+2
  val ring=Array(capacity){Array(3){FloatArray(channels)}}
  val queueIndex=Array(3){Array(channels){LongArray(capacity)}};val queueValue=Array(3){Array(channels){DoubleArray(capacity)}}
  val head=Array(3){IntArray(channels)};val tail=Array(3){IntArray(channels)}
  val detectorFilter=Array(3){Array(channels){BiquadFilter().apply{if(p.detectorHighpassHz>0)configure(EqBand(0,p.detectorHighpassHz.toFloat(),0f,.70710677f,FilterType.HIGH_PASS),rate)}}}
  val energy=Array(3){DoubleArray(channels)};val reduction=Array(3){DoubleArray(channels)};val maxReduction=DoubleArray(3)
  val attack=p.bands.map{if(it.attackMs==0.0)0.0 else exp(-1/(rate*it.attackMs/1000))};val release=p.bands.map{exp(-1/(rate*it.releaseMs/1000))};val rms=exp(-1.0/(rate*p.rmsMs/1000))
  val output=10.0.pow(p.outputDb/20);var peak=0.0;var loaded=0L;val anySolo=p.bands.any{it.solo}
  fun load(){val dry=read();require(dry.size==channels && dry.all{it.isFinite()});val band=crossover.process(dry);ring[(loaded%capacity).toInt()]=band
   for(b in 0..2){val settings=p.bands[b];val levels=DoubleArray(channels){ch->val x=detectorFilter[b][ch].process(band[b][ch]).toDouble();energy[b][ch]=rms*energy[b][ch]+(1-rms)*x*x;if(p.detector==DynamicsAudio.Detector.RMS)sqrt(energy[b][ch])else abs(x)}
    for(ch in 0 until channels){val level=if(settings.stereoLink)levels.maxOrNull()!! else levels[ch];val db=20*log10(level.coerceAtLeast(1e-12));val value=if(settings.bypass)0.0 else DynamicsAudio.compressionReduction(db,settings.thresholdDb,settings.ratio,settings.kneeDb)
     while(head[b][ch]!=tail[b][ch]){val previous=(tail[b][ch]-1+capacity)%capacity;if(queueValue[b][ch][previous]>value)break;tail[b][ch]=previous};queueIndex[b][ch][tail[b][ch]]=loaded;queueValue[b][ch][tail[b][ch]]=value;tail[b][ch]=(tail[b][ch]+1)%capacity
    }
   };loaded++
  }
  for(i in 0 until count){if(i%512==0L && cancelled())throw java.util.concurrent.CancellationException("Multiband cancelled");while(loaded<count && loaded<=i+ahead)load();val samples=ring[(i%capacity).toInt()];val result=FloatArray(channels)
   for(ch in 0 until channels){var wet=0.0;var dry=0.0
    for(b in 0..2){val s=p.bands[b];while(head[b][ch]!=tail[b][ch] && queueIndex[b][ch][head[b][ch]]<i)head[b][ch]=(head[b][ch]+1)%capacity;val required=if(head[b][ch]==tail[b][ch])0.0 else queueValue[b][ch][head[b][ch]];val coefficient=if(required>reduction[b][ch])attack[b]else release[b];reduction[b][ch]=required+coefficient*(reduction[b][ch]-required);maxReduction[b]=max(maxReduction[b],reduction[b][ch])
     if(!anySolo || s.solo){val value=samples[b][ch].toDouble();dry+=value;val auto=if(p.autoMakeup && !s.bypass)DynamicsAudio.compressionReduction(0.0,s.thresholdDb,s.ratio,s.kneeDb)/2 else 0.0;val gain=if(s.bypass)1.0 else 10.0.pow((s.makeupDb+auto-reduction[b][ch])/20);wet+=value*gain}
    }
    var value=(dry*(1-p.mix/100.0)+wet*(p.mix/100.0))*output;require(value.isFinite() && value.toFloat().isFinite()){"Multiband output outside float range"};result[ch]=value.toFloat();peak=max(peak,abs(result[ch].toDouble()))
   };write(result)
  };return Report(maxReduction.toList(),peak)
 }
 fun render(input:java.io.File,output:java.io.File,p:Parameters,cancelled:()->Boolean={false}):Report {
  require(!output.exists() && !java.nio.file.Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0);p.validate(info.sampleRate)
  val temp=java.io.File.createTempFile(".multiband_", ".wav",output.absoluteFile.parentFile)
  try{val report=java.io.RandomAccessFile(input,"r").use{source->source.seek(info.dataOffset);java.io.RandomAccessFile(temp,"rw").use{target->target.write(ByteArray(44));val reader=java.io.DataInputStream(java.io.BufferedInputStream(java.io.FileInputStream(source.fd)));val writer=java.io.BufferedOutputStream(java.io.FileOutputStream(target.fd))
   val answer=process(info.dataSize/info.frameSize,info.sampleRate,info.channels,p,cancelled,read={FloatArray(info.channels){Float.fromBits(Integer.reverseBytes(reader.readInt()))}},write={frame->for(x in frame){val bits=x.toBits();repeat(4){writer.write(bits ushr(it*8))}}});writer.flush();WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync();answer
  }}
  check(DraftJournal.identity(input,cancelled)==snapshot.identity){"Multiband source changed"};if(cancelled())throw java.util.concurrent.CancellationException("Multiband cancelled")
  if(p.limiter){val limited=java.io.File(temp.parentFile,temp.name+".limited");try{LookaheadLimiter.render(temp,limited,DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,attackMs=0.0,releaseMs=100.0,ceilingDb=p.ceilingDb,lookaheadMs=5.0),cancelled);check(DraftJournal.identity(input,cancelled)==snapshot.identity);java.nio.file.Files.move(limited.toPath(),output.toPath())}finally{limited.delete()}}else java.nio.file.Files.move(temp.toPath(),output.toPath())
  return report.copy(samplePeak=if(p.limiter)minOf(report.samplePeak,10.0.pow(p.ceilingDb/20))else report.samplePeak)
  }finally{temp.delete()}
 }
}
