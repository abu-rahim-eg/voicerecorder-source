package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.fathi.voicerecorder.MicGate
import com.fathi.voicerecorder.Settings

@Composable
internal fun MicGateControls(settings:Settings) {
 var p by remember {mutableStateOf(settings.micGate)}
 fun update(next:MicGate.Parameters) {settings.micGate=next;p=next}
 Column {
  Text("Microphone noise gate. Off by default. Settings take effect on the next recording, not an active one. Reduces quiet microphone input before mixing with system audio, without deleting time. May clip quiet words, breaths or word beginnings. No speech recognition or automatic record start/stop. WAV, MP3 and FLAC PCM paths only; enabled gate refuses direct AAC/AMR/Opus rather than silently ignoring it. System-only capture has no microphone to gate. Recording EQ follows the mix.")
  BypassControl("Enable microphone noise gate",p.enabled) {update(p.copy(enabled=it))}
  BypassControl("Bypass microphone noise gate",p.bypass) {update(p.copy(bypass=it))}
  EffectValueControl("Microphone gate opening threshold",p.thresholdDb,-100..0," decibels",true) {update(p.copy(thresholdDb=it))}
  EffectValueControl("Microphone gate closing hysteresis",p.hysteresisDb,0..30," dB below opening threshold",true) {update(p.copy(hysteresisDb=it))}
  EffectValueControl("Microphone gate attack",p.attackMs,0..500," ms",true) {update(p.copy(attackMs=it))}
  EffectValueControl("Microphone gate hold",p.holdMs,0..5000," ms",true) {update(p.copy(holdMs=it))}
  EffectValueControl("Microphone gate release",p.releaseMs,1..5000," ms",true) {update(p.copy(releaseMs=it))}
  EffectValueControl("Microphone gate closed attenuation",p.attenuationDb,-120..0," dB",true) {update(p.copy(attenuationDb=it))}
  EffectValueControl("Microphone gate amount",p.amount,0..100,"%",true) {update(p.copy(amount=it))}
  TextButton(onClick={update(MicGate.Parameters())}) {Text("Reset microphone gate, disabled")}
 }
}
