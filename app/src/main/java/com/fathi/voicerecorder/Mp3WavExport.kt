package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Real MP3 encoder path. Flush and final LAME-tag rewrite precede no-replace publication. */
internal object Mp3WavExport {
    interface Encoder {
        val sampleRate: Int
        val channelCount: Int
        fun encode(samples: ShortArray,frames: Int,channels: Int,output: ByteArray): Int
        fun flush(output: ByteArray): Int
        fun tag(output: ByteArray): Int
    }
    fun bitrates(rate: Int)=if(rate==16000) listOf(128) else if(rate in listOf(44100,48000)) listOf(128,192,256,320) else emptyList()
    fun render(source: File,output: File,encoder: Encoder,cancelled: () -> Boolean={false}) {
        fun checkCancel(){if(cancelled())throw CancellationException("MP3 export cancelled")}
        checkCancel()
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile!=source.canonicalFile)
        val snapshot=VerifiedWavSource.capture(source,cancelled)
        val info=snapshot.info
        require(info.encoding==1 && info.bits==16 && bitrates(info.sampleRate).isNotEmpty()) { "MP3 export needs a 16-bit PCM WAV at 16 kilohertz, 44100 hertz or 48 kilohertz. Nothing is converted for you." }
        require(encoder.sampleRate==info.sampleRate && encoder.channelCount==info.channels) { "MP3 encoder format differs from verified WAV source" }
        val count=info.dataSize/info.frameSize;require(count>0)
        val identity=snapshot.identity
        val temporary=File.createTempFile(".mp3_export_",".tmp",output.absoluteFile.parentFile)
        try {
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(temporary,"rw").use { out ->
                input.seek(info.dataOffset);val pcm=ShortArray(4096*info.channels);val bytes=ByteArray(1.25.times(4096).toInt()+7200);var frame=0L
                fun append(n: Int) { check(n in 0..bytes.size) { "MP3 encode failed: $n" };out.write(bytes,0,n) }
                while(frame<count) {
                    if(cancelled()) throw CancellationException("MP3 export cancelled")
                    val frames=minOf(4096L,count-frame).toInt()
                    for(i in 0 until frames*info.channels) pcm[i]=(input.readUnsignedByte() or (input.readUnsignedByte() shl 8)).toShort()
                    append(encoder.encode(pcm,frames,info.channels,bytes));frame+=frames
                }
                checkCancel()
                append(encoder.flush(bytes));val length=out.length()
                checkCancel()
                val tag=encoder.tag(bytes)
                check(tag in 1..bytes.size && tag<=length) { "MP3 final gapless tag unavailable" }
                out.seek(0);out.write(bytes,0,tag);out.fd.sync()
                check(length>4) { "MP3 encoder produced no audio" }
                out.seek(0);check(out.readUnsignedByte()==255 && out.readUnsignedByte() and 0xe0==0xe0) { "MP3 stream header missing" }
            } }
            check(DraftJournal.identity(source,cancelled)==identity) { "MP3 input changed" }
            if(cancelled()) throw CancellationException("MP3 export cancelled")
            Files.move(temporary.toPath(),output.toPath())
        } finally { temporary.delete() }
    }
}
