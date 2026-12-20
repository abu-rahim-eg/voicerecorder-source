package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt

/** Full-rate stereo-safe Speex render. One fresh state/channel,20ms WOLA delay flushed and removed. */
internal object SpeexAudio {
    val rates=setOf(8000,16000,32000,44100,48000)
    fun interface Processor { fun process(samples: ShortArray) }
    fun render(source: File,output: File, processors: List<Processor>, cancelled: () -> Boolean = {false}) {
        require(!output.exists() && source.canonicalFile!=output.canonicalFile)
        val info=WavIO.read(source)
        require(info.sampleRate in rates && info.bits==16 && info.encoding==1) { "Speex needs a 16-bit PCM WAV at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz, mono or stereo. Nothing is converted for you." }
        require(processors.size==info.channels)
        val count=info.dataSize/info.frameSize;val block=info.sampleRate/50
        require(count>0 && count*info.channels*4<=0xffffffffL-36)
        val identity=DraftJournal.identity(source,cancelled);var complete=false
        try {
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(output,"rw").use { out ->
                input.seek(info.dataOffset);out.write(ByteArray(44))
                val channels=List(info.channels) { ShortArray(block) }
                val blocks=(count+block-1)/block+1 // one whole block flushes WOLA delay
                var written=0L
                for(frame in 0 until blocks) {
                    if(cancelled()) throw CancellationException("Speex cancelled")
                    for(i in 0 until block) {
                        for(c in channels.indices) channels[c][i]=if(frame*block+i<count) {
                            (input.readUnsignedByte() or (input.readUnsignedByte() shl 8)).toShort()
                        } else 0
                    }
                    for(c in channels.indices) processors[c].process(channels[c])
                    if(frame>0) for(i in 0 until block) {
                        if(written>=count) break
                        for(c in channels.indices) {
                            val bits=(channels[c][i]/32768f).toBits();repeat(4) { out.write(bits ushr (it*8)) }
                        };written++
                    }
                }
                check(written==count);WavIO.header(out,count*info.channels*4,info.sampleRate,info.channels,32);out.fd.sync()
            } }
            check(DraftJournal.identity(source,cancelled)==identity) { "Speex input changed" }
            if(cancelled()) throw CancellationException("Speex cancelled")
            complete=true
        } finally { if(!complete) output.delete() }
    }
}
