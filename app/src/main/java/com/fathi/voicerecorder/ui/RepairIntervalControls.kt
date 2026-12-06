package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.fathi.voicerecorder.IntervalRepair

@Composable
internal fun RepairIntervalControls(p:IntervalRepair.Parameters,enabled:Boolean,onChange:(IntervalRepair.Parameters)->Unit) {
 Column {
  Text("Choose interval by listening. Start/end must fit the file. Breath attenuation also lowers speech inside the selection. Plosive high-pass can thin voice. Edges crossfade; duration stays unchanged. Overlap with another enabled repair runs sequentially, not as independent original copies.")
  EffectValueControl("Repair interval start",p.startMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),0..Int.MAX_VALUE," ms",enabled) {onChange(p.copy(startMs=it.toLong()))}
  EffectValueControl("Repair interval end",p.endMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),1..Int.MAX_VALUE," ms",enabled) {onChange(p.copy(endMs=it.toLong()))}
  EffectValueControl("Repair interval edge fade",p.fadeMs,0..1000," ms",enabled) {onChange(p.copy(fadeMs=it))}
  EffectValueControl("Repair interval wet amount",p.amount,0..100,"%",enabled) {onChange(p.copy(amount=it))}
  if(p.mode==IntervalRepair.Mode.BREATH)EffectValueControl("Breath interval reduction",p.reductionDb,-120..0," dB",enabled) {onChange(p.copy(reductionDb=it))}
  else EffectValueControl("Plosive interval high pass",p.cutoffHz,20..1000," Hz",enabled) {onChange(p.copy(cutoffHz=it))}
 }
}
