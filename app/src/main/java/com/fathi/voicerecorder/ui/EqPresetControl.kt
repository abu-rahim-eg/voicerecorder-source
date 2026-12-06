package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import java.io.File

/** One named-preset control, with explicit collision decisions and checked replacement. */
@Composable
internal fun EqPresetControl(engine: EqEngine,onLoaded: ()->Unit) {
    val context=LocalContext.current
    val store=remember { EqPresets(File(android.os.Environment.getExternalStorageDirectory(),"VoiceRecorder/Equalizer/Presets")) }
    var selected by remember { mutableStateOf("Neutral / unsaved") }
    var expanded by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf(listOf<EqPresets.Entry>()) }
    var save by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var collision by remember { mutableStateOf<Pair<String,DraftJournal.Identity>?>(null) }
    var pending by remember { mutableStateOf<EqSnapshot?>(null) }
    fun saveNew(proposed: String,snapshot: EqSnapshot) {
        try {
            if(store.saveNew(proposed,snapshot)) { selected=proposed;save=false;message="Saved preset: "+proposed }
            else {
                val entry=store.list().first { it.name==proposed }
                collision=proposed to DraftJournal.identity(entry.file);pending=snapshot
            }
        } catch(e: Exception) { AppLog.error("EQ preset save failed",e);message=e.message ?: "Preset save failed" }
    }
    Column {
        TextButton(onClick={
            try { entries=store.list();expanded=true;message=null }
            catch(e: Exception) { AppLog.error("EQ preset list failed",e);message="Cannot access presets. Check all-files permission." }
        }) { Text("EQ preset: "+selected) }
        DropdownMenu(expanded=expanded,onDismissRequest={ expanded=false }) {
            entries.forEach { entry -> DropdownMenuItem(text={ Text(entry.name) },onClick={
                expanded=false
                try { store.load(entry.name).applyTo(engine);selected=entry.name;onLoaded();message="Loaded preset: "+entry.name }
                catch(e: Exception) { AppLog.error("EQ preset load failed",e);message="Preset not loaded. Current settings retained." }
            }) }
            DropdownMenuItem(text={ Text("Save current settings as preset") },onClick={ expanded=false;name="";save=true;message=null })
        }
        Text("Named presets are in shared storage: VoiceRecorder / Equalizer / Presets. New EQ sessions still start neutral. Loading a preset is explicit.")
        message?.let { Text(it) }
    }
    if(save) AlertDialog(onDismissRequest={ save=false },title={ Text("Save EQ preset") },text={
        OutlinedTextField(value=name,onValueChange={ name=it },singleLine=true,label={ Text("Preset name") })
    },confirmButton={ TextButton(onClick={ saveNew(name.trim(),EqSnapshot.capture(engine)) }) { Text("Save") } },dismissButton={ TextButton(onClick={ save=false }) { Text("Cancel") } })
    collision?.let { (existing,identity) -> AlertDialog(onDismissRequest={ collision=null;pending=null },title={ Text("Preset name already exists") },text={ Text("Replace the checked preset, save with the next free numbered name, or return to rename. No file is overwritten silently.") },confirmButton={ Column {
        TextButton(onClick={
            val snapshot=pending ?: return@TextButton
            try {
                if(store.replace(existing,identity,snapshot)) { selected=existing;save=false;message="Replaced preset: "+existing }
                else message="Preset changed or disappeared. Nothing replaced. Try saving again."
            } catch(e: Exception) { AppLog.error("EQ preset replace failed",e);message="Preset replacement failed" }
            collision=null;pending=null
        }) { Text("Replace existing preset") }
        TextButton(onClick={
            val snapshot=pending ?: return@TextButton
            try {
                val names=store.list().map { it.name }.toSet();var n=2
                while("$existing $n" in names)n++
                collision=null;pending=null;saveNew("$existing $n",snapshot)
            } catch(e: Exception) { AppLog.error("Numbered preset save failed",e);message="Numbered preset save failed" }
        }) { Text("Save with next free number") }
    } },dismissButton={ TextButton(onClick={ collision=null;pending=null }) { Text("Cancel / rename") } }) }
}
