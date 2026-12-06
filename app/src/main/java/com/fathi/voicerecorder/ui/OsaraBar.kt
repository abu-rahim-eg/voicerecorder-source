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

/** Track navigation and time selection edges. Each action speaks the result in one line. */
@Composable
internal fun TrackNavAndRegionBar(
    project: MultitrackProject, selection: MultitrackEdits.Selection, stepFrames: Long, enabled: Boolean,
    onSelectTrack: (String) -> Unit, onRegion: (Long, Long) -> String, say: (String) -> Unit,
) {
    fun go(dir: Int) {
        val t = ClipMoves.neighborTrack(project, selection, dir)
        if (t == null) say(if (project.tracks.isEmpty()) "No tracks" else if (dir > 0) "Last track. " + ClipMoves.trackLine(project.tracks.last()) else "First track. " + ClipMoves.trackLine(project.tracks.first()))
        else { onSelectTrack(t.id); say(ClipMoves.trackLine(t)) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(enabled = enabled, onClick = { go(-1) }, modifier = Modifier.semantics { contentDescription = "Previous track, speaks name, volume, pan, mute and solo" }) { Text("Previous track") }
        TextButton(enabled = enabled, onClick = { go(1) }, modifier = Modifier.semantics { contentDescription = "Next track, speaks name, volume, pan, mute and solo" }) { Text("Next track") }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(enabled = enabled, onClick = { say(onRegion(-stepFrames, 0)) }, modifier = Modifier.semantics { contentDescription = "Extend time selection earlier at its start by the step" }) { Text("Selection start earlier") }
        TextButton(enabled = enabled, onClick = { say(onRegion(stepFrames, 0)) }, modifier = Modifier.semantics { contentDescription = "Shrink time selection from its start by the step" }) { Text("Selection start later") }
        TextButton(enabled = enabled, onClick = { say(onRegion(0, stepFrames)) }, modifier = Modifier.semantics { contentDescription = "Extend time selection later at its end by the step" }) { Text("Selection end later") }
        TextButton(enabled = enabled, onClick = { say(onRegion(0, -stepFrames)) }, modifier = Modifier.semantics { contentDescription = "Shrink time selection from its end by the step" }) { Text("Selection end earlier") }
    }
}

/** Cursor buttons for one track, shown only when a clip is selected, and hidden at the first or last clip. */
@Composable
internal fun ClipCursorButtons(
    project: MultitrackProject, track: MultitrackProject.Track, selection: MultitrackEdits.Selection, cursor: Long, enabled: Boolean,
    onCursor: (Long) -> Unit, say: (String) -> Unit,
) {
    if (selection.clips.isEmpty()) return
    val next = ClipMoves.nextClipStart(track, cursor)
    val prev = ClipMoves.prevClipStart(track, cursor)
    if (next == null && prev == null) return
    fun at(f: Long) = String.format(java.util.Locale.US, "%.3f", f.toDouble() / project.rate)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        if (prev != null) TextButton(enabled = enabled, onClick = { onCursor(prev); say("Cursor at " + at(prev) + " seconds, start of the previous clip") }, modifier = Modifier.semantics { contentDescription = "Move cursor to previous clip on " + track.name }) { Text("Move cursor to previous clip") }
        if (next != null) TextButton(enabled = enabled, onClick = { onCursor(next); say("Cursor at " + at(next) + " seconds, start of the next clip") }, modifier = Modifier.semantics { contentDescription = "Move cursor to next clip on " + track.name }) { Text("Move cursor to next clip") }
    }
}
