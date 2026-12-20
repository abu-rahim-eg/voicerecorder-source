package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Render window. Choices are remembered only when "Remember my settings" is on. The final file is written straight into the Render folder. */
@Composable
internal fun RenderWindow(project:MultitrackProject,opener:MultitrackSourceAccess.Opener,onDone:(String)->Unit,onDismiss:()->Unit) {
    val context = LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    val store = remember { RenderOptions.store(context) }
    var rememberOn by remember { mutableStateOf(store.remember()) }
    var choice by remember { mutableStateOf(store.load()) }
    var name by remember { mutableStateOf(RenderOptions.defaultName(project.name)) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    fun say(t: String) { message = t; view.announceForAccessibility(t) }
    fun change(c: RenderOptions.Choice) { choice = RenderOptions.normalized(c) }
    val folder = store.folder()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Render") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Renders the whole project to one new file. Track and master filters you added are included. The hear-with-filter checkbox does not change it. A new file is always made; nothing is replaced.")
                Text("Folder: " + folder.absolutePath + (if (store.isDefaultFolder()) " (default)" else "") + ". Change it in Settings, Render. The file is written straight there.")
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, enabled = !busy, label = { Text("File name, without extension") })
                TextButton(enabled = !busy, onClick = { change(choice.copy(format = RenderOptions.nextFormat(choice.format), quality = 0)); say("Format " + choice.format.label) }) { Text("Format: " + choice.format.label) }
                TextButton(enabled = !busy, onClick = { change(choice.copy(rate = RenderOptions.nextRate(choice.rate))); say("Sample rate " + RenderOptions.rateLabel(choice.rate)) }) { Text("Sample rate: " + RenderOptions.rateLabel(choice.rate)) }
                if (RenderOptions.qualities(choice.format).isNotEmpty())
                    TextButton(enabled = !busy, onClick = { change(choice.copy(quality = RenderOptions.nextQuality(choice.format, choice.quality))); say(RenderOptions.qualityLabel(choice.format, choice.quality)) }) { Text("Quality: " + RenderOptions.qualityLabel(choice.format, choice.quality)) }
                if (choice.format != FrozenFileExport.Format.WAV) Text("This format converts from the float mix. WAV 16 and 24 are not dithered. Lossy formats lose detail.")
                Row(Modifier.fillMaxWidth().toggleable(value = rememberOn, role = Role.Checkbox, enabled = !busy, onValueChange = { rememberOn = it; store.setRemember(it); if (it) store.save(choice) })) {
                    Checkbox(checked = rememberOn, onCheckedChange = null); Text("Remember my settings")
                }
                TextButton(enabled = !busy, onClick = { store.resetChoices(); choice = RenderOptions.Choice(); name = RenderOptions.defaultName(project.name); say("Render settings reset to defaults") }) { Text("Reset these settings to defaults") }
                message?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val c = RenderOptions.normalized(choice); store.save(c)
                busy = true; say("Rendering")
                job = scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            val root = context.cacheDir
                            check(RenderOptions.validateFolder(folder) == null) { "Render folder is not valid. Change it in Settings, Render." }
                            check(folder.isDirectory || folder.mkdirs()) { "The Render folder could not be created: " + folder.absolutePath }
                            val ext = c.format.extension
                            val out = RenderOptions.target(folder, name, ext)
                            val mix = File(root, "render_" + UUID.randomUUID() + ".wav")
                            var done = false
                            try {
                                val (mixFrom, mixTo) = project.mixPair
                                val report = MultitrackEffectsRender.render(context, project, mix, opener, startFrame = mixFrom, endFrame = mixTo) { !isActive }
                                ensureActive()
                                FrozenFileExport.renderAtRate(mix, out, c.format, c.quality, root, c.rate) { !isActive }
                                done = true
                                val range = if (mixFrom > 0L || mixTo < project.durationFrames)
                                    " From " + com.fathi.voicerecorder.ClockFields.speak(mixFrom * 1000 / project.rate) +
                                        " to " + com.fathi.voicerecorder.ClockFields.speak(mixTo * 1000 / project.rate) + "." else ""
                                RenderOptions.summary(c, folder, out) + range + " Peak " + com.fathi.voicerecorder.SpokenLevel.peak(report.samplePeak) + ", " + com.fathi.voicerecorder.SpokenFormat.overrange(report.overrangeSamples) + "."
                            } finally { mix.delete(); if (!done) out.delete() }
                        }
                        say(result); onDone(result); busy = false; onDismiss()
                    } catch (e: CancellationException) { say("Render cancelled. No file kept."); busy = false; throw e }
                    catch (e: Exception) { AppLog.error("Render failed", e); say("Render failed. " + (e.message ?: "No reason was given.")); busy = false }
                }
            }) { Text("Render") }
        },
        dismissButton = { TextButton(onClick = { if (busy) job?.cancel() else onDismiss() }) { Text(if (busy) "Cancel render" else "Close") } }
    )
}

/** Settings, Render: the folder and the remember switch. */
@Composable
internal fun RenderSettingsSection() {
    val ctx = LocalContext.current
    val store = remember { RenderOptions.store(ctx) }
    var rev by remember { mutableStateOf(0) }
    var path by remember { mutableStateOf(store.folder().path) }
    var issue by remember { mutableStateOf<String?>(null) }
    Column {
        rev.let {}
        Text("Render window settings. Renders are written straight into the Render folder. Default: " + RenderOptions.store(ctx).let { File(android.os.Environment.getExternalStorageDirectory(), "Studio Pro/Renders").path } + ".")
        OutlinedTextField(value = path, onValueChange = { path = it; issue = null }, singleLine = true, label = { Text("Render folder, full path") })
        TextButton(onClick = { try { store.setFolder(path); issue = "Render folder saved"; rev++ } catch (e: IllegalArgumentException) { issue = e.message } }) { Text("Save Render folder") }
        TextButton(enabled = !store.isDefaultFolder(), onClick = { store.resetFolder(); path = store.folder().path; issue = "Render folder reset to default"; rev++ }) { Text("Reset Render folder to default") }
        SpokenNotice(issue)
        Row(Modifier.fillMaxWidth().toggleable(value = store.remember(), role = Role.Checkbox, onValueChange = { store.setRemember(it); rev++ })) {
            Checkbox(checked = store.remember(), onCheckedChange = null); Text("Remember my render settings. On by default.")
        }
        TextButton(onClick = { store.resetAll(); path = store.folder().path; issue = "All render settings reset"; rev++ }) { Text("Reset all render settings to defaults") }
    }
}
