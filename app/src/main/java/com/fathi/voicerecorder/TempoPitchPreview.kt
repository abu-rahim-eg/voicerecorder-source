package com.fathi.voicerecorder

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Short preview of a tempo/pitch setting. Nothing is written to disk. */
object TempoPitchPreview {
    const val DEFAULT_SECONDS = 5

    /** Frame-aligned slice of up to [seconds] starting at [positionMs]. Empty when the position is at or past the end. */
    fun slice(pcm: TempoPitchJob.Pcm, positionMs: Long, seconds: Int = DEFAULT_SECONDS): ShortArray {
        val totalFrames = pcm.samples.size / pcm.channels
        val start = (positionMs.coerceAtLeast(0) * pcm.sampleRate / 1000).coerceAtMost(totalFrames.toLong()).toInt()
        val end = minOf(totalFrames.toLong(), start.toLong() + seconds.toLong() * pcm.sampleRate).toInt()
        return pcm.samples.copyOfRange(start * pcm.channels, end * pcm.channels)
    }

    /** Reads only the needed seconds from a WAV, so a long file is never loaded whole. */
    fun readSegment(wav: java.io.File, positionMs: Long, seconds: Int = DEFAULT_SECONDS): TempoPitchJob.Pcm = TempoPitchWavReader(wav).use { r ->
        val start = (positionMs.coerceAtLeast(0) * r.sampleRate / 1000).coerceAtMost(r.frames)
        val count = minOf(r.frames - start, seconds.toLong() * r.sampleRate).toInt()
        TempoPitchJob.Pcm(r.sampleRate, r.channels, r.readFrames(start, count))
    }

    /** Processes the slice with the engine. Null if cancelled. Fails with a clear message when there is nothing to play. */
    fun render(
        pcm: TempoPitchJob.Pcm, positionMs: Long, engine: TempoPitchEngine, params: TempoPitchParams,
        seconds: Int = DEFAULT_SECONDS, isCancelled: () -> Boolean = { false }
    ): TempoPitchJob.Pcm? {
        val part = slice(pcm, positionMs, seconds)
        require(part.isNotEmpty()) { "Nothing to preview here, move the position earlier" }
        val out = engine.process(part, pcm.sampleRate, pcm.channels, params, {}, isCancelled) ?: return null
        require(out.isNotEmpty()) { "Engine returned no audio" }
        return TempoPitchJob.Pcm(pcm.sampleRate, pcm.channels, out)
    }

    /** Plays and blocks until finished or [isCancelled]. Always releases the track. */
    fun play(pcm: TempoPitchJob.Pcm, isCancelled: () -> Boolean) {
        val mask = if (pcm.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(pcm.sampleRate).setChannelMask(mask).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.samples.size * 2).build()
        try {
            track.write(pcm.samples, 0, pcm.samples.size)
            track.play()
            val frames = pcm.samples.size / pcm.channels
            while (!isCancelled() && track.playbackHeadPosition < frames && track.playState == AudioTrack.PLAYSTATE_PLAYING) Thread.sleep(30)
        } finally { runCatching { track.stop() }; track.release() }
    }
}
