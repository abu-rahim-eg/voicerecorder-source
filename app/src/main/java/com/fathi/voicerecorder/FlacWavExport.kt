package com.fathi.voicerecorder

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Android encoder plus independent decode-to-original byte verification before publication. */
internal object FlacWavExport {
    private const val WAIT=10000L
    fun render(source: File,output: File,level: Int,cancelled: () -> Boolean={false}) {
        require(level in 0..8 && !output.exists() && output.canonicalFile!=source.canonicalFile) { "Invalid FLAC level or output destination" }
        val snapshot=VerifiedWavSource.capture(source,cancelled);val info=snapshot.info;require(info.encoding==1 && info.bits==16 && info.dataSize>0) { "FLAC currently requires 16-bit PCM WAV. No silent conversion." }
        val original=snapshot.identity
        val format=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC,info.sampleRate,info.channels).apply {
            setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL,level)
        }
        val name=MediaCodecList(MediaCodecList.ALL_CODECS).findEncoderForFormat(format) ?: error("No FLAC encoder accepts this format")
        TemporaryAudioFile.withFile(".flac_export_",".tmp",output.absoluteFile.parentFile) { temporary ->
        val codec=MediaCodec.createByCodecName(name);var started=false;var released=false;var primary:Throwable?=null;var stage="encoder configuration"
        try {
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();started=true
            stage="encoding PCM"
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(temporary,"rw").use { out ->
                input.seek(info.dataOffset);var sent=0L;var inputEnd=false;var outputEnd=false;var header: ByteArray?=null;var lastProgress=System.nanoTime()
                fun writeHeader(buffer: ByteBuffer) {
                    val bytes=ByteArray(buffer.remaining());buffer.get(bytes);FlacHeader.validate(bytes,info.sampleRate,info.channels,16)
                    if(header==null) { out.write(bytes);header=bytes } else check(header!!.contentEquals(bytes)) { "FLAC codec header changed" }
                }
                while(!outputEnd) {
                    if(cancelled()) throw CancellationException("FLAC export cancelled")
                    if(!inputEnd) {
                        val index=codec.dequeueInputBuffer(WAIT)
                        if(index>=0) {
                            val buffer=codec.getInputBuffer(index) ?: error("FLAC input buffer unavailable");buffer.clear()
                            val n=minOf(info.dataSize-sent,(buffer.remaining()/info.frameSize*info.frameSize).toLong()).toInt()
                            require(n>0 || sent==info.dataSize) { "FLAC input buffer too small" }
                            val bytes=ByteArray(n);input.readFully(bytes);buffer.put(bytes)
                            codec.queueInputBuffer(index,0,n,sent/info.frameSize*1000000/info.sampleRate,if(n==0) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            sent+=n;inputEnd=n==0;lastProgress=System.nanoTime()
                        }
                    }
                    val meta=MediaCodec.BufferInfo();val index=codec.dequeueOutputBuffer(meta,WAIT)
                    if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) codec.outputFormat.getByteBuffer("csd-0")?.duplicate()?.let { writeHeader(it) }
                    else if(index>=0) {
                        try {
                            val buffer=codec.getOutputBuffer(index) ?: error("FLAC output unavailable");buffer.position(meta.offset);buffer.limit(meta.offset+meta.size)
                            if(meta.size>0) {
                                if(meta.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG!=0) writeHeader(buffer)
                                else { check(header!=null) { "FLAC audio preceded stream metadata" };val bytes=ByteArray(meta.size);buffer.get(bytes);out.write(bytes) }
                            }
                            outputEnd=meta.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;lastProgress=System.nanoTime()
                        } finally { codec.releaseOutputBuffer(index,false) }
                    }
                    check(System.nanoTime()-lastProgress<30000000000L) { "FLAC encoder stalled" }
                }
                check(header!=null && out.length()>header!!.size) { "FLAC encoder produced no audio frames" };out.fd.sync()
            } }
            stage="encoder cleanup"
            released=true
            ResourceCleanup.all({if(started)codec.stop()},{codec.release()})
            stage="full PCM verification"
            verify(source,info,temporary,cancelled)
            check(DraftJournal.identity(source,cancelled)==original) { "FLAC source changed" }
            if(cancelled()) throw CancellationException("FLAC export cancelled")
            stage="publication"
            Files.move(temporary.toPath(),output.toPath())
        } catch(e: Throwable) {
            val failure=if(e is CancellationException || e !is Exception)e else IllegalStateException("FLAC failed during " + stage + " using " + name + ", " + info.sampleRate + " Hz, " + info.channels + " channels: " + (e.message ?: e.javaClass.simpleName), e)
            primary=failure;throw failure
        } finally {
            if(!released) {
                val failure=primary
                if(failure!=null)ResourceCleanup.afterFailure(failure,{if(started)codec.stop()},{codec.release()})
                else ResourceCleanup.all({if(started)codec.stop()},{codec.release()})
            }
        }
        }
    }
    private fun verify(source: File,original: WavIO.Info,encoded: File,cancelled: () -> Boolean) {
        val extractor=MediaExtractor();var decoder: MediaCodec?=null;var started=false;var primary:Throwable?=null
        try {
            extractor.setDataSource(encoded.absolutePath);require(extractor.trackCount==1) { "FLAC extractor expected one audio track, got " + extractor.trackCount };extractor.selectTrack(0)
            val format=extractor.getTrackFormat(0);format.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT)
            val mime=format.getString(MediaFormat.KEY_MIME) ?: error("FLAC track MIME missing");require(mime==MediaFormat.MIMETYPE_AUDIO_FLAC) { "Encoded FLAC MIME mismatch: " + mime }
            val codec=MediaCodec.createDecoderByType(mime);decoder=codec;codec.configure(format,null,null,0);codec.start();started=true
            RandomAccessFile(source,"r").use { input ->
                input.seek(original.dataOffset);var compared=0L;var inputEnd=false;var outputEnd=false;var checkedFormat=false;var lastProgress=System.nanoTime()
                while(!outputEnd) {
                    if(cancelled()) throw CancellationException("FLAC lossless verification cancelled")
                    if(!inputEnd) {
                        val index=codec.dequeueInputBuffer(WAIT)
                        if(index>=0) {
                            val buffer=codec.getInputBuffer(index) ?: error("FLAC decoder input missing");buffer.clear();val n=extractor.readSampleData(buffer,0)
                            inputEnd=n<0;codec.queueInputBuffer(index,0,maxOf(n,0),if(inputEnd) 0 else extractor.sampleTime,if(inputEnd) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            if(!inputEnd) extractor.advance();lastProgress=System.nanoTime()
                        }
                    }
                    val meta=MediaCodec.BufferInfo();val index=codec.dequeueOutputBuffer(meta,WAIT)
                    if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f=codec.outputFormat
                        check(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==original.sampleRate && f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==original.channels && (!f.containsKey(MediaFormat.KEY_PCM_ENCODING) || f.getInteger(MediaFormat.KEY_PCM_ENCODING)==AudioFormat.ENCODING_PCM_16BIT)) { "FLAC decode format mismatch" };checkedFormat=true
                    } else if(index>=0) {
                        try {
                            if(meta.size>0 && meta.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                                check(checkedFormat && meta.size.toLong()<=original.dataSize-compared) { "FLAC decoded length mismatch" }
                                val buffer=codec.getOutputBuffer(index) ?: error("FLAC decoder output missing");buffer.position(meta.offset);buffer.limit(meta.offset+meta.size)
                                val actual=ByteArray(meta.size);val expected=ByteArray(meta.size);buffer.get(actual);input.readFully(expected)
                                check(actual.contentEquals(expected)) { "FLAC lossless PCM verification failed" };compared+=meta.size
                            }
                            outputEnd=meta.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;lastProgress=System.nanoTime()
                        } finally { codec.releaseOutputBuffer(index,false) }
                    }
                    check(System.nanoTime()-lastProgress<30000000000L) { "FLAC decoder stalled" }
                }
                check(compared==original.dataSize) { "FLAC decoded duration mismatch" }
            }
        } catch(e:Throwable) {primary=e;throw e}
        finally {
            val failure=primary
            if(failure!=null)ResourceCleanup.afterFailure(failure,{if(started)decoder?.stop()},{decoder?.release()},{extractor.release()})
            else ResourceCleanup.all({if(started)decoder?.stop()},{decoder?.release()},{extractor.release()})
        }
    }
}
