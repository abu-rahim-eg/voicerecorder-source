package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fathi.voicerecorder.*

/** Speed and pitch fields with a Link switch. Values are applied as they are typed. */
@Composable
internal fun SpeedPitchSection(
    title: String, effects: OrderedAudioEffects?, frames: Long, rate: Int, blockedReason: String?,
    onSet: (OrderedAudioEffects) -> Unit, say: (String) -> Unit, extra: (@Composable () -> Unit)? = null,
) {
    val state = TempoPitchEdit.get(effects)
    var speedText by remember(state.speedPercent) { mutableStateOf(state.speedPercent.toString()) }
    var pitchText by remember(state.pitchQuarters) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", state.pitchSemitones)) }
    fun apply(s: TempoPitchEdit.State) {
        if (blockedReason != null && s.speedPercent != 100) { say(blockedReason); return }
        try { onSet(TempoPitchEdit.set(effects, s)); say(TempoPitchEdit.describe(s, frames, rate)) } catch (e: Exception) { say(e.message ?: "Refused") }
    }
    Text(title)
    Text(TempoPitchEdit.describe(state, frames, rate))
    OutlinedTextField(value = speedText, onValueChange = { speedText = it; it.trim().toIntOrNull()?.let { v -> if (v in 50..200 && v != state.speedPercent) apply(state.copy(speedPercent = v)) else if (v !in 50..200) say("Speed must be between 50 and 200 percent") } }, singleLine = true, label = { Text("Speed in percent, 50 to 200") })
    if (!state.linked) OutlinedTextField(value = pitchText, onValueChange = { pitchText = it; it.trim().toDoubleOrNull()?.let { v -> try { val q = TempoPitchEdit.semitonesToQuarters(v); if (q != state.pitchQuarters) apply(state.copy(pitchQuarters = q)) } catch (e: Exception) { say(e.message ?: "Refused") } } }, singleLine = true, label = { Text("Pitch in semitones, minus 12 to 12, quarter steps") })
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(onClick = { apply(state.copy(linked = !state.linked, pitchQuarters = 0)) }, modifier = Modifier.semantics { contentDescription = if (state.linked) "Speed and pitch are linked like tape. Press to separate them" else "Speed and pitch are separate. Press to link them like tape" }) { Text(if (state.linked) "Unlink speed and pitch" else "Link speed and pitch like tape") }
        TextButton(onClick = { apply(TempoPitchEdit.State()); speedText = "100"; pitchText = "0.00" }) { Text("Reset speed and pitch") }
    }
    extra?.invoke()
}
