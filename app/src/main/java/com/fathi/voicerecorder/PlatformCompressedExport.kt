package com.fathi.voicerecorder

import android.media.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Device codec to proper M4A/Ogg container, explicit PCM16 input. No raw byte relabelling. */
internal object PlatformCompressedExport {
 private fun format(kind:PlatformExportContract.Codec,rate:Int,channels:Int,kbps:Int)=MediaFormat.createAudioFormat(kind.mime,rate,channels).apply{
  setInteger(MediaFormat.KEY_BIT_RATE,kbps*1000);setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT)
  if(kind==PlatformExportContract.Codec.AAC)setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
 }
 fun available(kind:PlatformExportContract.Codec,rate:Int,channels:Int,kbps:Int):Boolean=try{
  PlatformExportContract.validate(kind,rate,channels,kbps)
  MediaCodecList(MediaCodecList.ALL_CODECS).findEncoderForFormat(format(kind,rate,channels,kbps))!=null
 }catch(_:Exception){false}
 fun render(source:File,output:File,kind:PlatformExportContract.Codec,kbps:Int,cancelled:()->Boolean={false}){
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile!=source.canonicalFile)
  val captured=VerifiedWavSource.capture(source,cancelled);val info=captured.info
  require(info.bits==16 && info.encoding==1 && info.dataSize>0){"Platform export requires explicit PCM16 preparation"}
  PlatformExportContract.validate(kind,info.sampleRate,info.channels,kbps)
  val request=format(kind,info.sampleRate,info.channels,kbps)
  val name=MediaCodecList(MediaCodecList.ALL_CODECS).findEncoderForFormat(request) ?: error("No device encoder accepts this codec/rate/bitrate/channels")
  val temp=File.createTempFile(".platform_encode_","."+kind.extension,output.absoluteFile.parentFile)
  var encoder:MediaCodec?=null;var muxer:MediaMuxer?=null;var started=false;var muxStarted=false
  try{
   val codec=MediaCodec.createByCodecName(name);encoder=codec;codec.configure(request,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();started=true
   val writer=MediaMuxer(temp.absolutePath,if(kind==PlatformExportContract.Codec.AAC)MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 else MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);muxer=writer
   RandomAccessFile(source,"r").use{input->
    input.seek(info.dataOffset);var sent=0L;var inputEnd=false;var ended=false;var track=-1;var lastProgress=System.nanoTime();var packets=0L;var lastPts=Long.MIN_VALUE
    val meta=MediaCodec.BufferInfo()
    while(!ended){
     if(cancelled())throw CancellationException("Compressed export cancelled")
     if(!inputEnd){val index=codec.dequeueInputBuffer(10000);if(index>=0){
      val buffer=codec.getInputBuffer(index) ?: error("Encoder input unavailable");buffer.clear()
      val count=minOf(info.dataSize-sent,(buffer.remaining()/info.frameSize*info.frameSize).toLong()).toInt()
      require(count>0 || sent==info.dataSize){"Encoder input buffer too small"}
      val bytes=ByteArray(count);input.readFully(bytes);buffer.put(bytes)
      codec.queueInputBuffer(index,0,count,PlatformExportContract.timestampUs(sent/info.frameSize,info.sampleRate),if(count==0)MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
      sent+=count;inputEnd=count==0;lastProgress=System.nanoTime()
     }}
     val index=codec.dequeueOutputBuffer(meta,10000)
     if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
      check(!muxStarted){"Encoder changed output format twice"}
      val actual=codec.outputFormat
      check(actual.getString(MediaFormat.KEY_MIME)==kind.mime && actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)==info.sampleRate && actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==info.channels){"Encoder changed audio format"}
      track=writer.addTrack(actual);writer.start();muxStarted=true;lastProgress=System.nanoTime()
     }else if(index>=0){try{
      require(meta.offset>=0 && meta.size>=0)
      if(meta.size>0 && meta.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
       check(muxStarted){"Encoded audio before container format"}
       val buffer=codec.getOutputBuffer(index) ?: error("Encoder output unavailable")
       require(meta.offset.toLong()+meta.size<=buffer.capacity())
       check(meta.presentationTimeUs>=lastPts){"Nonmonotonic encoded timestamps"};lastPts=meta.presentationTimeUs
       buffer.position(meta.offset);buffer.limit(meta.offset+meta.size);writer.writeSampleData(track,buffer,meta);packets++
      }
      ended=meta.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;lastProgress=System.nanoTime()
     }finally{codec.releaseOutputBuffer(index,false)}}
     check(System.nanoTime()-lastProgress<30000000000L){"Encoder made no progress"}
    }
    check(muxStarted && packets>0 && sent==info.dataSize){"No complete encoded audio"}
   }
   writer.stop();muxStarted=false;writer.release();muxer=null
   codec.stop();started=false;codec.release();encoder=null
   RandomAccessFile(temp,"rw").use{it.fd.sync()}
   verify(temp,kind,info.sampleRate,info.channels,cancelled)
   check(DraftJournal.identity(source,cancelled)==captured.identity){"Source changed during encoding"}
   if(cancelled())throw CancellationException("Compressed export cancelled")
   Files.move(temp.toPath(),output.toPath())
  }finally{runCatching{if(muxStarted)muxer?.stop()};runCatching{muxer?.release()};runCatching{if(started)encoder?.stop()};runCatching{encoder?.release()};temp.delete()}
 }
 private fun verify(file:File,kind:PlatformExportContract.Codec,rate:Int,channels:Int,cancelled:()->Boolean){
  val extractor=MediaExtractor()
  try{extractor.setDataSource(file.absolutePath);check(extractor.trackCount==1){"Unexpected exported tracks"};val format=extractor.getTrackFormat(0)
   check(format.getString(MediaFormat.KEY_MIME)==kind.mime && format.getInteger(MediaFormat.KEY_SAMPLE_RATE)==rate && format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==channels){"Exported track format mismatch"}
   extractor.selectTrack(0);var packets=0L;while(extractor.sampleTime>=0){if(cancelled())throw CancellationException("Export validation cancelled");packets++;if(!extractor.advance())break};check(packets>0){"Export has no readable packets"}
  }finally{extractor.release()}
 }
}
