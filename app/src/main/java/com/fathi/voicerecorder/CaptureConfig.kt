package com.fathi.voicerecorder

/** Immutable per-session settings. Continuing a file must not alter global preferences. */
data class CaptureConfig(
    val format: Format,
    val sampleRate: Int,
    val bitDepth: Int,
    val bitRate: Int,
    val stereo: Boolean,
    val source: Source,
    val playbackPackage: String = "",
    val micGate:MicGate.Parameters=MicGate.Parameters(),
    val captureRange:CaptureRange.Parameters=CaptureRange.Parameters(),
    val automaticCapture:AutomaticCaptureControl.Settings?=null,
    val liveSilence:LiveSilenceShortener.Settings?=null,
    val liveDenoise:LiveDenoise=LiveDenoise(),
    val mixLevels:AutoMix.Settings=AutoMix.Settings()
) {
    val needsSystemAudio: Boolean get() = source == Source.SYSTEM_ONLY || source == Source.MIC_AND_SYSTEM

    fun continuing(info: WavIO.Info): CaptureConfig {
        require(!needsSystemAudio || info.bits == 16) {
            "System audio continuation supports 16-bit WAV only"
        }
        require(info.channels in 1..2 && info.bits in listOf(16, 24, 32)) {
            "Unsupported target WAV format"
        }
        return copy(format = Format.WAV, sampleRate = info.sampleRate,
            bitDepth = info.bits, stereo = info.channels == 2)
    }
}

fun Settings.captureConfig() = CaptureConfig(format, sampleRate, bitDepth, bitRate, stereo, source, playbackPackage,micGate,captureRange,if(automaticCaptureEnabled)automaticCapture else null,if(liveSilenceEnabled)liveSilence else null,liveDenoise,mixLevels)

/** Missing or false declarations must not silently select a processed fallback. */
fun unprocessedDeclared(value: String?): Boolean = value == "true"
