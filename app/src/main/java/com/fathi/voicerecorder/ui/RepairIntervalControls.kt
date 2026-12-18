package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.fathi.voicerecorder.IntervalRepair
import com.fathi.voicerecorder.SpokenTime

@Composable
internal fun RepairIntervalControls(p:IntervalRepair.Parameters,enabled:Boolean,onChange:(IntervalRepair.Parameters)->Unit) {
 val view=androidx.compose.ui.platform.LocalView.current
 Column {
  Text("Choose interval by listening. Start/end must fit the file. Breath attenuation also lowers speech inside the selection. Plosive high-pass can thin voice. Edges crossfade; duration stays unchanged. Overlap with another enabled repair runs sequentially, not as independent original copies.")
  HundredthsField("Repair interval start",p.startMs,{v->when{v<0L->"A start cannot be negative.";v>=p.endMs->"The start must come before the end, "+SpokenTime.positionFromMilliseconds(p.endMs)+".";else->null}},{onChange(p.copy(startMs=it))},{view.announceForAccessibility(it)})
  HundredthsField("Repair interval end",p.endMs,{v->when{v<=p.startMs->"The end must come after the start, "+SpokenTime.positionFromMilliseconds(p.startMs)+".";else->null}},{onChange(p.copy(endMs=it))},{view.announceForAccessibility(it)})
  HundredthsField("Repair interval edge fade",p.fadeMs.toLong(),{v->when{v<0L->"A fade cannot be negative.";v>1000L->"The longest fade is one second.";else->null}},{onChange(p.copy(fadeMs=it.toInt()))},{view.announceForAccessibility(it)})
  EffectValueControl("Repair interval wet amount",p.amount,0..100,"%",enabled) {onChange(p.copy(amount=it))}
  if(p.mode==IntervalRepair.Mode.BREATH)EffectValueControl("Breath interval reduction",p.reductionDb,-120..0," dB",enabled) {onChange(p.copy(reductionDb=it))}
  else EffectValueControl("Plosive interval high pass",p.cutoffHz,20..1000," Hz",enabled) {onChange(p.copy(cutoffHz=it))}
 }
}
