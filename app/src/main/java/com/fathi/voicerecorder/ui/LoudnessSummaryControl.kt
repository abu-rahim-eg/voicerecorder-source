package com.fathi.voicerecorder.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
@Composable
internal fun LoudnessSummaryControl(file:File,enabled:Boolean=true){
 val context=LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 var busy by remember(file){mutableStateOf(false)};var answer by remember(file){mutableStateOf<String?>(null)}
 var job by remember(file){mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 DisposableEffect(file){onDispose{latest.value?.cancel()}}
 Column {
  TextButton(enabled=enabled && !busy,onClick={busy=true;answer=null;view.announceForAccessibility("Measuring loudness. Original unchanged.");job=scope.launch{try{
   val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();LoudnessSummary.measure(file,context.cacheDir){!c.isActive}}
   ensureActive();answer=result;view.announceForAccessibility(result)
  }catch(e:CancellationException){throw e}catch(e:Exception){answer=e.message ?: "Loudness measurement failed";view.announceForAccessibility(answer);AppLog.error("Loudness summary failed",e)}finally{busy=false}}}){Text(if(busy)"Measuring loudness" else "Measure the loudness summary")}
  if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel measurement")}
  answer?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  Text("Read-only analysis, not normalization. Maximum readings sampled every 100 ms, plus final window. LRA is gated statistical range, not peak minus average; short clips may yield 0 loudness units. Below 48 kilohertz, analysis alone is resampled to 48 kilohertz. Compressed audio uses private local decoding, possibly 16-bit decoder precision; no library copy or output is saved.")
 }
}
