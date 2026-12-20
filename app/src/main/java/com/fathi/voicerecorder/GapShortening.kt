package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Streaming two-reader gap editing, bounded memory, no speech detection claim. */
internal object GapShortening {
 data class Parameters(val thresholdDb: Double=-60.0,val minimumMs: Int=800,val retainedMs: Int=300,val amount: Int=100,val fadeMs: Int=10) {
  fun validate() {
   require(thresholdDb in -100.0..0.0) { SettingsRefusal.say("gap threshold", "from minus 100 to 0 decibels") }
   require(minimumMs in 20..60000) { SettingsRefusal.say("shortest gap", "from 20 milliseconds to 1 minute") }
   require(retainedMs in 0..60000) { SettingsRefusal.say("retained length", "from 0 to 1 minute") }
   require(amount in 0..100) { SettingsRefusal.say("amount", "from 0 to 100 percent") }
   require(fadeMs in 0..1000) { SettingsRefusal.say("fade", "from 0 to 1 second") }
   require(retainedMs<=minimumMs) { SettingsRefusal.say("retained length", "no longer than the shortest gap") }
  }
  companion object {
   /** The threshold this tool shipped with. It removes room tone as well, so it stays as the named stronger option, not the default. */
   val GENTLE=Parameters(thresholdDb=-40.0)
  }
 }
 private fun seconds(ms: Int)=SpokenTime.length(ms.toLong())
 /** Plain words for what these settings will do to the file, for the screen and for reading aloud. */
 fun describe(p: Parameters):String {
  val keep=if(p.retainedMs==0)"remove all of it" else "keep "+seconds(p.retainedMs)+" of each"
  val share=if(p.amount>=100)"" else " and remove only "+p.amount+" percent of that cut from each gap"
  return "I will treat sound below minus "+(-p.thresholdDb).toInt()+" decibels as silence, then remove gaps longer than "+seconds(p.minimumMs)+", "+keep+share
 }
 data class Report(val inputFrames: Long,val outputFrames: Long,val shortenedGaps: Long) {
  val removedFrames: Long get()=inputFrames-outputFrames
 }
 fun render(input: File,output: File,p: Parameters,cancelled: ()->Boolean={false}): Report {
  p.validate();require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0) {"Gap working input must be nonempty float WAV"}
  val identity=snapshot.identity
  val total=info.dataSize/info.frameSize;val block=(info.sampleRate/100).coerceAtLeast(1)
  val minimum=ceil(p.minimumMs.toLong()*info.sampleRate/1000.0).toLong();val retain=ceil(p.retainedMs.toLong()*info.sampleRate/1000.0).toLong();val fade=p.fadeMs*info.sampleRate/1000L
  val threshold=10.0.pow(p.thresholdDb/20);var written=0L;var cuts=0L
  val temporary=File.createTempFile(".gap_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {scan ->RandomAccessFile(input,"r").use {audio ->RandomAccessFile(temporary,"rw").use {out ->
    out.write(ByteArray(44));scan.seek(info.dataOffset)
    val bytes=ByteArray(block*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val copyBytes=ByteArray(4096*info.frameSize);val copyBuffer=ByteBuffer.wrap(copyBytes).order(ByteOrder.LITTLE_ENDIAN)
    var copiedTo=0L;var quietStart=-1L;var cursor=0L;var pendingFadeIn=false
    fun copy(start: Long,end: Long,fadeIn: Boolean=false,fadeOut: Boolean=false) {
     audio.seek(info.dataOffset+start*info.frameSize);var frame=start
     val edge=minOf(fade,(end-start)/2)
     while(frame<end) {
      if(cancelled())throw CancellationException("Gap render cancelled")
      val frames=minOf(4096L,end-frame).toInt();val n=frames*info.frameSize;audio.readFully(copyBytes,0,n)
      for(i in 0 until frames) {
       val position=frame+i
       var gain=1.0
       if(edge>0 && fadeIn && position-start<edge)gain=minOf(gain,(position-start).toDouble()/edge)
       if(edge>0 && fadeOut && end-1-position<edge)gain=minOf(gain,(end-1-position).toDouble()/edge)
       for(c in 0 until info.channels) {val offset=i*info.frameSize+c*4;val x=copyBuffer.getFloat(offset);require(x.isFinite());if(gain!=1.0)copyBuffer.putFloat(offset,(x*gain).toFloat())}
      }
      out.write(copyBytes,0,n);frame+=frames;written+=frames
     }
    }
    fun finishQuiet(end: Long) {
     if(quietStart>=0 && end-quietStart>=minimum && end-quietStart>retain && p.amount>0) {
      val remove=((end-quietStart-retain)*p.amount/100).coerceAtMost(end-quietStart)
      if(remove>0) {
       val left=quietStart+(end-quietStart-remove)/2;val right=left+remove
       copy(copiedTo,left,pendingFadeIn,true);copiedTo=right;pendingFadeIn=true;cuts++
      }
     }
     quietStart=-1
    }
    while(cursor<total) {
     if(cancelled())throw CancellationException("Gap analysis cancelled")
     val frames=minOf(block.toLong(),total-cursor).toInt();val n=frames*info.frameSize;scan.readFully(bytes,0,n);var peak=0.0
     for(i in 0 until n step 4) {val x=buffer.getFloat(i);require(x.isFinite()) {"Non-finite gap input"};peak=max(peak,abs(x.toDouble()))}
     // Linked-channel peak gate: any channel above threshold protects the entire block.
     if(peak<=threshold) {if(quietStart<0)quietStart=cursor} else finishQuiet(cursor)
     cursor+=frames
    }
    finishQuiet(total);copy(copiedTo,total,pendingFadeIn,false)
    require(written>0) {"Settings would remove all audio. Increase retained duration or reduce amount."}
    WavIO.header(out,written*info.frameSize,info.sampleRate,info.channels,32);out.fd.sync()
   }}}
   check(DraftJournal.identity(input,cancelled)==identity) {"Gap source changed"}
   if(cancelled())throw CancellationException("Gap render cancelled")
   Files.move(temporary.toPath(),output.toPath());return Report(total,written,cuts)
  } finally {temporary.delete()}
 }
}
