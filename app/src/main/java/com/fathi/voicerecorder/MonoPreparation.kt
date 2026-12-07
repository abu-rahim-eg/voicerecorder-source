package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Explicit offline mono preparation. Windowed-sinc low-pass resampling, never silently in an engine. */
internal object MonoPreparation {
    fun render(source: File, output: File, targetRate: Int, cancelled: () -> Boolean = {false}) = renderChannels(source,output,targetRate,false,cancelled)
    fun renderChannels(source: File, output: File, targetRate: Int,preserveChannels: Boolean,cancelled: () -> Boolean = {false}) {
        require(targetRate==8000 || targetRate==16000 || targetRate==44100 || targetRate==48000)
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && source.canonicalFile!=output.canonicalFile)
        val sourceSnapshot=VerifiedWavSource.capture(source,cancelled);val info=sourceSnapshot.info;val frames=info.dataSize/info.frameSize
        require(frames>0)
        val channels=if(preserveChannels)info.channels else 1
        val count=(frames*targetRate+info.sampleRate/2)/info.sampleRate
        require(count>0 && count*channels*4<=0xffffffffL-36) { "Prepared copy would exceed WAV size limit" }
        val before=sourceSnapshot.identity
        val cutoff=minOf(1.0,targetRate.toDouble()/info.sampleRate)*0.94
        val radius=ceil(32.0/cutoff).toInt()
        val temporary=File.createTempFile(".prepare_render_", ".wav.part",output.absoluteFile.parentFile)
        try {
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(temporary,"rw").use { out ->
                out.write(ByteArray(44))
                val block=ByteArray((16384+radius*2)*info.frameSize)
                var first=-1L;var available=0
                fun read(index: Long,selectedChannel: Int): Double {
                    // Constant endpoint extension, no added silence or removed frames.
                    val k=index.coerceIn(0,frames-1)
                    if(k<first || k>=first+available) {
                        first=maxOf(0,k-radius)
                        available=minOf(block.size.toLong()/info.frameSize,frames-first).toInt()
                        input.seek(info.dataOffset+first*info.frameSize);input.readFully(block,0,available*info.frameSize)
                    }
                    val offset=((k-first)*info.frameSize).toInt();var sum=0.0
                    for(channel in (if(preserveChannels) selectedChannel..selectedChannel else 0 until info.channels)) {
                        val o=offset+channel*info.bits/8
                        val value=when(info.bits) {
                            16 -> ((block[o].toInt() and 255) or (block[o+1].toInt() shl 8)).toShort().toDouble()/32768
                            24 -> ((block[o].toInt() and 255) or ((block[o+1].toInt() and 255) shl 8) or (block[o+2].toInt() shl 16)).toDouble()/8388608
                            else -> Float.fromBits((block[o].toInt() and 255) or ((block[o+1].toInt() and 255) shl 8) or ((block[o+2].toInt() and 255) shl 16) or (block[o+3].toInt() shl 24)).toDouble()
                        }
                        require(value.isFinite()) { "Non-finite source sample" };sum+=value
                    }
                    return if(preserveChannels)sum else sum/info.channels
                }
                // Exact rational phases, bounded cache even for unusual relatively-prime rates.
                val divisor=gcd(info.sampleRate,targetRate)
                val phases=targetRate/divisor
                val cache=object: LinkedHashMap<Int,DoubleArray>(512,.75f,true) {
                    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int,DoubleArray>?)=size>512
                }
                fun coefficients(phase: Int): DoubleArray=cache.getOrPut(phase) {
                    val fraction=phase.toDouble()/phases
                    DoubleArray(radius*2+1) { k ->
                        val x=k-radius-fraction
                        val sinc=if(abs(x)<1e-12) cutoff else sin(PI*cutoff*x)/(PI*x)
                        val window=if(abs(x)<=radius) .42+.5*cos(PI*x/radius)+.08*cos(2*PI*x/radius) else 0.0
                        sinc*window
                    }.also { weights -> val sum=weights.sum();for(k in weights.indices) weights[k]/=sum }
                }
                for(index in 0 until count) {
                    if(index%1024==0L && cancelled()) throw CancellationException("Preparation cancelled")
                    val numerator=index*info.sampleRate
                    val center=numerator/targetRate
                    repeat(channels) {ch ->
                    val value=if(targetRate==info.sampleRate) read(index,ch) else {
                        val weights=coefficients(((numerator%targetRate)/divisor).toInt())
                        var sum=0.0;for(k in weights.indices) sum+=weights[k]*read(center+k-radius,ch);sum
                    }
                    require(value.isFinite() && value.toFloat().isFinite())
                    val bits=value.toFloat().toBits();repeat(4) { out.write(bits ushr (8*it)) }
                    }
                }
                WavIO.header(out,count*channels*4,targetRate,channels,32);out.fd.sync()
            } }
            check(DraftJournal.identity(source,cancelled)==before) { "Source changed during preparation" }
            if(cancelled()) throw CancellationException("Preparation cancelled")
            Files.move(temporary.toPath(),output.toPath())
        } finally { temporary.delete() }
    }
    private tailrec fun gcd(a: Int,b: Int): Int=if(b==0) a else gcd(b,a%b)
}
