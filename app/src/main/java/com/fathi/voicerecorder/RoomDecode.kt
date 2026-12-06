package com.fathi.voicerecorder

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.AudioFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Local platform decoding only. No claim every extension/codec is installed on every device. */
internal object RoomDecode {
 fun render(input: File,output: File,cancelled: ()->Boolean={false}) {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val identity=DraftJournal.identity(input,cancelled);val extractor=MediaExtractor();var codec: MediaCodec?=null;var temporary:File?=null
  try {
   temporary=File.createTempFile(".decode_render_", ".wav.part",output.absoluteFile.parentFile)
   extractor.setDataSource(input.absolutePath)
   val track=(0 until extractor.trackCount).firstOrNull {extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true} ?: error("No audio track found")
   extractor.selectTrack(track);val format=extractor.getTrackFormat(track);val mime=format.getString(MediaFormat.KEY_MIME) ?: error("Missing codec")
   var rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE);var channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);require(channels in 1..2) {"Audio preparation supports mono/stereo only; no hidden downmix"}
   val durationUs=if(format.containsKey(MediaFormat.KEY_DURATION))format.getLong(MediaFormat.KEY_DURATION) else 0L
   if(durationUs>0)AudioStorageBudget.requireFree(output.absoluteFile.parentFile!!.usableSpace,AudioStorageBudget.floatWaveBytes(durationUs,rate,channels))
   format.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_FLOAT)
   val decoder=MediaCodec.createDecoderByType(mime);codec=decoder;decoder.configure(format,null,null,0);decoder.start()
   var encoding=AudioFormat.ENCODING_PCM_16BIT;var formatKnown=false;var inputEnded=false;var ended=false;var bytes=0L;var nextStorageCheck=0L;var idle=0;val info=MediaCodec.BufferInfo()
   RandomAccessFile(temporary,"rw").use {out ->out.write(ByteArray(44))
    while(!ended) {
     if(cancelled())throw CancellationException("Audio decoding cancelled")
     var progress=false
     if(!inputEnded) {val index=decoder.dequeueInputBuffer(10000);if(index>=0) {val buffer=decoder.getInputBuffer(index) ?: error("Decoder input unavailable");val n=extractor.readSampleData(buffer,0);if(n<0){decoder.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnded=true}else {decoder.queueInputBuffer(index,0,n,extractor.sampleTime,0);extractor.advance()};progress=true}}
     val index=decoder.dequeueOutputBuffer(info,10000)
     if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
      val actual=decoder.outputFormat;val nextRate=actual.getInteger(MediaFormat.KEY_SAMPLE_RATE);val nextChannels=actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      check(bytes==0L || (rate==nextRate && channels==nextChannels)) {"Mid-file format change unsupported"}
      rate=nextRate;channels=nextChannels;require(rate in 8000..192000 && channels in 1..2)
      val nextEncoding=if(actual.containsKey(MediaFormat.KEY_PCM_ENCODING))actual.getInteger(MediaFormat.KEY_PCM_ENCODING)else AudioFormat.ENCODING_PCM_16BIT
      check(bytes==0L || encoding==nextEncoding) {"Mid-file PCM encoding change unsupported"};encoding=nextEncoding;formatKnown=true
      require(encoding==AudioFormat.ENCODING_PCM_FLOAT || encoding==AudioFormat.ENCODING_PCM_16BIT) {"Decoder PCM depth unsupported, no silent reinterpretation"};progress=true
     } else if(index>=0) {
      try {
       require(info.size>=0 && info.offset>=0) {"Invalid decoder output bounds"}
       if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
       check(formatKnown) {"Decoder supplied audio before declaring its PCM format"}
       val buffer=decoder.getOutputBuffer(index) ?: error("Decoder output unavailable");require(info.offset.toLong()+info.size<=buffer.capacity().toLong()) {"Invalid decoder output bounds"};buffer.clear();buffer.limit(info.offset+info.size);buffer.position(info.offset);buffer.order(ByteOrder.LITTLE_ENDIAN)
       val size=if(encoding==AudioFormat.ENCODING_PCM_FLOAT)4 else 2;require(info.size%(size*channels)==0)
       val converted=ByteBuffer.allocate(info.size/size*4).order(ByteOrder.LITTLE_ENDIAN)
       while(buffer.remaining()>=size) {val value=if(size==4)buffer.float else buffer.short/32768f;require(value.isFinite());converted.putFloat(value)}
       if(bytes>=nextStorageCheck){AudioStorageBudget.requireFree(output.absoluteFile.parentFile!!.usableSpace,converted.position().toLong());nextStorageCheck=bytes+AudioStorageBudget.CHECK_INTERVAL}
       require(bytes+converted.position()<=0xffffffffL-36) {"Decoded WAV reached RIFF limit"};out.write(converted.array(),0,converted.position());bytes+=converted.position()
       }
       ended=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;progress=true
      } finally {decoder.releaseOutputBuffer(index,false)}
     }
     idle=if(progress)0 else idle+1;check(idle<3000) {"Decoder made no progress"}
    }
    require(bytes>0) {"Decoder returned no audio"};WavIO.header(out,bytes,rate,channels,32);out.fd.sync()
   }
   check(DraftJournal.identity(input,cancelled)==identity) {"Source changed while decoding"};if(cancelled())throw CancellationException("Audio decoding cancelled");Files.move(temporary.toPath(),output.toPath())
  } finally {runCatching {codec?.stop()};runCatching {codec?.release()};runCatching {extractor.release()};temporary?.delete()}
 }
}
