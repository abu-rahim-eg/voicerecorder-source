package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** User-selected breath attenuation or plosive high-pass. No automatic event recognition. */
internal object IntervalRepair {
 enum class Mode { BREATH, PLOSIVE }
 data class Parameters(val startMs:Long=0,val endMs:Long=500,val mode:Mode=Mode.BREATH,val reductionDb:Int=-12,val cutoffHz:Int=120,val fadeMs:Int=10,val amount:Int=100)
 fun render(input:File,output:File,p:Parameters,cancelled:()->Boolean={false}) {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.bits==32 && info.encoding==3)
  val total=info.dataSize/info.frameSize
  val fileMs=total*1000/info.sampleRate
  require(p.startMs>=0 && p.endMs>p.startMs && p.endMs<=fileMs) {"Repair interval must be inside the file: start 0 or more, end after the start, and no later than "+fileMs+" milliseconds"}
  require(p.reductionDb in -120..0 && p.cutoffHz in 20..1000 && p.cutoffHz<info.sampleRate/2 && p.fadeMs in 0..1000 && p.amount in 0..100) {"Breath or plosive settings outside their range: reduction minus 120 to 0 decibels, cutoff 20 hertz to 1 kilohertz and below half this file's rate, fade 0 to 1000 milliseconds, amount 0 to 100 percent"}
  val start=p.startMs*info.sampleRate/1000;val end=p.endMs*info.sampleRate/1000;val fade=minOf(p.fadeMs*info.sampleRate/1000L,(end-start)/2)
  val filters=Array(info.channels) {BiquadFilter().also {it.configure(EqBand(1,freqHz=p.cutoffHz.toFloat(),q=.7071f,type=FilterType.HIGH_PASS),info.sampleRate)}}
  val gain=10.0.pow(p.reductionDb/20.0);val identity=snapshot.identity
  val temporary=File.createTempFile(".interval_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {out ->
    source.seek(info.dataOffset);out.write(ByteArray(44));val bytes=ByteArray(2048*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var cursor=0L
    while(cursor<total) {
     if(cancelled())throw CancellationException("Interval repair cancelled")
     val count=minOf(2048L,total-cursor).toInt();source.readFully(bytes,0,count*info.frameSize)
     for(i in 0 until count) {
      val frame=cursor+i;var mix=if(frame in start until end)p.amount/100.0 else 0.0
      if(fade>0)mix*=minOf(1.0,(frame-start).toDouble()/fade,(end-1-frame).toDouble()/fade).coerceAtLeast(0.0)
      for(c in 0 until info.channels) {
       val offset=i*info.frameSize+c*4;val x=buffer.getFloat(offset);require(x.isFinite())
       // Keep high-pass state warm across the file, but change samples only inside selection.
       val wet=if(p.mode==Mode.PLOSIVE)filters[c].process(x).toDouble() else x*gain
       if(mix>0) {
        val result=(x*(1-mix)+wet*mix).toFloat()
        require(wet.isFinite() && result.isFinite()) { "Interval repair produced non-finite audio; reduce input gain" }
        buffer.putFloat(offset,result)
       }
      }
     }
     out.write(bytes,0,count*info.frameSize);cursor+=count
    }
    WavIO.header(out,info.dataSize,info.sampleRate,info.channels,32);out.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity);if(cancelled())throw CancellationException("Interval repair cancelled");Files.move(temporary.toPath(),output.toPath())
  } finally {temporary.delete()}
 }
}
