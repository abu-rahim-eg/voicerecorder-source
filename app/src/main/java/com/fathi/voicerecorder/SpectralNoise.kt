package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Profile-based spectral subtraction with bounded STFT overlap-add. Not a speech classifier. */
internal object SpectralNoise {
 data class Region(val fromHz: Int=100,val toHz: Int=1000,val amount: Int=0,val enabled: Boolean=true,val muted: Boolean=false)
 data class Parameters(val profileStartMs: Long=0,val profileDurationMs: Int=500,val subtraction: Double=1.0,val floorDb: Double=-30.0,val mix: Int=100,val regions: List<Region> = emptyList(),val muteRanges:List<Pair<Int,Int>> = emptyList(),val processingRegions:List<SpectralRegion.Settings> = emptyList()) {
  fun validate(rate: Int,totalFrames: Long) {
   require(profileStartMs>=0 && profileDurationMs in 20..10000 && subtraction.isFinite() && subtraction in 0.0..8.0 && floorDb.isFinite() && floorDb in -100.0..0.0 && mix in 0..100 && regions.size<=20)
   require(profileStartMs<=Long.MAX_VALUE/rate)
   require(profileStartMs*rate/1000<totalFrames) {"Noise profile starts outside file"}
   require(processingRegions.size<=64);processingRegions.forEach {it.validate(rate)}
   require(muteRanges.size<=64) {"At most 64 mute ranges"}
   require(muteRanges.all {it.first>=0 && it.second>it.first && it.second<=rate/2}) {"Mute range outside file frequency range"}
   require(regions.all {it.fromHz>=0 && it.toHz>it.fromHz && it.toHz<=rate/2 && it.amount in 0..100}) {"Noise region outside file frequency range"}
  }
 }
 data class Report(val profileFrames: Long,val samplePeak: Double)
 fun render(input: File,output: File,p: Parameters,cancelled: ()->Boolean={false}): Report = renderInternal(input,output,p,null,cancelled)
 /** Separate listening-only path. No solo flag is stored in processing parameters or saved drafts. */
 fun renderRegionAudition(input:File,output:File,region:Region,cancelled:()->Boolean={false}):Report =
  renderInternal(input,output,Parameters(subtraction=0.0),region,cancelled)
 private fun renderInternal(input: File,output: File,p: Parameters,audition:Region?,cancelled: ()->Boolean): Report {
  require(!output.exists() && input.canonicalFile!=output.canonicalFile)
  val info=WavIO.read(input);require(info.bits==32 && info.encoding==3 && info.dataSize>0) {"Spectral working input must be float WAV"}
  val total=info.dataSize/info.frameSize;p.validate(info.sampleRate,total)
  audition?.let {require(it.fromHz>=0 && it.toHz>it.fromHz && it.toHz<=info.sampleRate/2) {"Audition frequency range outside file"}}
  val identity=DraftJournal.identity(input,cancelled);val n=1024;val hop=n/2
  // Parameters are fixed for this render: do not allocate a filtered region list per FFT bin.
  val strengthByBin=DoubleArray(n) {k ->
   val frequency=min(k,n-k).toDouble()*info.sampleRate/n
   if(p.regions.isEmpty())1.0 else p.regions.asSequence().filter {it.enabled && frequency>=it.fromHz && frequency<=it.toHz}.maxOfOrNull {it.amount/100.0} ?: 0.0
  }
  val mutedByBin=BooleanArray(n) {k ->val hz=min(k,n-k).toDouble()*info.sampleRate/n;p.muteRanges.any {hz>=it.first && hz<=it.second} || p.regions.any {it.enabled && it.muted && hz>=it.fromHz && hz<=it.toHz}}
  val auditionByBin=BooleanArray(n) {k ->val hz=min(k,n-k).toDouble()*info.sampleRate/n;audition==null || (hz>=audition.fromHz && hz<=audition.toHz)}
  val regionBins=p.processingRegions.map {region ->(0 until n).filter {k ->val hz=min(k,n-k).toDouble()*info.sampleRate/n;hz>=region.fromHz && hz<=region.toHz}.toIntArray()}
  val envelopes=Array(info.channels) {p.processingRegions.map {SpectralRegion.Envelope(it,hop*1000.0/info.sampleRate)}}
  val regionGains=DoubleArray(p.processingRegions.size)
  val regionGainByBin=DoubleArray(n)
  val window=DoubleArray(n) {sqrt(.5-.5*cos(2*PI*it/n))};val real=DoubleArray(n);val imag=DoubleArray(n)
  val noise=Array(info.channels) {DoubleArray(n)};val accum=Array(info.channels) {DoubleArray(n)};val weights=DoubleArray(n)
  val bytes=ByteArray(n*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  val from=p.profileStartMs*info.sampleRate/1000;val profileEnd=min(total,from+p.profileDurationMs.toLong()*info.sampleRate/1000);require(profileEnd>from)
  var profileWindows=0;var peak=0.0;var complete=false
  try {
   RandomAccessFile(input,"r").use {source ->
    fun readFrame(start: Long) {
     bytes.fill(0);val begin=max(0,start);val end=min(total,start+n)
     if(end>begin) {source.seek(info.dataOffset+begin*info.frameSize);source.readFully(bytes,((begin-start)*info.frameSize).toInt(),((end-begin)*info.frameSize).toInt())}
    }
    var profile=from
    while(profile<profileEnd) {
     if(cancelled())throw CancellationException("Noise profile cancelled")
     readFrame(profile)
     for(c in 0 until info.channels) {
      for(i in 0 until n) {val x=if(profile+i<profileEnd)buffer.getFloat(i*info.frameSize+c*4).toDouble() else 0.0;require(x.isFinite());real[i]=x*window[i];imag[i]=0.0}
      AudioFft.transform(real,imag)
      for(k in 0 until n)noise[c][k]+=real[k]*real[k]+imag[k]*imag[k]
     }
     profileWindows++;profile+=hop
    }
    for(c in noise.indices)for(k in 0 until n)noise[c][k]=noise[c][k]/profileWindows.toDouble()
    RandomAccessFile(output,"rw").use {target ->
     target.write(ByteArray(44));var start=-hop.toLong();val outBytes=ByteArray(hop*info.frameSize);val outBuffer=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
     val floor=10.0.pow(p.floorDb/20);val mix=p.mix/100.0
     while(start<total) {
      if(cancelled())throw CancellationException("Spectral denoise cancelled")
      readFrame(start)
      for(c in 0 until info.channels) {
       for(i in 0 until n) {val x=buffer.getFloat(i*info.frameSize+c*4).toDouble();require(x.isFinite());real[i]=x*window[i];imag[i]=0.0}
       AudioFft.transform(real,imag)
       regionGainByBin.fill(1.0)
       for(index in p.processingRegions.indices) {
        val region=p.processingRegions[index];if(!region.enabled)continue
        var energy=0.0;for(k in regionBins[index])energy+=real[k]*real[k]+imag[k]*imag[k]
        // Parseval/window-energy normalization: region RMS, independent detector per channel.
        regionGains[index]=envelopes[c][index].gain(sqrt(energy/(n*n/2.0)))
        for(k in regionBins[index])regionGainByBin[k]=min(regionGainByBin[k],regionGains[index])
       }
       for(k in 0 until n) {
        val power=real[k]*real[k]+imag[k]*imag[k]
        val wet=if(mutedByBin[k])0.0 else if(power<=1e-30)1.0 else sqrt(max(floor*floor,1-p.subtraction*strengthByBin[k]*noise[c][k]/power))
        val gain=if(!auditionByBin[k])0.0 else 1-mix+mix*min(wet,regionGainByBin[k]);real[k]*=gain;imag[k]*=gain
       }
       AudioFft.transform(real,imag,true)
       for(i in 0 until n)accum[c][i]+=real[i]*window[i]
      }
      for(i in 0 until n)weights[i]+=window[i]*window[i]
      if(start>=0) {
       val count=min(hop.toLong(),total-start).toInt()
       for(i in 0 until count)for(c in 0 until info.channels) {
        val value=(if(weights[i]>1e-20)accum[c][i]/weights[i] else 0.0).toFloat();require(value.isFinite());peak=max(peak,abs(value.toDouble()));outBuffer.putFloat(i*info.frameSize+c*4,value)
       }
       target.write(outBytes,0,count*info.frameSize)
      }
      for(c in accum.indices) {System.arraycopy(accum[c],hop,accum[c],0,hop);java.util.Arrays.fill(accum[c],hop,n,0.0)}
      System.arraycopy(weights,hop,weights,0,hop);java.util.Arrays.fill(weights,hop,n,0.0);start+=hop
     }
     WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
    }
   }
   check(DraftJournal.identity(input,cancelled)==identity) {"Spectral input changed"};if(cancelled())throw CancellationException("Spectral cancelled")
   complete=true;return Report(profileEnd-from,peak)
  } finally {if(!complete)output.delete()}
 }
}
