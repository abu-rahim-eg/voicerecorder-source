package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

/** Clip panel: one place for everything about one selected clip. Moves go through the host's existing movement code
 * (ripple, snap, locks, undo). English only, every control labelled. The clip is already the selection when this opens,
 * so the Edit menu commands it offers act on this clip. */
@Composable
internal fun ClipPanelDialog(
    project: MultitrackProject, clipId: String, loopOn: Boolean, cursor: () -> Long,
    moveSizeFrames: Long,
    onMove: (Long) -> Long?, onCommand: (MultitrackCommands.Cmd) -> Unit, onEdges: () -> Unit,
    onEffects: (OrderedAudioEffects) -> Unit, onMoveLater: (List<String>, Long) -> Boolean, onGain: (Double) -> Unit, onFades: (Long, Long, ClipFades.Curve) -> Unit, onMute: () -> Unit, onTransfer: (String, Boolean) -> Unit,
    onEq: () -> Unit, onFilters: () -> Unit, onRemoveDecisions: () -> Unit, onHearAlone: () -> Unit,
    say: (String) -> Unit, onDismiss: () -> Unit,
) {
    val found = try { ClipMoves.find(project, clipId) } catch (e: Exception) { null }
    if (found == null) { LaunchedEffect(Unit) { say("That clip no longer exists"); onDismiss() }; return }
    val (track, clip) = found
    var startMs by remember(clip.position) { mutableStateOf(Math.round(clip.position * 1000.0 / project.rate)) }
    fun go(delta: Long) {
        if (delta == 0L) { say("Already there. Start " + SpokenTime.position(clip.position, project.rate)); return }
        val start = onMove(delta)
        if (start != null) say(ClipMoves.describeMove(delta, start, project.rate))
    }
    fun amount(sign: Int) { go(sign * moveSizeFrames) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Clip panel: " + SpokenRefs.clip(project, clipId)) }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(ClipMoves.describe(project, clipId))
                Text("Clip properties")
                ClipMoves.properties(project, clipId).forEach { line -> Text(line, modifier = Modifier.semantics { contentDescription = line }) }
                TextButton(onClick = { say(ClipMoves.properties(project, clipId).joinToString(". ")) }) { Text("Read all clip properties") }
                TextButton(onClick = { say(ClipMoves.describe(project, clipId)) }) { Text("Spoken report for this clip") }
                Text("Move")
                Text("Size: " + SpokenTime.position(moveSizeFrames, project.rate) + ", the same size the movement bar uses. Change it there and it changes here too.")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { amount(-1) }, modifier = Modifier.semantics { contentDescription = "Move earlier by " + SpokenTime.position(moveSizeFrames, project.rate) }) { Text("Move earlier by " + SpokenTime.position(moveSizeFrames, project.rate)) }
                    TextButton(onClick = { amount(1) }, modifier = Modifier.semantics { contentDescription = "Move later by " + SpokenTime.position(moveSizeFrames, project.rate) }) { Text("Move later by " + SpokenTime.position(moveSizeFrames, project.rate)) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { go(-Math.round(clip.frames * 5.0 / 100.0)) }) { Text("Move earlier by 5 percent of the clip") }
                    TextButton(onClick = { go(Math.round(clip.frames * 5.0 / 100.0)) }) { Text("Move later by 5 percent of the clip") }
                    TextButton(onClick = { go(-Math.round(clip.frames * 25.0 / 100.0)) }) { Text("Move earlier by 25 percent of the clip") }
                    TextButton(onClick = { go(Math.round(clip.frames * 25.0 / 100.0)) }) { Text("Move later by 25 percent of the clip") }
                }
                HundredthsField("Start on the track", startMs, { v -> if (v < 0L) "A start cannot be negative." else null }, { startMs = it }, say)
                TextButton(onClick = { go(TrimPlan.msToFrames(startMs, project.rate) - clip.position) }) { Text("Set start") }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { go(cursor() - clip.position) }) { Text("Move to cursor") }
                    TextButton(onClick = { go(ClipMoves.afterPreviousStart(project, clipId) - clip.position) }) { Text("Place after previous clip") }
                    TextButton(onClick = { go(-clip.position) }) { Text("Place at start of project") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { go(ClipMoves.endAtCursorDelta(clip, cursor())) }) { Text("Place before cursor, end at cursor") }
                    TextButton(onClick = { go(ClipMoves.toProjectEndDelta(project, clip)) }) { Text("Place at end of project") }
                    TextButton(onClick = { val d = ClipMoves.beforeNextDelta(project, clipId); if (d == null) say("There is no next clip on this track") else go(d) }) { Text("Place before next clip") }
                    TextButton(onClick = { val d = ClipMoves.afterNextDelta(project, clipId); if (d == null) say("There is no next clip on this track") else go(d) }) { Text("Place after next clip") }
                }
                Text("Listen while you edit")
                TextButton(onClick = { onCommand(MultitrackCommands.Cmd.LOOP_CLIP) }, modifier = Modifier.semantics { contentDescription = "Loop this clip while editing, now " + (if (loopOn) "on" else "off") }) { Text("Loop this clip while editing: " + (if (loopOn) "on" else "off")) }
                Text("Edges and level")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = onEdges) { Text("Edit clip edges") }
                    TextButton(onClick = { onGain(maxOf(-60.0, clip.gainDb - 1.0)) }, modifier = Modifier.semantics { contentDescription = "Clip gain down one decibel, now " + SpokenLevel.halfLevel(clip.gainDb) }) { Text("Gain minus 1 decibel") }
                    TextButton(onClick = { onGain(minOf(12.0, clip.gainDb + 1.0)) }, modifier = Modifier.semantics { contentDescription = "Clip gain up one decibel, now " + SpokenLevel.halfLevel(clip.gainDb) }) { Text("Gain plus 1 decibel") }
                    TextButton(onClick = onMute) { Text(if (clip.muted) "Unmute clip" else "Mute clip") }
                }
                SpeedPitchSection("Speed and pitch, applied as you type", project.effects.clips[clipId], clip.frames, project.rate,
                    null,
                    onSet = onEffects, say = say) {
                    TextButton(onClick = {
                        val later = track.clips.filter { it.id != clipId && it.position > clip.position }.sortedBy { it.position }
                        if (later.isEmpty()) say("There are no later clips on this track") else {
                            val st = TempoPitchEdit.get(project.effects.clips[clipId])
                            val delta = TempoPitchEdit.roomDelta(clip.position, TempoPitchEdit.renderedFrames(clip.frames, st.speedPercent), later.first().position)
                            if (delta == 0L) say("Later clips already fit the new length") else if (onMoveLater(later.map { it.id }, delta)) say("Later clips moved by " + SpokenTime.position(delta, project.rate))
                        }
                    }) { Text("Make room: shift later clips by the length change") }
                }
                Text("Fades, applied as you type")
                var fadeInMs by remember(clip.fadeInFrames) { mutableStateOf(Math.round(clip.fadeInFrames * 1000.0 / project.rate)) }
                var fadeOutMs by remember(clip.fadeOutFrames) { mutableStateOf(Math.round(clip.fadeOutFrames * 1000.0 / project.rate)) }
                fun commitFades(a: Long, b: Long) {
                    val fi = TrimPlan.msToFrames(a, project.rate); val fo = TrimPlan.msToFrames(b, project.rate)
                    if (fi < 0 || fo < 0) return
                    if (fi + fo > clip.frames) { say("Fades together are longer than the clip"); return }
                    if (fi != clip.fadeInFrames || fo != clip.fadeOutFrames) { onFades(fi, fo, clip.fadeCurve); say("Fade in " + SpokenTime.length(a) + ", fade out " + SpokenTime.length(b)) }
                }
                HundredthsField("Fade in", fadeInMs, { v -> when { v < 0L -> "A fade cannot be negative."; TrimPlan.msToFrames(v, project.rate) + TrimPlan.msToFrames(fadeOutMs, project.rate) > clip.frames -> "Fades together are longer than the clip."; else -> null } }, { fadeInMs = it; commitFades(it, fadeOutMs) }, say)
                HundredthsField("Fade out", fadeOutMs, { v -> when { v < 0L -> "A fade cannot be negative."; TrimPlan.msToFrames(fadeInMs, project.rate) + TrimPlan.msToFrames(v, project.rate) > clip.frames -> "Fades together are longer than the clip."; else -> null } }, { fadeOutMs = it; commitFades(fadeInMs, it) }, say)
                TextButton(onClick = { val c = if (clip.fadeCurve == ClipFades.Curve.LINEAR) ClipFades.Curve.EQUAL_POWER else ClipFades.Curve.LINEAR; onFades(clip.fadeInFrames, clip.fadeOutFrames, c); say("Fade curve " + c.name.lowercase().replace('_', ' ')) }, modifier = Modifier.semantics { contentDescription = "Fade curve, now " + clip.fadeCurve.name.lowercase().replace('_', ' ') + ", press to switch" }) { Text("Switch fade curve") }
                Text("Edit")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { onCommand(MultitrackCommands.Cmd.SPLIT) }) { Text("Split at cursor") }
                    TextButton(onClick = { onCommand(MultitrackCommands.Cmd.DELETE_RIPPLE) }) { Text("Delete and close the gap") }
                    TextButton(onClick = { onCommand(MultitrackCommands.Cmd.COPY) }) { Text("Copy") }
                    TextButton(onClick = { onCommand(MultitrackCommands.Cmd.CUT) }) { Text("Cut") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = onEq) { Text("Clip EQ") }
                    TextButton(onClick = onFilters) { Text("Clip filter list") }
                    TextButton(onClick = onHearAlone) { Text("Hear clip alone") }
                    TextButton(onClick = onRemoveDecisions) { Text("Remove clip decisions") }
                }
                val others = project.tracks.filter { it.id != track.id }
                if (others.isNotEmpty()) {
                    Text("Move to another track, keeping the start time:")
                    for (t in others) {
                        TextButton(onClick = { onTransfer(t.id, false) }, modifier = Modifier.semantics { contentDescription = "Move clip to track " + t.name + ", keep the start time" }) { Text("Move to track: " + t.name) }
                        TextButton(onClick = { onTransfer(t.id, true) }, modifier = Modifier.semantics { contentDescription = "Move clip to track " + t.name + ", start at the cursor" }) { Text("Move to track: " + t.name + ", start at the cursor") }
                    }
                }
            }
        })
}
