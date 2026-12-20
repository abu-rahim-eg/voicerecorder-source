package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.DynamicsAudio

/** All exposed controls use labeled slider + direct-entry + repeat-step controls. */
@Composable
internal fun DynamicsControls(p: DynamicsAudio.Parameters,enabled: Boolean,onChange: (DynamicsAudio.Parameters)->Unit) {
    val view=LocalView.current
    LaunchedEffect(p.notice){if(p.notice.isNotEmpty())view.announceForAccessibility(p.notice)}
    Column {
        if(p.notice.isNotEmpty()) Text(p.notice)
        when(p.kind) {
            DynamicsAudio.Kind.COMPRESSOR -> Text("Linked-channel peak or RMS compressor. Soft knee, attack/release and optional makeup gain. Not a loudness normalizer or peak ceiling.")
            DynamicsAudio.Kind.SATURATION -> Text("Tanh soft saturation with drive compensation. Oversampling can be off or eight times. Eight times uses FIR up and down sampling that reduces aliasing, but does not guarantee its absence. Off uses much less CPU and can alias. File duration and alignment are preserved either way.")
            DynamicsAudio.Kind.DEESSER -> Text("De-esser with frequency-selective detector. Wideband reduces the whole voice; Split band reduces the complementary high-frequency component using a gentle one-pole crossover. Neither guarantees artifact-free speech.")
            DynamicsAudio.Kind.LIMITER -> Text("Linked-channel sample-peak limiter with compensated lookahead, attack anticipation, release and gain-reduction readout. A final immediate sample safety cap keeps peaks under ceiling even if attack is slow. Optional measured true-peak guard applies extra constant attenuation after sample limiting, with 0.5 dB technical headroom and measured recheck. Not an oversampled true-peak gain envelope or absolute analog guarantee. Wet mix below 100% can exceed sample ceiling; guard mode requires 100%.")
        }
        if(p.kind==DynamicsAudio.Kind.COMPRESSOR || p.kind==DynamicsAudio.Kind.DEESSER) {
            EffectValueControl("${p.kind.label} threshold",p.thresholdDb.toInt(),-80..0," decibels",enabled) { onChange(p.copy(thresholdDb=it.toDouble())) }
            EffectValueControl("${p.kind.label} ratio",p.ratio.toInt(),1..40,":1",enabled) { onChange(p.copy(ratio=it.toDouble())) }
            EffectValueControl("${p.kind.label} attack",p.attackMs.toInt(),0..200," ms",enabled) { onChange(p.copy(attackMs=it.toDouble())) }
            EffectValueControl("${p.kind.label} knee",p.kneeDb.toInt(),0..24," dB",enabled) { onChange(p.copy(kneeDb=it.toDouble())) }
        }
        if(p.kind==DynamicsAudio.Kind.COMPRESSOR) {
            DynamicsAudio.Detector.values().forEach { mode -> TextButton(enabled=enabled,onClick={onChange(p.copy(detector=mode))}) {Text((if(p.detector==mode) "Selected detector: " else "Detector: ")+DynamicsAudio.spoken(mode))} }
            if(p.detector==DynamicsAudio.Detector.RMS) EffectValueControl("Compressor RMS detector window",p.rmsWindowMs.toInt(),1..200," ms",enabled) {onChange(p.copy(rmsWindowMs=it.toDouble()))}
        }
        if(p.kind==DynamicsAudio.Kind.DEESSER) DynamicsAudio.DeessMode.values().forEach {mode ->TextButton(enabled=enabled,onClick={onChange(p.copy(deessMode=mode))}) {Text((if(p.deessMode==mode) "Selected mode: " else "Mode: ")+DynamicsAudio.spoken(mode))}}
        if(p.kind!=DynamicsAudio.Kind.SATURATION) EffectValueControl("${p.kind.label} release",p.releaseMs.toInt(),1..3000," ms",enabled) { onChange(p.copy(releaseMs=it.toDouble())) }
        if(p.kind==DynamicsAudio.Kind.COMPRESSOR) EffectValueControl("Compressor makeup gain",p.makeupDb.toInt(),-24..24," dB",enabled) { onChange(p.copy(makeupDb=it.toDouble())) }
        if(p.kind==DynamicsAudio.Kind.SATURATION) {
            TextButton(enabled=enabled,onClick={onChange(p.copy(oversampling=1))}) {Text(if(p.oversampling==1) "Selected oversampling: off" else "Oversampling: off")}
            TextButton(enabled=enabled,onClick={onChange(p.copy(oversampling=8))}) {Text(if(p.oversampling==8) "Selected oversampling: eight times" else "Oversampling: eight times")}
        }
        if(p.kind==DynamicsAudio.Kind.SATURATION) EffectValueControl("Saturation drive",p.driveDb.toInt(),0..30," dB",enabled) { onChange(p.copy(driveDb=it.toDouble())) }
        if(p.kind==DynamicsAudio.Kind.DEESSER) {
            Text("S and SH are starting ranges, not letter recognition. Choose a target, then tune frequency and maximum reduction by listening. Only the selected setting is applied; use different passes if both need different treatment.")
            TextButton(enabled=enabled,onClick={onChange(p.copy(frequencyHz=7500.0,maximumReductionDb=6.0))}) {Text("S target preset: 7500 Hz, maximum 6 decibels reduction")}
            TextButton(enabled=enabled,onClick={onChange(p.copy(frequencyHz=4000.0,maximumReductionDb=6.0))}) {Text("SH target preset: 4000 Hz, maximum 6 decibels reduction")}
            EffectValueControl("De-esser detector frequency",p.frequencyHz.toInt(),1000..16000," Hz (must fit file rate)",enabled) { onChange(p.copy(frequencyHz=it.toDouble())) }
            EffectValueControl("De-esser maximum reduction",p.maximumReductionDb.toInt(),0..40," dB",enabled) { onChange(p.copy(maximumReductionDb=it.toDouble())) }
        }
        if(p.kind==DynamicsAudio.Kind.LIMITER) {
            BypassControl("Enable measured true-peak guard",p.truePeakGuard,enabled) {onChange(p.copy(truePeakGuard=it,mix=if(it)1.0 else p.mix))}
            EffectValueControl("Limiter lookahead",p.lookaheadMs.toInt(),0..50," ms",enabled) {onChange(p.copy(lookaheadMs=it.toDouble()))}
            EffectValueControl("Limiter attack anticipation",p.attackMs.toInt(),0..200," ms",enabled) {onChange(p.copy(attackMs=it.toDouble()))}
        }
        if(p.kind==DynamicsAudio.Kind.LIMITER) EffectValueControl("Limiter ceiling",p.ceilingDb.toInt(),-24..0," decibels",enabled) { onChange(p.copy(ceilingDb=it.toDouble())) }
        EffectValueControl("${p.kind.label} wet mix",(p.mix*100).toInt(),0..100,"%",enabled) { onChange(p.copy(mix=it/100.0)) }
    }
}
