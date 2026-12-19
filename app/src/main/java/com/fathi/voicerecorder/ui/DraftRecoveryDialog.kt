package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Recover accepted audio only, never resumes an inference job or modifies the original. */
@Composable
internal fun DraftRecoveryDialog(onDismiss: ()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var items by remember { mutableStateOf<List<DraftJournal.Inspection>>(emptyList()) };var busy by remember { mutableStateOf(false) };var message by remember { mutableStateOf<String?>(null) };var job by remember { mutableStateOf<Job?>(null) }
 var selected by remember { mutableStateOf<DraftJournal.Inspection?>(null) }
 val currentJob=rememberUpdatedState(job);DisposableEffect(Unit) { onDispose { currentJob.value?.cancel() } }
 fun scan() {
  busy=true;message=null
  job=scope.launch { try {
   items=withContext(Dispatchers.IO) {
    val coroutine=kotlin.coroutines.coroutineContext
    val roots=(context.cacheDir.listFiles() ?: emptyArray()).filter { it.name.startsWith("enhancement_") && it.isDirectory && !Files.isSymbolicLink(it.toPath()) }
    roots.flatMap { root ->DraftJournal.discover(root) { !coroutine.isActive } }
   }
   if(items.isEmpty()) message="No retained accepted enhancement audio found."
  } catch(e: CancellationException) { throw e } catch(e: Exception) { AppLog.error("Draft recovery scan failed",e);message=e.message ?: "Cannot inspect retained drafts" } finally { busy=false } }
 }
 LaunchedEffect(Unit) { scan() }
 AlertDialog(onDismissRequest=onDismiss,title={ Text("Recover enhancement audio") },text={ Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState())) {
  Text("Inspects retained cache journals after an interrupted edit. Only accepted audio can be recovered to a separate WAV. Does not restore effect settings, pending renders or a full editing session. Android may clear cache. Your original recordings stay saved. No cache is deleted here.")
  if(busy) Text("Inspecting or copying locally")
  for(item in items) {
   HorizontalDivider();Text(item.directory.parentFile?.name ?: item.directory.name)
   val snapshot=item.snapshot
   if(snapshot==null) Text("Cannot recover: "+(item.issue ?: "Invalid inventory"))
   else {
    Text("Accepted stages: "+snapshot.stages.size+", revision "+snapshot.revision)
    Text("Working input: "+File(snapshot.original.path).name)
    TextButton(enabled=!busy,onClick={ selected=item }) { Text("Recover separate accepted WAV") }
   }
  }
  SpokenNotice(message)
 } },confirmButton={ TextButton(enabled=!busy,onClick={ scan() }) { Text("Scan again") } },dismissButton={ TextButton(onClick=onDismiss) { Text("Close") } })
 selected?.let { item ->AlertDialog(onDismissRequest={ selected=null },title={ Text("Recover separate audio copy?") },text={ Text("Copies the latest verified accepted stage to Recordings as float WAV. It may exceed full scale because no limiter is added. Start playback at low volume. No original or cache file is replaced or deleted.") },confirmButton={ TextButton(onClick={
  selected=null;busy=true;message=null
  job=scope.launch { try {
   val saved=withContext(Dispatchers.IO) {
    val coroutine=kotlin.coroutines.coroutineContext;val output=File(RecorderService.recordingsDir(),"recovered_enhancement_"+UUID.randomUUID()+".wav")
    DraftRecovery.exportLatest(item.directory,output) { !coroutine.isActive };output.name
   };message="Recovered separate recording: "+saved
  } catch(e: CancellationException) { throw e } catch(e: Exception) { AppLog.error("Draft audio recovery failed",e);message="Recovery failed. Original and cache unchanged. The details are in the log." } finally { busy=false } }
 }) { Text("Recover separate copy") } },dismissButton={ TextButton(onClick={ selected=null }) { Text("Cancel") } }) }
}
