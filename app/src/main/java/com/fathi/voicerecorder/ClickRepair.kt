package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** Conservative isolated-impulse repair. Not a general mouth-click recognizer. */
internal object ClickRepair {
 data class Parameters(val thresholdDb: Double=-24.0,val contrast: Double=6.0,val radius: Int=4,val amount: Int=100) {
  fun validate() {
   require(thresholdDb in -80.0..0.0) { SettingsRefusal.say("click repair threshold", "from minus 80 to 0 decibels") }
   require(contrast in 1.0..30.0) { SettingsRefusal.say("contrast", "from 1 to 30") }
   require(radius in 2..32) { SettingsRefusal.say("radius", "from 2 to 32 samples") }
   require(amount in 0..100) { SettingsRefusal.say("amount", "from 0 to 100 percent") }
  }
 }
 data class Report(val repairedSamples: Long,val samplePeak: Double)
 fun render(input: File,output: File,p: Parameters,cancelled: ()->Boolean={false}): Report {
  p.validate();require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.encoding==3 && info.bits==32 && info.dataSize>0) {"Click repair working input must be float WAV"}
  val identity=snapshot.identity;val total=info.dataSize/info.frameSize
  val width=p.radius*2+1;val ring=Array(info.channels) {FloatArray(width)};var loaded=0L;var repaired=0L;var peak=0.0
  val threshold=10.0.pow(p.thresholdDb/20);val mix=p.amount/100.0
  val neighbors=FloatArray(width-1)
  val temporary=File.createTempFile(".click_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {target ->
    source.seek(info.dataOffset);target.write(ByteArray(44));val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var used=0;var available=0;var left=info.dataSize
    val outBytes=ByteArray(4096*info.frameSize);val outBuffer=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN);var outUsed=0
    fun load() {
     if(used==available) {available=minOf(left,bytes.size.toLong()).toInt();source.readFully(bytes,0,available);left-=available;used=0}
     for(c in 0 until info.channels) {val x=buffer.getFloat(used+c*4);require(x.isFinite());ring[c][(loaded%width).toInt()]=x}
     loaded++;used+=info.frameSize
    }
    for(frame in 0 until total) {
     if(frame%512L==0L && cancelled())throw CancellationException("Click repair cancelled")
     while(loaded<total && loaded<=frame+p.radius)load()
     for(c in 0 until info.channels) {
      val dry=ring[c][(frame%width).toInt()];var wet=dry
      if(p.amount>0 && frame>=p.radius && frame+p.radius<total) {
       var index=0
       for(offset in -p.radius..p.radius)if(offset!=0)neighbors[index++]=ring[c][((frame+offset)%width).toInt()]
       neighbors.sort();val median=(neighbors[neighbors.size/2-1].toDouble()+neighbors[neighbors.size/2].toDouble())/2.0
       var noise=0.0;for(v in neighbors)noise+=(v-median)*(v-median);noise=sqrt(noise/neighbors.size)
       val difference=abs(dry-median)
       if(difference>=threshold && difference>p.contrast*max(noise,1e-9)) {
        // Replace only an isolated center sample. Never extend a guessed click into a speech interval.
        wet=median.toFloat();repaired++
       }
      }
      val value=if(p.amount==0)dry else (dry*(1-mix)+wet*mix).toFloat();require(value.isFinite());peak=max(peak,abs(value.toDouble()));outBuffer.putFloat(outUsed+c*4,value)
     }
     outUsed+=info.frameSize;if(outUsed==outBytes.size) {target.write(outBytes,0,outUsed);outUsed=0}
    }
    if(outUsed>0)target.write(outBytes,0,outUsed)
    WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity) {"Click source changed"};if(cancelled())throw CancellationException("Click repair cancelled")
   Files.move(temporary.toPath(),output.toPath());return Report(repaired,peak)
  } finally {temporary.delete()}
 }
}
