package com.fathi.voicerecorder

import android.content.Context

class Settings(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var liveSilenceEnabled:Boolean
        get()=p.getBoolean("liveSilenceEnabled",false) && liveSilence!=null
        set(v){require(!v || liveSilence!=null);p.edit().putBoolean("liveSilenceEnabled",v).apply()}
    var liveSilence:LiveSilenceShortener.Settings?
        get()=if(!p.contains("liveSilenceThreshold"))null else runCatching{LiveSilenceShortener.Settings(p.getInt("liveSilenceThreshold",1),p.getInt("liveSilenceRetain",0))}.getOrNull()
        set(v){require(v!=null);p.edit().putInt("liveSilenceThreshold",v.thresholdDb).putInt("liveSilenceRetain",v.retainedSeconds).apply()}

    var automaticCaptureEnabled:Boolean
        get()=p.getBoolean("automaticCaptureEnabled",false) && automaticCapture!=null
        set(v){require(!v || automaticCapture!=null);p.edit().putBoolean("automaticCaptureEnabled",v).apply()}
    var automaticCapture:AutomaticCaptureControl.Settings?
        get()=if(!p.contains("automaticThreshold"))null else runCatching {AutomaticCaptureControl.Settings(p.getInt("automaticThreshold",1),p.getInt("automaticDelay",0),p.getInt("automaticRetain",0))}.getOrNull()
        set(v){require(v!=null);p.edit().putInt("automaticThreshold",v.thresholdDb).putInt("automaticDelay",v.quietSeconds).putInt("automaticRetain",v.retainedSilenceSeconds).apply()}

    var captureRange: CaptureRange.Parameters
        get() = CaptureRange.Parameters(p.getBoolean("rangeEnabled",true),p.getInt("rangeLower",-60),p.getInt("rangeUpper",0),p.getBoolean("rangeFades",false),p.getInt("rangeFadeIn",0),p.getInt("rangeFadeOut",0))
        set(v) {v.validate();p.edit().putBoolean("rangeEnabled",v.enabled).putInt("rangeLower",v.lowerDb).putInt("rangeUpper",v.upperDb).putBoolean("rangeFades",v.fadesEnabled).putInt("rangeFadeIn",v.fadeInMs).putInt("rangeFadeOut",v.fadeOutMs).apply()}

    var liveDenoise:LiveDenoise
        get()=DenoiseAvailability.effectiveLive(LiveDenoise(p.getBoolean("liveDenoiseEnabled",false),p.getBoolean("liveDenoiseBypass",false),p.getInt("liveDenoiseAmount",100),p.getInt("liveDenoiseSuppression",-15),runCatching{LiveDenoise.Engine.valueOf(p.getString("liveDenoiseEngine","SPEEX") ?: "SPEEX")}.getOrDefault(LiveDenoise.Engine.SPEEX),p.getInt("liveDenoisePolicy",2)))
        set(v){v.validate();p.edit().putBoolean("liveDenoiseEnabled",v.enabled).putBoolean("liveDenoiseBypass",v.bypass).putInt("liveDenoiseAmount",v.amount).putInt("liveDenoiseSuppression",v.suppressionDb).putString("liveDenoiseEngine",v.engine.name).putInt("liveDenoisePolicy",v.policy).apply()}

    var micGate: MicGate.Parameters
        get() = MicGate.Parameters(p.getBoolean("micGateEnabled",false),p.getBoolean("micGateBypass",false),p.getInt("micGateThreshold",-40),p.getInt("micGateHysteresis",6),p.getInt("micGateAttack",5),p.getInt("micGateHold",100),p.getInt("micGateRelease",100),p.getInt("micGateAttenuation",-60),p.getInt("micGateAmount",100))
        set(v) {v.validate();p.edit().putBoolean("micGateEnabled",v.enabled).putBoolean("micGateBypass",v.bypass).putInt("micGateThreshold",v.thresholdDb).putInt("micGateHysteresis",v.hysteresisDb).putInt("micGateAttack",v.attackMs).putInt("micGateHold",v.holdMs).putInt("micGateRelease",v.releaseMs).putInt("micGateAttenuation",v.attenuationDb).putInt("micGateAmount",v.amount).apply()}

    /** Where several files imported at once go in a multitrack project. False means one after another on one
     * track, which is the default because separate tracks play at the same time and would overlap. */
    var multitrackImportOwnTracks: Boolean
        get() = p.getBoolean("multitrackImportOwnTracks", false)
        set(v) { p.edit().putBoolean("multitrackImportOwnTracks", v).apply() }

    /** Repair click command: how wide a stretch around the cursor is repaired, in milliseconds. Default 40. */
    var clickWindowMs: Int
        get() = p.getInt("clickWindowMs", ClickFix.DEFAULT_WINDOW_MS.toInt()).coerceIn(5, 500)
        set(v) { require(v in 5..500) { "The repair window must be 5 to 500 milliseconds" }; p.edit().putInt("clickWindowMs", v).apply() }

    /** Repair click command: how far a spike must stand out, in dBFS. Default -40. */
    var clickThresholdDb: Int
        get() = p.getInt("clickThresholdDb", ClickFix.SETTINGS.thresholdDb.toInt()).coerceIn(-80, 0)
        set(v) { require(v in -80..0) { "The click threshold must be between minus 80 and 0 dBFS" }; p.edit().putInt("clickThresholdDb", v).apply() }

    /** Split at pauses: the saved starting values. Defaults 0.8 s, -45 dB, 0.5 s, 100 ms. */
    internal var pauseDefaults: PauseSplit.Params
        get() = runCatching { PauseSplit.Params(p.getInt("pauseMs", 800), p.getFloat("pauseThresholdDb", -45f).toDouble(), p.getInt("pauseMinPieceMs", 500), p.getInt("pausePaddingMs", 100), true).also { it.validate() } }.getOrDefault(PauseSplit.Params())
        set(v) { v.validate(); p.edit().putInt("pauseMs", v.pauseMs).putFloat("pauseThresholdDb", v.thresholdDb.toFloat()).putInt("pauseMinPieceMs", v.minPieceMs).putInt("pausePaddingMs", v.paddingMs).apply() }

    fun resetEditingDefaults() { p.edit().remove("clickWindowMs").remove("clickThresholdDb").remove("pauseMs").remove("pauseThresholdDb").remove("pauseMinPieceMs").remove("pausePaddingMs").apply() }

    var format: Format
        get() = try {
            Format.valueOf(p.getString("format", Format.WAV.name) ?: Format.WAV.name)
        } catch (e: Exception) { Format.WAV }
        set(v) = p.edit().putString("format", v.name).apply()

    var playbackPackage: String
        get() = p.getString("playbackPackage", "") ?: ""
        set(v) = p.edit().putString("playbackPackage", v).apply()

    var confirmExit: Boolean
        get() = p.getBoolean("confirmExit", true)
        set(v) = p.edit().putBoolean("confirmExit", v).apply()
    var recordingSort: String
        get() = p.getString("recordingSort", "NEWEST") ?: "NEWEST"
        set(v) = p.edit().putString("recordingSort", v).apply()
    var quickRecordShortcut: Boolean
        get() = p.getBoolean("quickRecordShortcut", false)
        set(v) = p.edit().putBoolean("quickRecordShortcut", v).apply()

    var postRecordingEnhancement: Boolean
        get() = p.getBoolean("postRecordingEnhancement", false)
        set(v) = p.edit().putBoolean("postRecordingEnhancement", v).apply()

    var sampleRate: Int
        get() = p.getInt("sampleRate", 44100)
        set(v) = p.edit().putInt("sampleRate", v).apply()

    var bitDepth: Int
        get() = p.getInt("bitDepth", 16)
        set(v) = p.edit().putInt("bitDepth", v).apply()

    var bitRate: Int
        get() = p.getInt("bitRate", 128)
        set(v) = p.edit().putInt("bitRate", v).apply()

    var stereo: Boolean
        get() = p.getBoolean("stereo", false)
        set(v) = p.edit().putBoolean("stereo", v).apply()

    var source: Source
        get() = try {
            Source.valueOf(p.getString("source", Source.MIC_BOTTOM.name) ?: Source.MIC_BOTTOM.name)
        } catch (e: Exception) { Source.MIC_BOTTOM }
        set(v) = p.edit().putString("source", v.name).apply()

    fun normalize() {
        val f = format
        if (sampleRate !in f.sampleRates) sampleRate = f.sampleRates.first()
        val depths = f.availableBitDepths
        if (depths.isNotEmpty() && bitDepth !in depths) bitDepth = depths.first()
        if (f.bitRates.isNotEmpty() && bitRate !in f.bitRates) {
            bitRate = f.bitRates.firstOrNull { it == 128 } ?: f.bitRates.first()
        }
        if (f == Format.AMR) stereo = false
    }
}
