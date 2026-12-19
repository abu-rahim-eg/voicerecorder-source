package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/** Recovery is explicit restart from a checked frozen WAV, not codec-state resumption. */
@Composable internal fun AudioExportJobsDialog(onDismiss:()->Unit){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var jobs by remember{mutableStateOf<List<AudioExportJobs.Job>>(emptyList())}
 var error by remember{mutableStateOf<String?>(null)}
 var busy by remember{mutableStateOf(false)}
 LaunchedEffect(Unit){while(true){try{jobs=withContext(Dispatchers.IO){AudioExportJobs.list(context.filesDir)}}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message};delay(1500)}}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Export jobs")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())){
  Text("Exports use a frozen private input independent of the editor. Retry restarts encoding from the beginning after verification, not a codec-state resume. Up to 3 saved jobs, 1 GiB input storage. Remove finished or stopped jobs to release private input. Published recordings are never removed here.")
  if(jobs.isEmpty())Text("No export jobs")
  jobs.forEach{job->
   val active=AudioExportService.activeId==job.id
   val interrupted=!active && job.state==AudioExportJobs.State.RUNNING
   Text(job.codec+" to "+job.destination)
   Text(if(job.targetRate==0)"Original sample rate retained, channels preserved" else "Selected output rate ${job.targetRate} Hz, channels preserved")
   Text(if(interrupted)"Interrupted. Explicit retry available." else spokenState(job.state)+": "+job.message,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
   if(active)TextButton(onClick={AudioExportService.cancel(context,job.id)}){Text("Cancel export")}
   else{
    if(job.state!=AudioExportJobs.State.COMPLETE)TextButton(enabled=!busy && AudioExportService.activeId==null,onClick={try{AudioExportService.start(context,job.id);error=null}catch(e:Exception){error=e.message}}){Text("Retry / restart verified export")}
    TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{withContext(Dispatchers.IO){check(AudioExportService.activeId!=job.id);AudioExportJobs.remove(if(interrupted)job.copy(state=AudioExportJobs.State.INTERRUPTED)else job)};jobs=withContext(Dispatchers.IO){AudioExportJobs.list(context.filesDir)}}catch(e:Exception){error=e.message}finally{busy=false}}}){Text("Remove private job input only")}
   }
  }
  error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
 }},confirmButton={TextButton(onClick=onDismiss){Text("Close")}})
}

/** The job state in words, because the enum name read aloud says nothing a person can act on. */
private fun spokenState(state: AudioExportJobs.State): String = when (state) {
    AudioExportJobs.State.READY -> "Waiting to start"
    AudioExportJobs.State.RUNNING -> "Working"
    AudioExportJobs.State.INTERRUPTED -> "Interrupted"
    AudioExportJobs.State.FAILED -> "Failed"
    AudioExportJobs.State.CANCELLED -> "Cancelled"
    AudioExportJobs.State.COMPLETE -> "Done"
}
