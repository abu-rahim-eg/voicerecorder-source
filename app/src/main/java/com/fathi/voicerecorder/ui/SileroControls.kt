package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import com.fathi.voicerecorder.SileroAudio
import androidx.compose.runtime.Composable

@Composable
internal fun SileroControls(p: SileroAudio.Parameters,enabled: Boolean,onChange: (SileroAudio.Parameters)->Unit) {
 Column {
  Text("Silero speech gate keeps timeline unchanged. Detection can miss quiet speech. Review result and difference. Runs at 8 kilohertz or 16 kilohertz: a working copy is converted there and back to the file rate, and stereo keeps each channel separate, never averaged; decisions have 32 ms resolution. No shortening, no speech isolation guarantee.")
  EffectValueControl("Silero start threshold",(p.threshold*100).toInt(),0..100,"%",enabled) {onChange(p.copy(threshold=it/100f))}
  EffectValueControl("Silero release threshold",(p.releaseThreshold*100).toInt(),0..100,"% (must not exceed start)",enabled) {onChange(p.copy(releaseThreshold=it/100f))}
  EffectValueControl("Minimum detected speech",p.minimumSpeechMs,0..10000," ms",enabled) {onChange(p.copy(minimumSpeechMs=it))}
  EffectValueControl("Minimum detected silence",p.minimumSilenceMs,0..10000," ms",enabled) {onChange(p.copy(minimumSilenceMs=it))}
  EffectValueControl("Speech padding each side",p.paddingMs,0..2000," ms",enabled) {onChange(p.copy(paddingMs=it))}
  EffectValueControl("Nonspeech attenuation",p.attenuationDb.toInt(),-100..0," dB",enabled) {onChange(p.copy(attenuationDb=it.toDouble()))}
  EffectValueControl("Silero gate open attack",p.attackMs,0..500," ms",enabled) {onChange(p.copy(attackMs=it))}
  EffectValueControl("Silero gate close release",p.releaseMs,0..2000," ms",enabled) {onChange(p.copy(releaseMs=it))}
  EffectValueControl("Silero wet mix",p.mix,0..100,"%",enabled) {onChange(p.copy(mix=it))}
 }
}
