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
import java.util.UUID

/** Track panel: every detail of one track, each value editable and applied as it is typed. English only. */
@Composable
internal fun TrackPanelDialog(
    project: MultitrackProject, trackId: String, locked: Boolean, otherSelectedTracks: Set<String>,
    listening: Boolean, onListenToggle: () -> Unit, copied: TrackPanel.Settings?, onCopied: (TrackPanel.Settings) -> Unit,
    onUpdate: (MultitrackProject) -> Unit, onToggleLock: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit,
    onEffects: (OrderedAudioEffects) -> Unit, onFilters: () -> Unit, onEq: () -> Unit, onHearAlone: () -> Unit, onSelect: () -> Unit,
    say: (String) -> Unit, onDismiss: () -> Unit,
) {
    val track = project.tracks.firstOrNull { it.id == trackId }
    if (track == null) { LaunchedEffect(Unit) { say("That track no longer exists"); onDismiss() }; return }
    var gainText by remember(track.gainDb) { mutableStateOf(String.format(java.util.Locale.US, "%.1f", track.gainDb)) }
    var panText by remember(track.pan) { mutableStateOf(Math.round(track.pan * 100).toString()) }
    fun run(label: String, block: () -> MultitrackProject) {
        try { onUpdate(block()); say(label) } catch (e: Exception) { say(e.message ?: "Refused") }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Track panel: " + track.name) }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                TrackPanel.details(project, trackId, locked).forEach { line -> Text(line, modifier = Modifier.semantics { contentDescription = line }) }
                TextButton(onClick = { say(TrackPanel.summary(project, trackId, locked)) }) { Text("Spoken summary of this track") }
                Text("Volume and pan, applied as you type")
                OutlinedTextField(value = gainText, onValueChange = { gainText = it; it.trim().toDoubleOrNull()?.let { v -> if (v in -60.0..12.0 && v != track.gainDb) { onUpdate(TrackPanel.setGain(project, trackId, v)); say("Volume " + String.format(java.util.Locale.US, "%.1f", v) + " dB") } else if (v !in -60.0..12.0) say("Volume must be between minus 60 and 12 dB") } }, singleLine = true, label = { Text("Volume in dB, from minus 60 to 12") })
                OutlinedTextField(value = panText, onValueChange = { panText = it; it.trim().toDoubleOrNull()?.let { v -> if (v in -100.0..100.0 && Math.abs(v / 100.0 - track.pan) > 1e-9) { onUpdate(TrackPanel.setPan(project, trackId, v)); say("Pan " + TrackPanel.panText(v / 100.0)) } else if (v !in -100.0..100.0) say("Pan must be between minus 100 and 100") } }, singleLine = true, label = { Text("Pan in percent, minus 100 is left, 100 is right") })
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { run(if (track.muted) "Unmuted" else "Muted") { TrackPanel.edit(project, trackId) { it.copy(muted = !it.muted) } } }) { Text(if (track.muted) "Unmute track" else "Mute track") }
                    TextButton(onClick = { run(if (track.solo) "Solo off" else "Solo on") { TrackPanel.edit(project, trackId) { it.copy(solo = !it.solo) } } }) { Text(if (track.solo) "Solo off" else "Solo on") }
                    TextButton(onClick = onToggleLock) { Text(if (locked) "Unlock movement" else "Lock movement") }
                    TextButton(onClick = { run("Ripple " + TrackRipple.label(TrackRipple.cycle(project, trackId).tracks.first { it.id == trackId })) { TrackRipple.cycle(project, trackId) } }) { Text("Ripple: " + TrackRipple.label(track) + ". Press to change") }
                    TextButton(onClick = onSelect) { Text("Select this track") }
                }
                Text("Order and name")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { run("Moved up") { MultitrackEdits.reorderTrack(project, trackId, -1) } }) { Text("Move track up") }
                    TextButton(onClick = { run("Moved down") { MultitrackEdits.reorderTrack(project, trackId, 1) } }) { Text("Move track down") }
                    TextButton(onClick = onRename) { Text("Rename track") }
                }
                Text("Sound")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = onFilters) { Text("Track filters") }
                    TextButton(onClick = onEq) { Text("Track EQ") }
                    TextButton(onClick = onListenToggle, modifier = Modifier.semantics { contentDescription = if (listening) "Stop live listening to this track alone" else "Hear this track alone live, changes are heard while playing" }) { Text(if (listening) "Stop hearing track alone" else "Hear track alone live") }
                    TextButton(onClick = onHearAlone) { Text("Render track alone to a file") }
                }
                Text("Copy, duplicate, remove")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { onCopied(TrackPanel.settingsOf(project, trackId)); say("Track settings copied: volume, pan, mute, solo, EQ and filters") }) { Text("Copy track settings") }
                    TextButton(enabled = copied != null, onClick = { run("Settings pasted onto " + counted(otherSelectedTracks.size,"track")) { TrackPanel.paste(project, copied!!, otherSelectedTracks) } }) { Text("Paste settings onto selected tracks") }
                    TextButton(onClick = { run("Track duplicated with its clips and settings") { TrackPanel.duplicate(project, trackId, "t" + UUID.randomUUID().toString().replace("-", ""), { "c" + UUID.randomUUID().toString().replace("-", "") }) } }) { Text("Duplicate track") }
                    TextButton(onClick = onRemove) { Text("Remove track") }
                }
                if (otherSelectedTracks.isEmpty()) Text("To paste, select other tracks first, then open this panel.")
                SpeedPitchSection("Speed and pitch of the whole track, applied as you type", project.effects.tracks[trackId], track.clips.maxOfOrNull { it.position + it.frames } ?: 0L, project.rate, null, onSet = onEffects, say = say)
                Text("The track speed changes the rendered sound of the whole track. Clips and their positions stay as they are.")
            }
        })
}
