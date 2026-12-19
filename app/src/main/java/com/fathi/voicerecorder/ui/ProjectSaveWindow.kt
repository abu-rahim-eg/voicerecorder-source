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

/** Project Save window. Writes straight into the Project folder. An older file of the same name is kept as a numbered backup. */
@Composable
internal fun ProjectSaveWindow(project:MultitrackProject,onSaved:(String,String,ProjectSaveOptions.Choice)->Unit,onDismiss:()->Unit) {
    val context = LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    val store = remember { ProjectSaveOptions.store(context) }
    var rememberOn by remember { mutableStateOf(store.remember()) }
    var choice by remember { mutableStateOf(store.load()) }
    var name by remember { mutableStateOf(RenderOptions.defaultName(project.name)) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val folder = store.folder()
    val unused = ProjectBundle.unusedCount(project)
    fun say(t: String) { message = t; view.announceForAccessibility(t) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Save project") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Folder: " + folder.absolutePath + (if (store.isDefaultFolder()) " (default)" else "") + ". Change it in Settings, Projects. The hear-with-filter state is not saved.")
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, enabled = !busy, label = { Text("Project name") })
                TextButton(enabled = !busy, onClick = { choice = choice.copy(zip = !choice.zip); say(if (choice.zip) "ZIP with audio" else "Project file only") }) { Text(if (choice.zip) "Save as: ZIP with audio" else "Save as: project file only, audio stays where it is") }
                Row(Modifier.fillMaxWidth().toggleable(value = choice.includeUnused, role = Role.Checkbox, enabled = !busy, onValueChange = { choice = choice.copy(includeUnused = it) })) {
                    Checkbox(checked = choice.includeUnused, onCheckedChange = null); Text("Keep unused sources. " + unused + " unused now.")
                }
                EffectValueControl("Older versions kept", choice.keep, 1..20, " versions", true) { choice = choice.copy(keep = it) }
                Row(Modifier.fillMaxWidth().toggleable(value = choice.autoSave, role = Role.Checkbox, enabled = !busy, onValueChange = { choice = choice.copy(autoSave = it) })) {
                    Checkbox(checked = choice.autoSave, onCheckedChange = null); Text("Auto-save while this window is open. Off by default.")
                }
                if (choice.autoSave) EffectValueControl("Auto-save every", choice.autoMinutes, 1..60, " minutes", true) { choice = choice.copy(autoMinutes = it) }
                Row(Modifier.fillMaxWidth().toggleable(value = rememberOn, role = Role.Checkbox, enabled = !busy, onValueChange = { rememberOn = it; store.setRemember(it); if (it) store.save(choice) })) {
                    Checkbox(checked = rememberOn, onCheckedChange = null); Text("Remember my settings")
                }
                TextButton(enabled = !busy, onClick = { store.resetChoices(); choice = ProjectSaveOptions.Choice(); say("Save settings reset to defaults") }) { Text("Reset these settings to defaults") }
                message?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val c = ProjectSaveOptions.normalized(choice); store.save(c); busy = true; say("Saving")
                job = scope.launch {
                    try {
                        val text = withContext(Dispatchers.IO) { ProjectSaver.save(context, project, folder, name, c) { !isActive } }
                        say(text); onSaved(text, name, c); busy = false; onDismiss()
                    } catch (e: CancellationException) { say("Save cancelled. Nothing changed."); busy = false; throw e }
                    catch (e: Exception) { AppLog.error("Project save failed", e); say("Save failed. " + (e.message ?: "The app could not say why")); busy = false }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { if (busy) job?.cancel() else onDismiss() }) { Text(if (busy) "Cancel save" else "Close") } }
    )
}

/** Settings, Projects: the Project folder and the remember switch. */
@Composable
internal fun ProjectSettingsSection() {
    val ctx = LocalContext.current
    val store = remember { ProjectSaveOptions.store(ctx) }
    var rev by remember { mutableStateOf(0) }
    var path by remember { mutableStateOf(store.folder().path) }
    var issue by remember { mutableStateOf<String?>(null) }
    Column {
        rev.let {}
        Text("Project save settings. Projects are written straight into the Project folder. Default: " + File(android.os.Environment.getExternalStorageDirectory(), "Studio Pro/Projects").path + ".")
        OutlinedTextField(value = path, onValueChange = { path = it; issue = null }, singleLine = true, label = { Text("Project folder, full path") })
        TextButton(onClick = { try { store.setFolder(path); issue = "Project folder saved"; rev++ } catch (e: IllegalArgumentException) { issue = e.message } }) { Text("Save Project folder") }
        TextButton(enabled = !store.isDefaultFolder(), onClick = { store.resetFolder(); path = store.folder().path; issue = "Project folder reset to default"; rev++ }) { Text("Reset Project folder to default") }
        issue?.let { Text(it) }
        Row(Modifier.fillMaxWidth().toggleable(value = store.remember(), role = Role.Checkbox, onValueChange = { store.setRemember(it); rev++ })) {
            Checkbox(checked = store.remember(), onCheckedChange = null); Text("Remember my save settings. On by default.")
        }
        TextButton(onClick = { store.resetAll(); path = store.folder().path; issue = "All project save settings reset"; rev++ }) { Text("Reset all project save settings to defaults") }
    }
}
