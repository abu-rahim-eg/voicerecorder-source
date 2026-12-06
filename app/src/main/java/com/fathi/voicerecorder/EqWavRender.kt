package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Existing EQ, streamed to a distinct unclipped float WAV with fixed settings and per-channel state. */
internal object EqWavRender {
    data class Result(val samplePeak: Float,val frames: Long)
    /** The render a preview window asks for: it stops at the end field he set for this source, and renders the whole file when none is set.
     * Internal working copies call render() directly and are never bounded by a preview window. */
    fun renderForPreview(source: File,output: File,snapshot: EqSnapshot,cancelled: () -> Boolean={false}): Result =
        render(source,output,snapshot,cancelled,RenderEnd.endFor(source))

    /** endMs is the end he set in the preview window for this source. Zero renders the whole file; anything else stops there. */
    fun render(source: File,output: File,snapshot: EqSnapshot,cancelled: () -> Boolean={false},endMs: Long=0L): Result {
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && source.canonicalFile!=output.canonicalFile)
        val settings=EqSnapshot.decode(snapshot.encode());val engine=EqEngine();settings.applyTo(engine)
        val sourceSnapshot=VerifiedWavSource.capture(source,cancelled)
        val info=sourceSnapshot.info;val total=info.dataSize/info.frameSize
        // The end field stops the render there, the same way it stops playback.
        val count=if(endMs>0L)(endMs*info.sampleRate/1000L).coerceIn(1L,total) else total
        require(count>0 && count*info.channels*4<=0xffffffffL-36)
        val before=sourceSnapshot.identity;val eq=EqChain(engine,true);eq.prepare(info.channels,info.sampleRate)
        val mask=if(!snapshot.bypass && snapshot.bands.any{!it.regionAudible})EqRegionMask(info.channels,EqRegionMask.gains(snapshot.bands,info.sampleRate))else null
        val temporary=File.createTempFile(".eq_render_", ".wav.part",output.absoluteFile.parentFile);var peak=0f
        try {
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(temporary,"rw").use { out ->
                input.seek(info.dataOffset);out.write(ByteArray(44));val buffer=ByteArray(2048*info.frameSize);var frame=0L
                fun write(samples:FloatArray){for(y in samples){require(y.isFinite());peak=maxOf(peak,kotlin.math.abs(y));val bits=y.toBits();repeat(4){out.write(bits ushr(it*8))}}}
                while(frame<count) {
                    if(cancelled()) throw CancellationException("EQ rendering cancelled")
                    val frames=minOf(2048L,count-frame).toInt();input.readFully(buffer,0,frames*info.frameSize)
                    val processed=FloatArray(frames*info.channels)
                    for(i in 0 until frames) for(c in 0 until info.channels) {
                        val o=i*info.frameSize+c*info.bits/8
                        val x=when(info.bits) {
                            16 -> ((buffer[o].toInt() and 255) or (buffer[o+1].toInt() shl 8)).toShort()/32768f
                            24 -> ((buffer[o].toInt() and 255) or ((buffer[o+1].toInt() and 255) shl 8) or (buffer[o+2].toInt() shl 16))/8388608f
                            else -> Float.fromBits((buffer[o].toInt() and 255) or ((buffer[o+1].toInt() and 255) shl 8) or ((buffer[o+2].toInt() and 255) shl 16) or (buffer[o+3].toInt() shl 24))
                        }
                        require(x.isFinite());val y=eq.process(x,c);require(y.isFinite()) { "EQ produced non-finite audio" }
                        processed[i*info.channels+c]=y
                    };write(mask?.process(processed) ?: processed);frame+=frames
                }
                if(cancelled())throw CancellationException("EQ rendering cancelled")
                mask?.let{write(it.finish())}
                WavIO.header(out,count*info.channels*4,info.sampleRate,info.channels,32);out.fd.sync()
            } }
            check(DraftJournal.identity(source,cancelled)==before) { "Source changed during EQ rendering" }
            if(cancelled()) throw CancellationException("EQ rendering cancelled")
            Files.move(temporary.toPath(),output.toPath());return Result(peak,count)
        } finally { temporary.delete() }
    }
}
