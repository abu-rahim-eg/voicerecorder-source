package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spoken text needs a space between a number and the word next to it, or a screen reader runs them
 * together and the sentence stops making sense. Every case here is a fault found in the line-by-line
 * review: "up to256 blocks" was heard as one glued word. The check fails if any of them comes back. */
class SpokenSpacingTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    private fun fixed(path: String, good: String, bad: String) {
        val text = source(path)
        assertTrue("Missing the fixed wording in $path: $good", text.contains(good))
        assertFalse("Glued wording came back in $path: $bad", text.contains(bad))
    }

    @Test
    fun theFilterListWindowSaysItsNumbersSeparately() {
        fixed("ui/OrderedFileEffectsDialog.kt", "up to 256 blocks, 64 MiB per window", "up to256 blocks")
        fixed("ui/OrderedFileEffectsDialog.kt", "up to 3 full-quality decisions, 256 MiB", "up to3 full-quality")
        fixed("ui/OrderedFileEffectsDialog.kt", "Up to 200 snapshots, 32 MiB", "Up to200 snapshots")
        fixed("ui/OrderedFileEffectsDialog.kt", "Up to 3 jobs, 1 GiB", "Up to3 jobs")
        fixed("ui/OrderedFileEffectsDialog.kt", "Stereo, 2 channels", "Stereo,2channels")
        fixed("ui/OrderedFileEffectsDialog.kt", "Mono, 1 channel", "Mono,1channel")
        fixed("ui/OrderedFileEffectsDialog.kt", "needs 48000 Hz input", "needs48000Hz")
        fixed("ui/OrderedFileEffectsDialog.kt", "requires 48 kilohertz", "requires48kHz")
        fixed("ui/OrderedFileEffectsDialog.kt", "compression 0 to 8", "compression0..8")
    }

    @Test
    fun theOtherScreensSayTheirNumbersTheSameWay() {
        fixed("ui/AudioBatchDialog.kt", "Up to 100 selected library files", "Up to100 selected library files")
        fixed("ui/EnhancementDialog.kt", "Up to 64 blocks per draft", "Up to64 blocks")
        fixed("ui/EnhancementDialog.kt", "recompute after 350 ms", "recompute after350ms")
        fixed("ui/AudioEditListDialog.kt", "up to 100 changes", "up to100 changes")
        fixed("ui/AudioExportJobsDialog.kt", "Up to 3 saved jobs, 1 GiB input storage", "Up to3 saved jobs")
        fixed("ui/LoudnessSummaryControl.kt", "sampled every 100 ms", "sampled every100ms")
        fixed("ui/LoudnessSummaryControl.kt", "may yield 0 loudness units", "may yield0loudness units")
        fixed("ui/LoudnessSummaryControl.kt", "Below 48 kilohertz", "Below48kHz")
        fixed("ui/LoudnessSummaryControl.kt", "resampled to 48 kilohertz", "resampled to48kHz")
        fixed("ui/SileroControls.kt", "Runs at 8 kilohertz or 16 kilohertz", "Runs at8 or16 kHz")
        fixed("ui/SileroControls.kt", "decisions have 32 ms resolution", "decisions have32ms")
        fixed("ui/LiveSilenceControls.kt", "measured in 20 ms windows", "measured in20ms")
        fixed("ui/WaveformNavigation.kt", "Waveform landmarks, read-only", "Waveform landmarks,read-only")
        fixed("ui/WaveformNavigation.kt", "at least 200 ms at or below minus 60 decibels", "at least200ms at/below-60dBFS")
        fixed("ui/WaveformNavigation.kt", "Local peaks: 20 ms", "Local peaks:20ms")
        fixed("ui/MultibandControls.kt", "static 0 decibels", "static0dBFS")
        fixed("ui/MultibandControls.kt", "is 5 ms look-ahead, 100 ms release", "is5ms look-ahead,100ms release")
        fixed("ui/DeepFilterControls.kt", "range minus 100 to 100 decibels", "range minus 100 to100decibels")
    }

    @Test
    fun theFiltersAndExportJobsSayTheirNumbersSeparately() {
        fixed("OrderedEffectsRender.kt", "reused, " + "\${report.rendered}" + " rendered", "reused,\${report.rendered}")
        fixed("OrderedEffectsCompatibility.kt", "requires 48000 Hz", "requires48000Hz")
        fixed("OrderedEffectsCompatibility.kt", "more than 256 samples per channel", "more than256samples")
        fixed("DeepFilterAudio.kt", "needs a mono float workspace at 48 kilohertz", "requires48000Hz")
        fixed("FullSubNetOffline.kt", "at 16 kilohertz, more than 256 samples", "at16kilohertz, more than256samples")
        fixed("AudioExportJobs.kt", "Export job storage limit 1 GiB reached", "storage limit1GiB")
        fixed("LoudnessSummary.kt", "final 400 ms", "final400ms")
        fixed("LoudnessSummary.kt", "Unavailable, needs 400 ms", "Unavailable, needs400ms")
    }

    @Test
    fun theStageAndModelNoticesSayTheirNumbersSeparately() {
        fixed("ui/DeepFilterControls.kt", "App wet mix is separate. 0 decibels of attenuation is unchanged audio; 100 decibels means", "separate.0decibels")
        fixed("ui/DeepFilterControls.kt", "supports beta 0 to 1", "supports beta0 to1")
        fixed("ui/EnhancementDialog.kt", "conversion below 48 kilohertz", "conversion below48 kHz")
        fixed("ui/GapStageControls.kt", "Amount 0 preserves time; 100 applies", "Amount0 preserves time;100 applies")
        fixed("ui/LiveDenoiseControls.kt", "Speex takes 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz; the WebRTC noise suppressor takes only 8 kilohertz or 16 kilohertz", "Speex8/16/32/44.1/48kHz")
        fixed("ui/MicrophoneEqControl.kt", "supported 0.1 to 10 range", "supported0.1to10 range")
        fixed("ui/ModelsDialog.kt", "copyright 2020 Xiang Hao", "copyright2020")
        fixed("ui/ModelsDialog.kt", "official 58-epoch checkpoint", "official58-epoch")
        fixed("ui/ModelsDialog.kt", "libvorbis 1.3.7, libogg 1.3.6", "libvorbis1.3.7")
        fixed("ui/ModelsDialog.kt", "ONNX Runtime 1.23.2", "ONNX Runtime1.23.2")
        fixed("ui/ModelsDialog.kt", "not bundled. 22,559,146 bytes total", "bundled.22,559,146bytes")
        fixed("ui/Mp3ExportDialog.kt", "at 16 kilohertz, 44100 hertz or 48 kilohertz", "at 16,44.1 or48 kHz")
        fixed("ui/DenoiseDialog.kt", "mono or stereo", "mono orstereo")
        fixed("ui/OrderedEffectsEditor.kt", "Offline FullSubNet, 16 kilohertz", "FullSubNet,16kHz")
        fixed("ui/MatchedListeningPanel.kt", "RMS, attenuation only, not a loudness", "RMS,attenuation only,not a loudness")
        fixed("ui/MatchedListeningPanel.kt", "Close matched listening, return to raw preview", "listening,return to raw")
        fixed("ui/MultibandControls.kt", "phase, not untouched original", "phase,not untouched")
        fixed("ui/MultibandControls.kt", "starting values, not loudness targets", "values,not loudness")
        fixed("ui/MultibandControls.kt", "Link threshold, ratio, times, knee and makeup", "threshold,ratio,times")
        fixed("ui/MultibandControls.kt", "Detector-only high-pass, 0 means off", "high-pass,0 means")
        fixed("ui/MultibandControls.kt", " decibels, sample peak", "decibels,sample peak")
        fixed("ui/FlacExportDialog.kt", "match rate, depth, channels and length", "rate,depth,channels")
        fixed("ui/MonoPreparationDialog.kt", "32-bit float, mono.", "32-bit float,mono.")
        fixed("ui/AudioBatchDialog.kt", "Choose files, review common filters, then start.", "files,review common filters,then start")
        fixed("ui/AudioBatchDialog.kt", "I reviewed selected files, common filters", "files,common filters")
        fixed("ui/AudioEditListDialog.kt", "interruption: 100 changes, 8 MiB per original, 64 originals, 64 MiB total", "interruption:100 changes,8 MiB per original,64 originals /64 MiB")
    }

    @Test
    fun theNoticesTheReviewFoundOnEighteenDecemberSayTheirNumbersSeparately() {
        fixed("AudioArrangementJournal.kt", "History exceeds 8 MiB", "History exceeds8 MiB")
        fixed("AudioArrangementJournal.kt", "History project limit 64 reached", "limit64 reached")
        fixed("AudioArrangementJournal.kt", "History storage limit 64 MiB", "limit64 MiB")
        fixed("AudioBatch.kt", "Choose 1 to 100 files", "Choose1 to100 files")
        fixed("AudioDecisionSnapshots.kt", "must be 1 to 80 characters", "be1 to80 characters")
        fixed("AudioExportJobs.kt", "Keep at most 3 export jobs", "at most3 export jobs")
        fixed("AudioExportJobs.kt", "from 16-bit integer preparation", "from16-bit integer")
        fixed("CaptureCapabilities.kt", "Bundled LAME 4.0, local encoding after 16-bit WAV capture", "LAME4.0")
        fixed("CaptureCapabilities.kt", "libvorbis 1.3.7 / libogg 1.3.6", "libvorbis1.3.7/libogg1.3.6")
        fixed("CapturedPcmFinalizer.kt", "must contain 16-bit audio", "contain16-bit")
        fixed("ExportConversionNotice.kt", "quantized to 24-bit integer", "to24-bit")
        fixed("ExportConversionNotice.kt", "quantized to 16-bit integer", "to16-bit")
        fixed("FlacWavExport.kt", "requires 16-bit PCM WAV", "requires16-bit")
        fixed("FrozenFileExport.kt", "Choose keeping the original rate, 16 kilohertz, 44100 hertz or 48 kilohertz", "original,16000,44100 or48000")
        fixed("InstalledModelCatalog.kt", "revision 502ebfab", "revision502ebfab")
        fixed("LoudnessWavAnalysis.kt", "float WAV from 8 kilohertz to 192 kilohertz", "WAV at8..192")
        fixed("Mp3WavExport.kt", "16-bit PCM WAV at 16 kilohertz, 44100 hertz or 48 kilohertz", "requires16-bitPCM WAV at16")
        fixed("MultibandCompressor.kt", "below 49% of input rate", "below49%")
        fixed("SpeexAudio.kt", "at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz, mono or stereo", "kHz,mono orstereo")
        fixed("VorbisWavExport.kt", "needs a 16-bit PCM WAV at 44100 hertz or 48 kilohertz, mono or stereo, with a bitrate from 64 to 192 kilobits a second", "requires16-bit PCM WAV at44.1/48kHz")
        fixed("WebrtcAudio.kt", "at 8 kilohertz or 16 kilohertz", "at 8 or16 kHz")
        fixed("WorkingAudioNotice.kt", "Input is already 32-bit float.", "already32-bit")
    }

    @Test
    fun theListeningAndExportNoticesKeepTheirCommas() {
        fixed("ui/MatchedListeningPanel.kt", "Input gain \${result.inputGain}, result gain", "inputGain},result gain")
        fixed("ui/MatchedListeningPanel.kt", "input \${value.inputGain}, result \${value.resultGain}", "inputGain},result \${value.resultGain}")
        fixed("ui/MultibandControls.kt", "unity compression; dry mix", "compression;dry mix")
        fixed("ui/MultibandControls.kt", "multiband settings, auto makeup off", "settings,auto makeup")
        fixed("ui/OrderedFileEffectsDialog.kt", " Hz, \${inputInfo?.second} channels preserved", " Hz,\${inputInfo?.second} channels")
        fixed("ui/OrderedFileEffectsDialog.kt", "Lossy codec, 16-bit encoder input", "codec,16-bit encoder")
    }
}
