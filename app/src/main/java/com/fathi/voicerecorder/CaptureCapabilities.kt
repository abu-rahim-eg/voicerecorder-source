package com.fathi.voicerecorder

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaFormat

/** Lightweight current declarations. No capture, encoding trial, permission request or file mutation. */
object CaptureCapabilities {
    fun inputs(context: Context): List<InputDeclaration> {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return manager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { device ->
            InputDeclaration(device.id, device.productName.toString(), device.sampleRates.toSet(),
                device.channelCounts.toSet(), device.encodings.toSet())
        }
    }

    /** Lightweight declarations only, no microphone opened and no trial acceptance. */
    private fun selectable(context: Context,candidate: CaptureConfig): Boolean {
        if(!checkSourceAvailable(context,candidate.source).first) return false
        val report=inspect(context,candidate)
        val input=candidate.source==Source.SYSTEM_ONLY || report.inputCandidates.isNotEmpty()
        val pcm=candidate.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS) || candidate.needsSystemAudio
        val encoder=if(candidate.needsSystemAudio || candidate.format==Format.WAV) true else report.encoderCandidates.isNotEmpty()
        return input && encoder && (!pcm || (report.minimumBufferBytes ?: 0)>0)
    }
    fun selectableRates(context: Context,config: CaptureConfig): List<Int> = config.format.sampleRates.filter { selectable(context,config.copy(sampleRate=it)) }
    fun selectableQualities(context: Context,config: CaptureConfig): List<Int> =
        if(config.format.bitDepths.isNotEmpty()) config.format.availableBitDepths.filter { depth ->
            (!config.needsSystemAudio || depth==16) && selectable(context,config.copy(bitDepth=depth))
        } else if(config.needsSystemAudio) emptyList() else config.format.bitRates.filter { selectable(context,config.copy(bitRate=it)) }

    fun inspect(context: Context, config: CaptureConfig): DeclaredCaptureSupport {
        val issues = mutableListOf<String>()
        val source = checkSourceAvailable(context, config.source)
        if (!source.first) issues += source.second
        val pcm = config.format == Format.WAV || config.format == Format.MP3 || config.format == Format.FLAC || config.format == Format.VORBIS || config.needsSystemAudio
        val amr = !pcm && config.format == Format.AMR
        val channels = if (amr) 1 else if (config.stereo) 2 else 1
        val sampleRate = if (amr) 8000 else config.sampleRate
        val depth = if (config.needsSystemAudio || config.format==Format.MP3 || config.format==Format.FLAC || config.format==Format.VORBIS || !pcm) 16 else config.bitDepth
        val encoding = when (depth) {
            16 -> AudioFormat.ENCODING_PCM_16BIT
            24 -> if (android.os.Build.VERSION.SDK_INT >= 31) AudioFormat.ENCODING_PCM_24BIT_PACKED else 0
            32 -> AudioFormat.ENCODING_PCM_FLOAT
            else -> 0
        }
        val candidates = if (config.source == Source.SYSTEM_ONLY) emptyList() else
            inputs(context).filter { it.accepts(sampleRate, channels, encoding) }.map { it.label }
        if (config.source != Source.SYSTEM_ONLY && candidates.isEmpty())
            issues += "No reported input route declares this PCM combination. System routing or conversion may differ."
        val buffer = if (pcm && encoding > 0) AudioRecord.getMinBufferSize(sampleRate,
            if (channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO, encoding) else null
        if (pcm && (buffer == null || buffer <= 0)) issues += "AudioRecord rejects the requested buffer configuration."
        val encoders = if(config.format==Format.VORBIS && !config.needsSystemAudio) listOf("Bundled libvorbis 1.3.7 / libogg 1.3.6, local encoding after 16-bit PCM; Android trial unverified") else if(config.format==Format.FLAC && !config.needsSystemAudio) CodecInventory.audioEncoders().filter { it.mime==MediaFormat.MIMETYPE_AUDIO_FLAC && CodecInventory.accepts(it.name,it.mime,sampleRate,channels) }.map { it.name } else if(config.format==Format.MP3 && !config.needsSystemAudio) listOf("Bundled LAME 4.0, local encoding after 16-bit WAV capture; device trial unverified") else if (pcm) emptyList() else {
            val mime = when (config.format) {
                Format.AAC -> MediaFormat.MIMETYPE_AUDIO_AAC
                Format.AMR -> MediaFormat.MIMETYPE_AUDIO_AMR_NB
                Format.OPUS -> MediaFormat.MIMETYPE_AUDIO_OPUS
                else -> ""
            }
            // AMR-NB MediaRecorder ignores the generic rate/channel selectors.
            val rate = if (config.format == Format.AMR) 8000 else config.sampleRate
            val count = if (config.format == Format.AMR) 1 else channels
            val bitrate = if (config.format == Format.AMR) null else config.bitRate * 1000
            CodecInventory.audioEncoders().filter {
                it.mime == mime && CodecInventory.accepts(it.name, mime, rate, count, bitrate)
            }.map { it.name }
        }
        if(config.format==Format.FLAC && !config.needsSystemAudio && encoders.isEmpty()) issues += "No FLAC encoder declares this combination; capture is not verified."
        if (!pcm && encoders.isEmpty()) issues += "No MediaCodec encoder declares this combination. MediaRecorder still requires a separate recording trial."
        return DeclaredCaptureSupport(candidates, encoders, buffer, issues)
    }
}
