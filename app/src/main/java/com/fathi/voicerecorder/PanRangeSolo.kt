package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.min

/** Solo preview of the part a pan range mute takes away, over the whole file.
 * It runs the same pan filter on the same audio and subtracts the result from the input in one streaming pass,
 * so what is heard is the signal the filter actually removes, not a separate guess.
 * One output file, no other temporary files, same length as the input. */
internal object PanRangeSolo {
 /** Progress is reported once per this many seconds of audio. */
 const val BLOCK_SECONDS=15

 /** Identity of a prepared preview: the source file and every pan setting that can change what it sounds like. */
 fun fingerprint(input:File,p:PanRangeMute.Parameters):String=buildString{
  append(input.absolutePath).append('|').append(input.length()).append('|').append(input.lastModified()).append('|')
  append(p.attackMs).append(',').append(p.releaseMs).append(',').append(p.edgePct)
  p.ranges.forEach{r->append(';').append(r.side.name).append(':').append(r.startPct).append('-').append(r.endPct).append('@').append(r.depthDb).append(if(r.enabled)"+" else "-")}
 }

 /** Spoken name of one solo choice. */
 fun describe(label:String):String="What "+label+" removes, the whole file"

 fun render(input:File,output:File,p:PanRangeMute.Parameters,progress:(Int)->Unit={},cancelled:()->Boolean={false}) {
  p.validate()
  require(p.ranges.any{it.enabled && it.depthDb>0}){"Turn on at least one pan range with a depth above zero"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile){"Choose a new solo preview filename"}
  val original=WavIO.read(input)
  require(original.channels==2){"Pan range mute needs a stereo file. This one has "+original.channels+" channel."}
  require(original.dataSize>0){"Solo preview source is empty"}
  val identity=DraftJournal.identity(input,cancelled)
  val temporary=File.createTempFile(".panrange_solo_",".wav.part",output.absoluteFile.parentFile)
  // The filter engine works on float audio. Any other source, such as a 16-bit recording, is converted once first,
  // exactly as the app's own render pipeline does before it applies filters.
  var converted:File?=null
  try {
   val floatSource=if(original.bits==32 && original.encoding==3) input
    else File.createTempFile(".panrange_float_",".wav",output.absoluteFile.parentFile).also{it.delete();converted=it;EqWavRender.render(input,it,EqSnapshot.capture(EqEngine()),cancelled)}
   val info=if(floatSource===input) original else WavIO.read(floatSource)
   require(info.bits==32 && info.encoding==3){"Solo preview needs float audio"}
   require(info.channels==2){"Pan range mute needs a stereo file. This one has "+info.channels+" channel."}
   val frames=info.dataSize/info.frameSize
   val blockFrames=BLOCK_SECONDS.toLong()*info.sampleRate
   RandomAccessFile(floatSource,"r").use{source->RandomAccessFile(temporary,"rw").use{target->
    source.seek(info.dataOffset);target.write(ByteArray(44))
    val engine=PanRangeMute.Engine(info.sampleRate,p)
    // Ring of input samples waiting for the engine's matching output frame. Separate write and read pointers.
    val ring=FloatArray(16384);var writeAt=0;var readAt=0;var ringCount=0
    val bytes=ByteArray(64*1024)
    val inputBuffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val outBytes=ByteArray(128*1024+8*PanRangeMute.FRAME);val outBuffer=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
    val sink=PanRangeMute.Sink{left,right->
     check(ringCount>=2){"Solo preview alignment lost"}
     val inLeft=ring[readAt];val inRight=ring[readAt+1]
     readAt=(readAt+2)%ring.size;ringCount-=2
     if(outBuffer.position()+8>outBuffer.capacity()){target.write(outBytes,0,outBuffer.position());outBuffer.clear()}
     outBuffer.putFloat(inLeft-left);outBuffer.putFloat(inRight-right)
    }
    var done=0L;var nextReport=0L
    var remaining=info.dataSize
    while(remaining>0){
     if(cancelled())throw CancellationException("Solo preview cancelled")
     val count=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,count)
     for(i in 0 until count step 8){
      val left=inputBuffer.getFloat(i);val right=inputBuffer.getFloat(i+4)
      require(left.isFinite() && right.isFinite()){"Solo preview input has non-finite samples"}
      check(ringCount+2<ring.size){"Solo preview buffer overflow"}
      ring[writeAt]=left;ring[writeAt+1]=right;writeAt=(writeAt+2)%ring.size;ringCount+=2
      engine.push(left,right,sink);done++
     }
     remaining-=count
     if(done>=nextReport){progress((done*100/frames).toInt().coerceIn(0,100));nextReport+=blockFrames}
    }
    engine.finish(sink)
    target.write(outBytes,0,outBuffer.position())
    WavIO.header(target,info.dataSize,info.sampleRate,2,32);target.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==identity){"Solo preview source changed"}
   if(cancelled())throw CancellationException("Solo preview cancelled")
   progress(100)
   Files.move(temporary.toPath(),output.toPath())
  } finally { temporary.delete();converted?.delete() }
 }
}
