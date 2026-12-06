package com.fathi.voicerecorder

import android.media.MediaCodecList
import android.media.MediaFormat

/** Declared codec capabilities only. A short on-device encode/decode trial is still required. */
object CodecInventory {
    data class Encoder(val name: String, val mime: String, val maxChannels: Int,
                       val sampleRates: List<Int>, val bitrateMin: Int, val bitrateMax: Int)

    fun audioEncoders(): List<Encoder> {
        val wanted = setOf(MediaFormat.MIMETYPE_AUDIO_FLAC, MediaFormat.MIMETYPE_AUDIO_MPEG,
            MediaFormat.MIMETYPE_AUDIO_AAC, MediaFormat.MIMETYPE_AUDIO_AMR_NB, MediaFormat.MIMETYPE_AUDIO_OPUS)
        return MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { it.isEncoder }.flatMap { codec ->
            codec.supportedTypes.filter { it in wanted }.mapNotNull { mime ->
                try {
                    val audio = codec.getCapabilitiesForType(mime).audioCapabilities ?: return@mapNotNull null
                    val rates = audio.supportedSampleRates?.toList() ?: emptyList()
                    Encoder(codec.name, mime, audio.maxInputChannelCount, rates,
                        audio.bitrateRange.lower, audio.bitrateRange.upper)
                } catch (e: Exception) {
                    AppLog.error("Could not read encoder capabilities: " + codec.name + "/" + mime, e)
                    null
                }
            }
        }
    }

    fun accepts(encoderName: String, mime: String, sampleRate: Int, channels: Int, bitrate: Int? = null): Boolean {
        if (sampleRate <= 0 || channels !in 1..2) return false
        return try {
            val codec = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull {
                it.isEncoder && it.name == encoderName && mime in it.supportedTypes
            } ?: return false
            val format = MediaFormat.createAudioFormat(mime, sampleRate, channels)
            bitrate?.let { format.setInteger(MediaFormat.KEY_BIT_RATE, it) }
            codec.getCapabilitiesForType(mime).isFormatSupported(format)
        } catch (e: Exception) {
            AppLog.error("Encoder capability check failed", e)
            false
        }
    }
}
