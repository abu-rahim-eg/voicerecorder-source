package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.fathi.voicerecorder.GapShortening
@Composable
internal fun GapStageControls(p:GapShortening.Parameters,enabled:Boolean,onChange:(GapShortening.Parameters)->Unit) {
 Column {
  Text("Runs after denoise/room, before repair and speech gate. Quiet peak blocks are not recognized speech: quiet words may be cut. Amount 0 preserves time; 100 applies requested shortening. Changes time positions: whole-chain/gap comparison has separate input/result timelines and no removed subtraction. Later breath/plosive intervals refer to shortened time; review them after every gap edit.")
  Text(GapShortening.describe(p))
  EffectValueControl("Chain quiet threshold",p.thresholdDb.toInt(),-100..0," dBFS",enabled) {onChange(p.copy(thresholdDb=it.toDouble()))}
  EffectValueControl("Chain minimum quiet gap",p.minimumMs,20..60000," ms",enabled) {onChange(p.copy(minimumMs=it))}
  EffectValueControl("Chain retained quiet gap",p.retainedMs,0..60000," ms, no greater than minimum",enabled) {onChange(p.copy(retainedMs=it))}
  EffectValueControl("Chain shortening amount",p.amount,0..100,"%",enabled) {onChange(p.copy(amount=it))}
  EffectValueControl("Chain gap edge fade",p.fadeMs,0..1000," ms",enabled) {onChange(p.copy(fadeMs=it))}
  TextButton(enabled=enabled,onClick={onChange(p.copy(thresholdDb=GapShortening.Parameters.GENTLE.thresholdDb))}) {Text("Minus 40 dB preset, also removes room tone")}
 }
}
