package com.fathi.voicerecorder

import java.security.MessageDigest

/** Count/digest evidence for supplied PCM16 blocks, not a decoder or timeline certificate.
 * FLAC MD5 uses signed interleaved little-endian PCM. Only 16-bit streams are supported.
 * Caller owns decoding, cancellation, source identity and publication. */
internal class FlacPcm16Evidence(private val info: FlacStreamInfo.Info) {
    data class Result(val frames: Long, val pcmMd5: String)
    private val digest = MessageDigest.getInstance("MD5")
    private val scratch = ByteArray(8192)
    private var frames = 0L
    private var terminal = false

    init {
        require(info.bits == 16 && info.channels in 1..8)
        require(info.declaredFrames > 0) { "Unknown FLAC frame count" }
        require(info.pcmMd5.matches(Regex("[0-9a-f]{32}")) && info.pcmMd5.any { it != '0' }) {
            "Unknown FLAC PCM digest"
        }
    }

    @Synchronized fun accept(samples: ShortArray) {
        check(!terminal) { "PCM evidence session is terminal" }
        try {
            require(samples.size % info.channels == 0) { "Incomplete PCM frame" }
            val count = samples.size / info.channels
            require(count.toLong() <= info.declaredFrames - frames) { "PCM exceeds declared frame count" }
            var at = 0
            while (at < samples.size) {
                val n = minOf(scratch.size / 2, samples.size - at)
                for (i in 0 until n) {
                    val value = samples[at + i].toInt()
                    scratch[i * 2] = value.toByte()
                    scratch[i * 2 + 1] = (value shr 8).toByte()
                }
                digest.update(scratch, 0, n * 2)
                at += n
            }
            frames += count
        } catch (failure: Throwable) {
            terminal = true
            throw failure
        }
    }

    /** Call only after decoder EOF. Never authorizes exactTimeline or publication by itself. */
    @Synchronized fun finish(): Result {
        check(!terminal) { "PCM evidence session is terminal" }
        terminal = true
        require(frames == info.declaredFrames) { "PCM is shorter than declared frame count" }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        require(actual == info.pcmMd5) { "PCM digest differs from FLAC STREAMINFO" }
        return Result(frames, actual)
    }
}
