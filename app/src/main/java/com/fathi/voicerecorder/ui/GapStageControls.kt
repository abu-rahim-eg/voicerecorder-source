package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.fathi.voicerecorder.GapShortening
import com.fathi.voicerecorder.SpokenTime
@Composable
internal fun GapStageControls(p:GapShortening.Parameters,enabled:Boolean,onChange:(GapShortening.Parameters)->Unit) {
 val view=androidx.compose.ui.platform.LocalView.current
 Column {
  Text("Runs after denoise/room, before repair and speech gate. Quiet peak blocks are not recognized speech: quiet words may be cut. Amount 0 preserves time; 100 applies requested shortening. Changes time positions: whole-chain/gap comparison has separate input/result timelines and no removed subtraction. Later breath/plosive intervals refer to shortened time; review them after every gap edit.")
  Text(GapShortening.describe(p))
  EffectValueControl("Chain quiet threshold",p.thresholdDb.toInt(),-100..0," decibels",enabled) {onChange(p.copy(thresholdDb=it.toDouble()))}
  HundredthsField("Chain minimum quiet gap",p.minimumMs.toLong(),{v->when{v<20L->"The shortest quiet gap is two hundredths.";v>60000L->"The longest quiet gap is sixty seconds.";v<p.retainedMs->"The minimum cannot be shorter than the retained gap, "+SpokenTime.length(p.retainedMs.toLong())+".";else->null}},{onChange(p.copy(minimumMs=it.toInt()))},{view.announceForAccessibility(it)})
  HundredthsField("Chain retained quiet gap",p.retainedMs.toLong(),{v->when{v<0L->"A retained gap cannot be negative.";v>60000L->"The longest retained gap is sixty seconds.";v>p.minimumMs->"The retained gap cannot be longer than the minimum gap, "+SpokenTime.length(p.minimumMs.toLong())+".";else->null}},{onChange(p.copy(retainedMs=it.toInt()))},{view.announceForAccessibility(it)})
  EffectValueControl("Chain shortening amount",p.amount,0..100,"%",enabled) {onChange(p.copy(amount=it))}
  HundredthsField("Chain gap edge fade",p.fadeMs.toLong(),{v->when{v<0L->"A fade cannot be negative.";v>1000L->"The longest fade is one second.";else->null}},{onChange(p.copy(fadeMs=it.toInt()))},{view.announceForAccessibility(it)})
  TextButton(enabled=enabled,onClick={onChange(p.copy(thresholdDb=GapShortening.Parameters.GENTLE.thresholdDb))}) {Text("Minus 40 dB preset, also removes room tone")}
 }
}
