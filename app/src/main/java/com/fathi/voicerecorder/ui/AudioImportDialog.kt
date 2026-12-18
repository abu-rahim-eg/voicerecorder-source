package com.fathi.voicerecorder.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/** Source is read-only. Copy/Replace/Numbered choices apply only to local destination. */
@Composable
internal fun AudioImportDialog(uri: Uri,onDismiss: ()->Unit,onImported: ()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope();val view=androidx.compose.ui.platform.LocalView.current
 var name by remember(uri) { mutableStateOf("") };var busy by remember(uri) { mutableStateOf(false) }
 var issue by remember(uri) { mutableStateOf<String?>(null) };var collision by remember(uri) { mutableStateOf(false) }
 var expected by remember(uri) { mutableStateOf<DraftJournal.Identity?>(null) };var ready by remember(uri) { mutableStateOf(false) }
 var job by remember(uri) { mutableStateOf<Job?>(null) }
 val owner=remember(uri){ProjectOperationOwner({}, {AppLog.error("Audio import ownership failed",it)})}
 DisposableEffect(owner){onDispose{owner.dispose()}}
 LaunchedEffect(uri) {
  try {
   val label=withContext(Dispatchers.IO) { context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c ->if(c.moveToFirst()) c.getString(0) else null } }
   name=label ?: "";ready=true
  } catch(e: CancellationException) { throw e } catch(e: Exception) { AppLog.error("Import filename query failed",e);issue="Could not read file name. Enter a filename with its extension.";ready=true }
 }
 fun start(choice: AudioImport.Choice?) {
  val token=owner.begin() ?: return
  busy=true;issue=null;val filename=name;val previous=expected
  AppLog.log("Audio import requested: "+(choice?.name ?: "Inspect destination")+"; source kept read-only")
  val operation=scope.launch(start=CoroutineStart.LAZY) {
   try {
    val outcome=withContext(Dispatchers.IO) {
     val coroutine=kotlin.coroutines.coroutineContext
     var selected=choice
     if(selected==null){
      val file=AudioImport.target(RecorderService.recordingsDir(),filename)
      val identity=if(file.exists())DraftJournal.identity(file){!coroutine.isActive} else null
      ensureActive()
      if(identity!=null)return@withContext Pair(identity,false)
      selected=AudioImport.Choice.NEW
     }
     AudioImport.copy(RecorderService.recordingsDir(),filename,selected,previous,{!coroutine.isActive}) {
      context.contentResolver.openInputStream(uri) ?: error("Selected file cannot be read")
     }
     Pair(null,true)
    }
    if(outcome.second){
     AppLog.log("Audio import published; selected source unchanged")
     if(owner.current(token)){view.announceForAccessibility("Import complete. Original encoded bytes copied unchanged. No format, sample rate, channel or bit-depth conversion.");onImported();onDismiss()}
    }else if(owner.current(token)){
     expected=outcome.first;collision=true
     AppLog.log("Audio import destination collision; explicit choice required")
    }
   }catch(e:CancellationException){
    AppLog.log("Audio import cancelled; completed publication may remain")
    if(owner.current(token)){issue="Import cancelled. A completed copy may still be in recordings; check before retrying.";collision=false;expected=null}
    throw e
   }catch(e:Exception){
    AppLog.error("Audio import failed",e)
    if(owner.current(token)){issue=e.message ?: "Import failed. Source unchanged.";view.announceForAccessibility(issue);collision=false;expected=null}
   }finally{if(owner.current(token))busy=false}
  }
  job=operation
  operation.invokeOnCompletion{scope.launch(Dispatchers.Main.immediate){if(job===operation)busy=false};owner.complete(token)}
  owner.attach(token){operation.cancel()};operation.start()
 }
 AlertDialog(onDismissRequest={ if(!busy) onDismiss() },title={ Text("Copy audio into recordings") },text={ Column {
  Text("Copies the selected file without deleting or changing its source. No conversion is applied. Listing does not guarantee playback. Current editing tools mainly require WAV with engine-specific rate, channel and bit-depth rules.")
  OutlinedTextField(value=name,onValueChange={ name=it;collision=false;expected=null },enabled=ready && !busy,label={ Text("Filename including extension") },singleLine=true)
  Text("Supported library extensions: FLAC, MP3, WAV, M4A, AMR, OGG, AAC, OPUS. Playback/editing requires a matching phone decoder, not only a filename. Arabic/English names preserved. Names starting temp_ are reserved.")
  if(collision) {
   Text("A recording with this name exists. Choose explicitly. Replace changes only the destination, never the selected source.")
   TextButton(enabled=!busy,onClick={ start(AudioImport.Choice.REPLACE) }) { Text("Replace existing recording") }
   TextButton(enabled=!busy,onClick={ start(AudioImport.Choice.NUMBERED) }) { Text("Copy with same name plus next number (1), (2)") }
  }
  if(busy) {
   Text("Checking or copying locally. Cancellation waits for the current provider call to return.")
   TextButton(onClick={job?.cancel()}){Text("Cancel import operation")}
  }
  issue?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error) }
 } },confirmButton={ if(!collision) TextButton(enabled=ready && !busy && name.isNotBlank(),onClick={ start(null) }) { Text("Copy and keep source") } },dismissButton={ TextButton(enabled=!busy,onClick=onDismiss) { Text("Close") } })
}
