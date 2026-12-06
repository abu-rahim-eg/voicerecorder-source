package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Aligned source/result pair. No inference or implicit format conversion on mix changes. */
internal class AlignedPreviewPcm(original: File, processed: File,
    open: (File)->RandomAccessFile = { RandomAccessFile(it,"r") }) : AutoCloseable {
    enum class Side { ORIGINAL, PROCESSED, REMOVED }
    private val a = WavIO.read(original)
    private val b = WavIO.read(processed)
    val rate = a.sampleRate
    val channels = a.channels
    val frames = a.dataSize / a.frameSize
    private val handles = open(original).let { dry ->
        try { dry to open(processed) } catch(e:Throwable) {
            ResourceCleanup.afterFailure(e,{dry.close()})
            throw e
        }
    }
    private val dry = handles.first
    private val wet = handles.second
    init {
        try { require(a.sampleRate == b.sampleRate && a.channels == b.channels && frames == b.dataSize / b.frameSize) { "Preview pair is not aligned" } }
        catch (e: Exception) { ResourceCleanup.afterFailure(e,{close()});throw e }
    }
    fun read(start: Long, count: Int, side: Side, mix: Int,originalGain: Float=1f,processedGain: Float=1f): FloatArray {
        require(originalGain.isFinite() && processedGain.isFinite() && originalGain in 0f..1f && processedGain in 0f..1f)
        require(start in 0..frames && count >= 0 && count.toLong() <= frames-start && mix in 0..100) { "Preview range outside aligned audio" }
        require(count <= Int.MAX_VALUE / maxOf(a.frameSize,b.frameSize)) { "Preview block too large" }
        val da = ByteArray(count * a.frameSize); val db = ByteArray(count * b.frameSize)
        dry.seek(a.dataOffset + start*a.frameSize); dry.readFully(da)
        wet.seek(b.dataOffset + start*b.frameSize); wet.readFully(db)
        return FloatArray(count*channels) { i ->
            val x = decode(da,i*a.bits/8,a.bits); val y = decode(db,i*b.bits/8,b.bits)
            PreviewSampleMix.sample(x,y,side,mix,originalGain,processedGain)
        }
    }
    override fun close() { ResourceCleanup.all({dry.close()},{wet.close()}) }
    companion object {
        private fun decode(bytes: ByteArray, o: Int, bits: Int): Float = when(bits) {
            16 -> ((bytes[o].toInt() and 255) or (bytes[o+1].toInt() shl 8)).toShort()/32768f
            24 -> ((bytes[o].toInt() and 255) or ((bytes[o+1].toInt() and 255) shl 8) or (bytes[o+2].toInt() shl 16))/8388608f
            else -> Float.fromBits((bytes[o].toInt() and 255) or ((bytes[o+1].toInt() and 255) shl 8) or ((bytes[o+2].toInt() and 255) shl 16) or (bytes[o+3].toInt() shl 24))
        }
        fun save(original: File, processed: File, output: File, mix: Int, cancelled: () -> Boolean = {false}) {
            require(mix in 0..100) { "Invalid preview mix" }
            require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile != original.canonicalFile && output.canonicalFile != processed.canonicalFile)
            val ai=DraftJournal.identity(original,cancelled); val bi=DraftJournal.identity(processed,cancelled)
            val temporary=File.createTempFile(".mix_save_", ".wav.part",output.absoluteFile.parentFile)
            try {
                AlignedPreviewPcm(original,processed).use { pair ->
                    require(pair.frames*pair.channels*4 <= 0xffffffffL-36)
                    RandomAccessFile(temporary,"rw").use { out ->
                        out.write(ByteArray(44)); var frame=0L
                        while(frame<pair.frames) {
                            if(cancelled()) throw CancellationException("Mix save cancelled")
                            val count=minOf(2048L,pair.frames-frame).toInt()
                            for(value in pair.read(frame,count,Side.PROCESSED,mix)) { val bits=value.toBits(); repeat(4) { out.write(bits ushr (it*8)) } }
                            frame+=count
                        }
                        WavIO.header(out,pair.frames*pair.channels*4,pair.rate,pair.channels,32);out.fd.sync()
                    }
                }
                check(DraftJournal.identity(original,cancelled)==ai && DraftJournal.identity(processed,cancelled)==bi) { "Preview source changed" }
                if(cancelled()) throw CancellationException("Mix save cancelled")
                Files.move(temporary.toPath(),output.toPath())
            } finally { temporary.delete() }
        }
    }
}
