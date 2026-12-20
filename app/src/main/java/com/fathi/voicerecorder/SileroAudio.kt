package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Duration-preserving speech gate. Disk-backed decisions keep long-file memory bounded. */
internal object SileroAudio {
 interface Detector {fun probability(samples: FloatArray): Float}
 data class Parameters(val threshold: Float=.5f,val releaseThreshold: Float=.35f,val minimumSpeechMs: Int=250,val minimumSilenceMs: Int=100,val paddingMs: Int=100,val attenuationDb: Double=-40.0,val mix: Int=100,val attackMs: Int=5,val releaseMs: Int=50) {
  fun validate() {
   require(threshold in 0f..1f) { SettingsRefusal.say("speech threshold", "from 0 to 100 percent") }
   require(releaseThreshold in 0f..threshold) { SettingsRefusal.say("release threshold", "no higher than the speech threshold") }
   require(minimumSpeechMs in 0..10000) { SettingsRefusal.say("shortest speech", "from 0 to 10 seconds") }
   require(minimumSilenceMs in 0..10000) { SettingsRefusal.say("shortest silence", "from 0 to 10 seconds") }
   require(paddingMs in 0..2000) { SettingsRefusal.say("padding", "from 0 to 2 seconds") }
   require(attenuationDb in -100.0..0.0) { SettingsRefusal.say("attenuation", "from minus 100 to 0 decibels") }
   require(mix in 0..100) { SettingsRefusal.say("wet mix", "from 0 to 100 percent") }
   require(attackMs in 0..500) { SettingsRefusal.say("attack", "from 0 to 500 milliseconds") }
   require(releaseMs in 0..2000) { SettingsRefusal.say("release", "from 0 to 2 seconds") }
  }
 }
 data class Report(val windows: Long,val speechWindows: Long)
 fun render(input: File,output: File,p: Parameters,detector: Detector,cancelled: ()->Boolean={false}): Report {
  p.validate();require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val sourceSnapshot=VerifiedWavSource.capture(input,cancelled);val info=sourceSnapshot.info;require(info.encoding==3 && info.bits==32 && info.channels==1 && info.sampleRate in listOf(8000,16000) && info.dataSize>0) {"The Silero speech gate needs a mono float WAV at 8 kilohertz or 16 kilohertz. Nothing is resampled for you."}
  val identity=sourceSnapshot.identity;val chunk=if(info.sampleRate==16000)512 else 256;val frames=info.dataSize/4;val windows=(frames+chunk-1)/chunk
  val temporary=File.createTempFile(".vad_render_", ".wav.part",output.absoluteFile.parentFile)
  var decisions:File?=null;var expanded:File?=null
  try {
   decisions=File.createTempFile("vad_decisions_",".bin",output.absoluteFile.parentFile);expanded=File.createTempFile("vad_padded_",".bin",output.absoluteFile.parentFile)
   RandomAccessFile(decisions,"rw").use {mask ->RandomAccessFile(expanded,"rw").use {pad ->
    pad.setLength(windows)
    RandomAccessFile(input,"r").use {source ->source.seek(info.dataOffset);val bytes=ByteArray(chunk*4);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var left=frames;var active=false;var quiet=0;val silenceChunks=ceil(p.minimumSilenceMs/32.0).toInt()
     repeatLong(windows) {
      if(cancelled())throw CancellationException("Silero analysis cancelled")
      val n=minOf(chunk.toLong(),left).toInt();source.readFully(bytes,0,n*4)
      val samples=FloatArray(chunk) {if(it<n)buffer.getFloat(it*4).also {x ->require(x.isFinite())} else 0f}
      val probability=detector.probability(samples);require(probability.isFinite() && probability in 0f..1f)
      if(!active && probability>=p.threshold) {active=true;quiet=0}
      else if(active) {if(probability<p.releaseThreshold)quiet++ else quiet=0;if(quiet>silenceChunks)active=false}
      mask.write(if(active)1 else 0);left-=n
     }
    }
    // Keep qualifying contiguous speech runs, padded on both sides. Byte-per-window on disk.
    mask.seek(0);var start=-1L;val minimum=ceil(p.minimumSpeechMs/32.0).toLong();val padding=ceil(p.paddingMs/32.0).toLong()
    fun keep(end: Long) {
     if(start>=0 && end-start>=minimum) {
      val from=max(0,start-padding);val to=min(windows,end+padding);pad.seek(from)
      val ones=ByteArray(4096) {1};var left=to-from
      while(left>0) {if(cancelled())throw CancellationException("VAD padding cancelled");val n=minOf(4096L,left).toInt();pad.write(ones,0,n);left-=n}
     };start=-1
    }
    repeatLong(windows) {i ->if(mask.readUnsignedByte()!=0) {if(start<0)start=i} else keep(i)};keep(windows)
    var speech=0L;val floor=10.0.pow(p.attenuationDb/20);val ratio=p.mix/100.0;var envelope=1.0
    val attack=if(p.attackMs==0)0.0 else exp(-1.0/(p.attackMs*info.sampleRate/1000.0));val release=if(p.releaseMs==0)0.0 else exp(-1.0/(p.releaseMs*info.sampleRate/1000.0))
    RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {target ->
     source.seek(info.dataOffset);target.write(ByteArray(44));pad.seek(0);val bytes=ByteArray(chunk*4);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var left=frames
     repeatLong(windows) {
      if(cancelled())throw CancellationException("VAD gate render cancelled")
      val keep=pad.readUnsignedByte()!=0;if(keep)speech++
      val targetGain=if(keep)1.0 else floor
      val n=minOf(chunk.toLong(),left).toInt();source.readFully(bytes,0,n*4)
      for(i in 0 until n) {val coefficient=if(targetGain>envelope)attack else release;envelope=coefficient*envelope+(1-coefficient)*targetGain;val gain=1-ratio+envelope*ratio;val x=buffer.getFloat(i*4);require(x.isFinite());if(gain!=1.0)buffer.putFloat(i*4,(x*gain).toFloat())}
      target.write(bytes,0,n*4);left-=n
     }
     WavIO.header(target,info.dataSize,info.sampleRate,1,32);target.fd.sync()
    }}
    check(DraftJournal.identity(input,cancelled)==identity) {"VAD source changed"};if(cancelled())throw CancellationException("VAD gate cancelled")
    Files.move(temporary.toPath(),output.toPath());return Report(windows,speech)
   }}
  } finally {decisions?.delete();expanded?.delete();temporary.delete()}
 }
 private inline fun repeatLong(count: Long,block: (Long)->Unit) {var i=0L;while(i<count) {block(i);i++}}
}
