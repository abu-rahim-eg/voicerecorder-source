package com.fathi.voicerecorder

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Build

enum class Format(
    val label: String,
    val ext: String,
    val sampleRates: List<Int>,
    val bitDepths: List<Int>,
    val bitRates: List<Int>
) {
    WAV("WAV", "wav", listOf(44100, 48000, 96000), listOf(16, 24, 32), emptyList()),
    FLAC("FLAC (lossless, checked after capture)", "flac", listOf(44100,48000), listOf(16), emptyList()),
    MP3("MP3 (local encoding after capture)", "mp3", listOf(44100, 48000), emptyList(), listOf(128, 192, 256, 320)),
    VORBIS("Vorbis (OGG, local encoding after capture)", "ogg", listOf(44100,48000), emptyList(), listOf(64,96,128,160,192)),
    AAC("AAC (M4A)", "m4a", listOf(44100, 48000), emptyList(), listOf(96, 128, 192, 256)),
    AMR("AMR", "amr", listOf(8000), emptyList(), listOf(12)),
    OPUS("OPUS (OGG)", "ogg", listOf(24000, 48000), emptyList(), listOf(32, 64, 96, 128));

    val availableBitDepths: List<Int>
        get() = bitDepths.filter { it != 24 || Build.VERSION.SDK_INT >= 31 }
}

enum class Source(val label: String) {
    MIC_BOTTOM("Primary microphone"),
    MIC_TOP("Camcorder microphone request"),
    RAW_MIC("Unprocessed microphone request"),
    SYSTEM_ONLY("System audio only"),
    MIC_AND_SYSTEM("Microphone and system audio"),
    BOTH_MICS("Stereo microphone request")
}

fun dualMicStatus(ctx: Context): Pair<Boolean, String> {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val mics = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .count { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
    val size = AudioRecord.getMinBufferSize(
        44100, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT
    )
    if (size <= 0) return Pair(false, "This device does not accept the stereo recording configuration")
    return if (mics >= 2) Pair(true, "The device reports multiple microphones and accepts stereo settings. Independent physical microphone capture is not verified.")
    else Pair(true, "The device accepts stereo settings but reports one microphone. Both channels may capture the same microphone.")
}

fun checkSourceAvailable(ctx: Context, s: Source): Pair<Boolean, String> {
    if (s != Source.SYSTEM_ONLY &&
        !ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
        return Pair(false, "No microphone reported by this device")
    }
    return when (s) {
        Source.RAW_MIC -> {
            val manager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (unprocessedDeclared(manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)))
                Pair(true, "Device declares an unprocessed microphone path. Hardware routing and processing still require a recording test; app equalizer settings remain separate.")
            else Pair(false, "This device does not declare an unprocessed microphone path. No processed-source fallback was selected.")
        }
        Source.MIC_BOTTOM -> Pair(true, "Primary microphone source selected. Physical microphone routing depends on the device.")
        Source.MIC_TOP -> Pair(true, "Camcorder source requested. The device may route this to its primary microphone.")
        Source.SYSTEM_ONLY, Source.MIC_AND_SYSTEM ->
            if (Build.VERSION.SDK_INT >= 29) Pair(true, "System audio requires consent for each recording and uses 16-bit WAV. Capture depends on the source app and Android policy.")
            else Pair(false, "System audio requires Android 10 or later")
        Source.BOTH_MICS -> {
            val r = dualMicStatus(ctx)
            r
        }
    }
}
