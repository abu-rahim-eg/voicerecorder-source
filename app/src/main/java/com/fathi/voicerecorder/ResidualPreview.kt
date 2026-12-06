package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Read-only aligned difference preview, not isolated noise or an accepted replacement stage. */
internal object ResidualPreview {
    data class Alignment(val sampleRate: Int, val channels: Int, val frames: Long)

    /** Equal format/duration cannot prove alignment. Caller must supply a verified zero-offset timeline. */
    fun render(original: File, processed: File, destination: File, alignment: Alignment,
               cancelled: () -> Boolean = { false }) {
        require(destination.canonicalFile != original.canonicalFile && destination.canonicalFile != processed.canonicalFile &&
            !destination.exists() && !Files.isSymbolicLink(destination.toPath())) { "Choose a new residual preview filename" }
        val a=WavIO.read(original);val b=WavIO.read(processed)
        require(a.sampleRate==alignment.sampleRate && b.sampleRate==alignment.sampleRate &&
            a.channels==alignment.channels && b.channels==alignment.channels && alignment.frames>0 &&
            a.dataSize/a.frameSize==alignment.frames && b.dataSize/b.frameSize==alignment.frames) {
            "Residual requires complete sample-aligned audio with matching rate, channels and frame count"
        }
        val length=alignment.frames*alignment.channels*4
        require(length<=0xffffffffL-36) { "Residual exceeds WAV size limit" }
        val originalIdentity=DraftJournal.identity(original,cancelled)
        val processedIdentity=DraftJournal.identity(processed,cancelled)
        val parent=destination.absoluteFile.parentFile
        require(parent!=null && parent.isDirectory) { "Residual output directory unavailable" }
        val temporary=File.createTempFile(".residual_",".wav",parent)
        try {
            RandomAccessFile(original,"r").use { inputA -> RandomAccessFile(processed,"r").use { inputB ->
                RandomAccessFile(temporary,"rw").use { output ->
                    output.write(ByteArray(44));inputA.seek(a.dataOffset);inputB.seek(b.dataOffset)
                    val framesPerBlock=4096
                    val bufferA=ByteArray(framesPerBlock*a.frameSize)
                    val bufferB=ByteArray(framesPerBlock*b.frameSize)
                    val bufferOut=ByteArray(framesPerBlock*alignment.channels*4)
                    var remaining=alignment.frames
                    while (remaining>0) {
                        if (cancelled()) throw CancellationException("Residual preview cancelled")
                        val frames=minOf(remaining,framesPerBlock.toLong()).toInt()
                        inputA.readFully(bufferA,0,frames*a.frameSize);inputB.readFully(bufferB,0,frames*b.frameSize)
                        repeat(frames*alignment.channels) { sample ->
                            val difference=decode(bufferA,sample*(a.bits/8),a.bits)-decode(bufferB,sample*(b.bits/8),b.bits)
                            require(difference.isFinite() && difference in -Float.MAX_VALUE.toDouble()..Float.MAX_VALUE.toDouble()) {
                                "Residual contains non-finite or unrepresentable samples"
                            }
                            val bits=difference.toFloat().toBits();val offset=sample*4
                            for (i in 0..3) bufferOut[offset+i]=(bits ushr (8*i)).toByte()
                        }
                        output.write(bufferOut,0,frames*alignment.channels*4);remaining-=frames
                    }
                    WavIO.header(output,length,alignment.sampleRate,alignment.channels,32);output.fd.sync()
                }
            } }
            check(DraftJournal.identity(original,cancelled)==originalIdentity &&
                DraftJournal.identity(processed,cancelled)==processedIdentity) { "Preview input changed during residual rendering" }
            WavIO.read(temporary)
            if (cancelled()) throw CancellationException("Residual preview cancelled")
            Files.move(temporary.toPath(),destination.toPath())
        } finally { temporary.delete() }
    }

    private fun decode(bytes: ByteArray, offset: Int, bits: Int): Double {
        val value=when(bits) {
            16 -> ((bytes[offset].toInt() and 255) or (bytes[offset+1].toInt() shl 8)).toShort().toDouble()/32768
            24 -> ((bytes[offset].toInt() and 255) or ((bytes[offset+1].toInt() and 255) shl 8) or
                (bytes[offset+2].toInt() shl 16)).toDouble()/8388608
            else -> Float.fromBits((bytes[offset].toInt() and 255) or ((bytes[offset+1].toInt() and 255) shl 8) or
                ((bytes[offset+2].toInt() and 255) shl 16) or (bytes[offset+3].toInt() shl 24)).toDouble()
        }
        require(value.isFinite()) { "Non-finite preview input sample" }
        return value
    }
}
