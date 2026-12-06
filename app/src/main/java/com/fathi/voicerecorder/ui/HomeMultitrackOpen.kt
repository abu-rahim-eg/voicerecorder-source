package com.fathi.voicerecorder.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/** Home shortcut. Selection and inspection never start recording or copy source audio. */
@Composable
internal fun HomeMultitrackOpen(enabled:Boolean) {
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var notice by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 var issue by remember{mutableStateOf<String?>(null)}
 var project by remember{mutableStateOf<MultitrackProject?>(null)}
 var recordings by remember{mutableStateOf<List<Recording>>(emptyList())}
 var job by remember{mutableStateOf<Job?>(null)}
 val owner=remember{ProjectOperationOwner({}, {AppLog.error("Home multitrack ownership failed",it)})}
 DisposableEffect(owner){onDispose{owner.dispose()}}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
  if(uris.isNotEmpty()){
   val token=owner.begin()
   if(token!=null){
    busy=true;issue=null
    val operation=scope.launch(start=CoroutineStart.LAZY){
     try{
      AppLog.log("Home multitrack batch inspection requested: "+uris.size)
      val prepared=withContext(Dispatchers.IO){
       require(uris.size<=256){"Choose at most 256 WAV files"}
       val selections=uris.map{uri->
        ensureActive()
        val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{cursor->if(cursor.moveToFirst())cursor.getString(0)else null} ?: "External WAV"
        MultitrackBatchOpen.Selection(uri.toString(),name)
       }
       val resolver=MultitrackSourceAccess.resolver(MultitrackSourceAccess.documents(context.contentResolver))
       val result=MultitrackBatchOpen.prepare(selections,resolver){!isActive}
       // Retain access only after every file passed. Project publication stays all-or-nothing.
       for(uri in uris){ensureActive();context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}
       ensureActive()
       val local=try{RecordingsRepo.list()}catch(e:CancellationException){throw e}catch(e:Exception){AppLog.error("Home project local recordings list unavailable",e);emptyList()}
       result to local
      }
      ensureActive()
      if(owner.current(token)){project=prepared.first;recordings=prepared.second;AppLog.log("Home multitrack batch opened: "+prepared.first.tracks.size+" tracks")}
     }catch(e:CancellationException){AppLog.log("Home multitrack batch cancelled");throw e}
     catch(e:Exception){AppLog.error("Home multitrack batch refused",e);if(owner.current(token))issue="No project opened. "+(e.message ?: "The selected files could not be read")}
     finally{if(owner.current(token))busy=false}
    }
    job=operation
    operation.invokeOnCompletion{owner.complete(token)}
    owner.attach(token){operation.cancel()};operation.start()
   }
  }
 }
 TextButton(enabled=enabled && !busy,onClick={notice=true}){Text("Open files in multitrack")}
 if(notice)AlertDialog(onDismissRequest={notice=false},title={Text("Open WAV files in multitrack")},text={Text("Select one or several seekable mono/stereo WAV files with the same sample rate. Each file becomes its own track, starting at zero. All files are checked before a project opens. Originals are not copied, moved or changed. MP3, FLAC and other compressed files are not supported here.")},confirmButton={TextButton(onClick={notice=false;picker.launch(arrayOf("audio/*","application/octet-stream"))}){Text("Choose WAV files")}},dismissButton={TextButton(onClick={notice=false}){Text("Cancel")}})
 if(busy)AlertDialog(onDismissRequest={job?.cancel()},title={Text("Checking selected WAV files")},text={Text("No partial project is opened. Cancel stops after the current provider call returns.")},confirmButton={TextButton(onClick={job?.cancel()}){Text("Cancel opening files")}})
 issue?.let{message->AlertDialog(onDismissRequest={issue=null},title={Text("Could not open multitrack project")},text={Text(message)},confirmButton={TextButton(onClick={issue=null}){Text("Close")}})}
 project?.let{opened->MultitrackDialog(recordings,initialProject=opened,onDismiss={project=null})}
}
