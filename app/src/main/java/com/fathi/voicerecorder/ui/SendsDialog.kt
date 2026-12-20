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
import java.util.Locale

/** Sends and buses: pick one track, send it to other tracks at a level. A track that receives a send is a bus. English only, every control labelled. */
@Composable
internal fun SendsDialog(project:MultitrackProject,selection:MultitrackEdits.Selection,onUpdate:(MultitrackProject)->Unit,say:(String)->Unit,onDismiss:()->Unit) {
    var level by remember { mutableStateOf("0") }
    var chosen by remember { mutableStateOf<String?>(null) }
    fun nm(id: String) = project.tracks.firstOrNull { it.id == id }?.name ?: id
    fun run(done: String, action: () -> MultitrackProject) { try { onUpdate(action()); say(done) } catch (e: Exception) { say(e.message ?: "Refused") } }
    val from = selection.tracks.singleOrNull()?.takeIf { id -> project.tracks.any { it.id == id } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Sends and buses") }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            Text("Any track can be a bus: send other tracks to it, then give it its own volume, pan and EQ. Sends are taken after the sending track's volume, pan and EQ. A bus cannot send to another bus. Up to 16 buses. Unsaved until you save the project.")
            Text(TrackSends.summary(project))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { say(TrackSends.summary(project)) }) { Text("Spoken summary of all buses") }
            }
            if (from == null) {
                Text("Select exactly one track in the multitrack window, then reopen this window to edit its sends.")
            } else {
                Text("Selected track: " + nm(from))
                Text(TrackSends.describe(project, from))
                OutlinedTextField(value = level, onValueChange = { level = it }, singleLine = true, label = { Text("Send level in dB, minus 60 to 12, default 0") })
                val sender = project.tracks.first { it.id == from }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { run(if (sender.toMaster) "Selected track no longer plays to the master, only to its buses" else "Selected track plays to the master again") { TrackSends.setToMaster(project, from, !sender.toMaster) } },
                        modifier = Modifier.semantics { contentDescription = "Also play to master, currently " + if (sender.toMaster) "on" else "off" }) { Text(if (sender.toMaster) "Also play to master: on" else "Also play to master: off") }
                    TextButton(onClick = { say(TrackSends.describe(project, from)) }) { Text("Spoken report for selected track") }
                }
                val destinations = TrackSends.validDestinations(project, from)
                Text("Choose the destination for " + nm(from) + ". Only tracks that can receive are listed (" + destinations.size + "):")
                if (destinations.isEmpty()) Text(TrackSends.whyNoDestinations(project, from))
                val pick = chosen?.takeIf { id -> destinations.any { it.id == id } }
                for (t in destinations) {
                    FilterChip(selected = pick == t.id, onClick = { chosen = t.id; say("Destination " + t.name + " chosen") }, label = { Text("Destination: " + t.name + if (t.id in TrackSends.busIds(project)) " (already a bus)" else "") },
                        modifier = Modifier.semantics { contentDescription = "Choose destination " + t.name + if (pick == t.id) ", chosen" else "" })
                }
                Text(if (pick == null) "No destination chosen yet" else "Chosen destination: " + nm(pick))
                TextButton(enabled = pick != null, onClick = {
                    val db = level.trim().toDoubleOrNull()
                    if (db == null) say("Type a number for the send level") else if (pick != null) run("Send added from " + nm(from) + " to " + nm(pick) + " at " + com.fathi.voicerecorder.SpokenLevel.db(db, "decibels")) { TrackSends.addSend(project, from, pick, db).also { chosen = null } }
                }) { Text("Add send to chosen destination") }
                for (s in sender.sends) {
                    Text(nm(s.targetId) + " at " + com.fathi.voicerecorder.SpokenLevel.db(s.levelDb, "dB"), modifier = Modifier.valueActions("Send to " + nm(s.targetId), s.levelDb, ValueSpec(TrackSends.MIN_DB, TrackSends.MAX_DB, 1.0, 6.0, 0.0, false) { com.fathi.voicerecorder.SpokenLevel.db(it, "dB") },
                        extra = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction("Remove send to " + nm(s.targetId)) { run("Send to " + nm(s.targetId) + " removed") { TrackSends.removeSend(project, from, s.targetId) }; true }),
                        onSet = { v -> run("Send to " + nm(s.targetId) + " now " + com.fathi.voicerecorder.SpokenLevel.db(v, "decibels")) { TrackSends.setLevel(project, from, s.targetId, v) } }))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = s.levelDb < TrackSends.MAX_DB, onClick = { val v = minOf(TrackSends.MAX_DB, s.levelDb + 1.0); run("Send to " + nm(s.targetId) + " now " + com.fathi.voicerecorder.SpokenLevel.db(v, "decibels")) { TrackSends.setLevel(project, from, s.targetId, v) } },
                            modifier = Modifier.semantics { contentDescription = "Louder send to " + nm(s.targetId) }) { Text("Louder") }
                        TextButton(enabled = s.levelDb > TrackSends.MIN_DB, onClick = { val v = maxOf(TrackSends.MIN_DB, s.levelDb - 1.0); run("Send to " + nm(s.targetId) + " now " + com.fathi.voicerecorder.SpokenLevel.db(v, "decibels")) { TrackSends.setLevel(project, from, s.targetId, v) } },
                            modifier = Modifier.semantics { contentDescription = "Quieter send to " + nm(s.targetId) }) { Text("Quieter") }
                        TextButton(onClick = {
                            val db = level.trim().toDoubleOrNull()
                            if (db == null) say("Type a number for the send level") else run("Send to " + nm(s.targetId) + " set to " + com.fathi.voicerecorder.SpokenLevel.db(db, "decibels")) { TrackSends.setLevel(project, from, s.targetId, db) }
                        }, modifier = Modifier.semantics { contentDescription = "Set the send to " + nm(s.targetId) + " to the typed level" }) { Text("Set typed level") }
                        TextButton(onClick = { run("Send to " + nm(s.targetId) + " removed") { TrackSends.removeSend(project, from, s.targetId) } },
                            modifier = Modifier.semantics { contentDescription = "Remove send to " + nm(s.targetId) }) { Text("Remove send") }
                    }
                }
            }
        }
    })
}
