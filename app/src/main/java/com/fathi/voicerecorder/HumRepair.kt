package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** Dedicated mains-hum harmonic bank. Not a noise-profile or voice/breath classifier. */
internal object HumRepair {
 data class Parameters(val fundamentalHz: Double=50.0,val harmonics: Int=6,val q: Double=30.0,val amount: Int=100) {
  fun validate() {
   require(fundamentalHz in 20.0..200.0) { SettingsRefusal.say("hum fundamental", "from 20 to 200 hertz") }
   require(harmonics in 1..20) { SettingsRefusal.say("harmonics", "from 1 to 20") }
   require(q in 1.0..100.0) { SettingsRefusal.say("Q", "from 1 to 100") }
   require(amount in 0..100) { SettingsRefusal.say("amount", "from 0 to 100 percent") }
  }
 }
 data class Report(val appliedHarmonics: Int,val samplePeak: Double)
 fun render(input: File,output: File,p: Parameters,cancelled: ()->Boolean={false}): Report {
  p.validate();require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val sourceSnapshot=VerifiedWavSource.capture(input,cancelled);val info=sourceSnapshot.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0) {"Hum working input must be float WAV"}
  val identity=sourceSnapshot.identity
  val frequencies=(1..p.harmonics).map {it*p.fundamentalHz}.filter {it<info.sampleRate*.45}
  val filters=Array(info.channels) {frequencies.mapIndexed {index,f ->BiquadFilter().also {it.configure(EqBand(index+1,freqHz=f.toFloat(),q=p.q.toFloat(),type=FilterType.NOTCH),info.sampleRate)}}}
  var peak=0.0;val mix=p.amount/100.0
  val temporary=File.createTempFile(".hum_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {target ->
    source.seek(info.dataOffset);target.write(ByteArray(44));val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var left=info.dataSize
    while(left>0) {
     if(cancelled())throw CancellationException("Hum repair cancelled")
     val n=minOf(left,bytes.size.toLong()).toInt();source.readFully(bytes,0,n)
     for(i in 0 until n/4) {
      val dry=buffer.getFloat(i*4);require(dry.isFinite()) {"Non-finite hum input"};var wet=dry
      if(p.amount>0)for(filter in filters[i%info.channels])wet=filter.process(wet)
      val value=if(p.amount==0)dry else (dry*(1-mix)+wet*mix).toFloat();require(value.isFinite());buffer.putFloat(i*4,value);peak=max(peak,abs(value.toDouble()))
     }
     target.write(bytes,0,n);left-=n
    }
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity) {"Hum source changed"};if(cancelled())throw CancellationException("Hum repair cancelled")
   Files.move(temporary.toPath(),output.toPath());return Report(frequencies.size,peak)
  } finally {temporary.delete()}
 }
}
