package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import kotlin.math.log10

@Composable
internal fun EqExportDialog(recording: Recording,snapshot: EqSnapshot,transport: (@Composable ()->Unit)? = null,onDismiss: () -> Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) };var workspace by remember { mutableStateOf<File?>(null) }
    var peak by remember { mutableStateOf<Float?>(null) };var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) };var issue by remember { mutableStateOf<String?>(null) };var saved by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val currentJob=rememberUpdatedState(job);val currentWorkspace=rememberUpdatedState(workspace)
    DisposableEffect(Unit) { onDispose {
        val pending=currentJob.value;pending?.cancel()
        val folder=currentWorkspace.value
        val cleanup={ Thread { folder?.let { runCatching { DraftWorkspace.remove(it) } } }.start();Unit }
        if(pending==null) cleanup() else pending.invokeOnCompletion { cleanup() }
    } }
    LaunchedEffect(Unit) {
        job=scope.launch {
            try {
                val folder=File(context.cacheDir,"eq_export_"+UUID.randomUUID());check(folder.mkdirs());workspace=folder
                val result=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext;val out=File(folder,"equalized.wav")
                    out to EqWavRender.render(recording.file,out,snapshot,cancelled={ !coroutine.isActive })
                };file=result.first;peak=result.second.samplePeak
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("EQ export failed",e);issue=e.message ?: "EQ export failed. Original unchanged." }
            finally { busy=false }
        }
    }
    AlertDialog(onDismissRequest=onDismiss,title={ Text("Export current equalizer") },text={ Column(Modifier.heightIn(max=600.dp)) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
        FileEffectsStrip(file ?: recording.file,!busy)
   WorkingAudioReadout(recording.file,saved,issue)
        Text("Fixed snapshot of current playback EQ. Original stays unchanged. Output is a separate 32-bit float WAV at the original rate and channel count. No automatic limiter or normalization.")
        if(busy) Text("Working locally")
        peak?.let { p ->
            Text("Measured sample peak: "+(if(p==0f) "silence" else com.fathi.voicerecorder.SpokenLevel.db((20*log10(p)).toDouble()))+". Not true peak, not loudness units.")
            if(p>=1f) {
                Text("Result reaches or exceeds full scale. Float WAV preserves it but playback or later conversion may clip. Lower EQ gain and export again, or explicitly keep this overrange result.",modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)
                androidx.compose.foundation.layout.Row { Checkbox(checked=confirmed,onCheckedChange={ confirmed=it });Text("Keep overrange float result") }
            }
        }
        issue?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error) };saved?.let { Text("Saved separate recording: "+it) }
        }
        transport?.invoke()
    } },confirmButton={ TextButton(enabled=!busy && file!=null && saved==null && (peak?.let { it<1f || confirmed }==true),onClick={
        val rendered=file ?: return@TextButton;busy=true
        job=scope.launch {
            try {
                saved=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext
                    val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_EQ_"+UUID.randomUUID().toString().take(8)+".wav")
                    VerifiedAudioCopy.save(rendered,DraftJournal.identity(rendered) { !coroutine.isActive },target,workspace) { !coroutine.isActive };target.name
                }
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("EQ save failed",e);issue="Save failed. Original unchanged. The details are in the log." }
            finally { busy=false }
        }
    }) { Text("Save separate EQ result") } },dismissButton={ TextButton(onClick=onDismiss) { Text("Close") } })
}
