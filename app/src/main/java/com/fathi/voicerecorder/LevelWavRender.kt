package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.pow

/** Constant linked-channel gain only, no limiter, LUFS or true-peak calculation. */
internal object LevelWavRender {
 fun factor(db: Double): Double {
  require(db.isFinite()) { "Enter a finite gain in decibels" }
  val factor=10.0.pow(db/20)
  require(factor.isFinite() && factor>0 && factor.toFloat().isFinite() && factor.toFloat()>0) { "Gain cannot be represented safely" }
  return factor
 }
 fun matchFactor(originalPeak: Double,currentPeak: Double): Double {
  require(originalPeak.isFinite() && currentPeak.isFinite() && originalPeak>=0 && currentPeak>=0)
  require(currentPeak>0 || originalPeak==0.0) { "Cannot match a silent result to a non-silent original" }
  return if(currentPeak==0.0) 1.0 else originalPeak/currentPeak
 }
 fun render(input: File,output: File,factor: Double,cancelled: ()->Boolean={false}) {
  require(factor.isFinite() && factor>=0)
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0) { "Level working input must be float WAV" }
  val identity=snapshot.identity
  val temporary=File.createTempFile(".level_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use { source ->RandomAccessFile(temporary,"rw").use { target ->
    source.seek(info.dataOffset);target.write(ByteArray(44));val bytes=ByteArray(64*1024);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var remaining=info.dataSize
    while(remaining>0) {
     if(cancelled()) throw CancellationException("Level render cancelled")
     val n=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,n)
     for(i in 0 until n step 4) { val x=buffer.getFloat(i);val result=x.toDouble()*factor;require(x.isFinite() && result.isFinite() && result.toFloat().isFinite()) { "Level produced non-finite samples; lower gain" };buffer.putFloat(i,result.toFloat()) }
     target.write(bytes,0,n);remaining-=n
    }
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   } }
   check(DraftJournal.identity(input,cancelled)==identity) { "Level input changed" }
   if(cancelled()) throw CancellationException("Level render cancelled")
   Files.move(temporary.toPath(),output.toPath())
  } finally { temporary.delete() }
 }
}
