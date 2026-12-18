package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files

/** Capture ownership only. The selected exporter owns codec verification and atomic publication. */
internal object CapturedPcmFinalizer {
    sealed class Result {
        data class Saved(val output: File,val pcmRemains: Boolean): Result()
        data class Retained(val pcm: File,val cause: Exception): Result()
        data class Discarded(val pcmRemains: Boolean): Result()
    }
    fun finish(pcm: File,output: File,captureValid: Boolean,discard: () -> Boolean,
               encode: () -> Unit): Result {
        try {
            if(discard()) return Result.Discarded(pcm.exists() && !pcm.delete())
            require(captureValid) { "Capture interrupted before encoding" }
            require(pcm.isFile && !Files.isSymbolicLink(pcm.toPath())) { "Captured PCM unavailable" }
            require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile!=pcm.canonicalFile) { "Output filename already in use" }
            val info=WavIO.read(pcm)
            require(info.encoding==1 && info.bits==16 && info.dataSize>0) { "Captured PCM must contain 16-bit audio" }
            encode()
            check(output.isFile && !Files.isSymbolicLink(output.toPath()) && output.length()>0) { "Encoder returned without a published output" }
            // An exporter that returned after publishing owns the saved output. Do not remove it.
            return Result.Saved(output,pcm.exists() && !pcm.delete())
        } catch(e: Exception) {
            if(discard()) return Result.Discarded(pcm.exists() && !pcm.delete())
            val kept=if(pcm.isFile && !Files.isSymbolicLink(pcm.toPath())) RecoveryFiles.preserve(pcm) else pcm
            return Result.Retained(kept,e)
        }
    }
}
