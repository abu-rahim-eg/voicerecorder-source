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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Frozen render with immediate stage input/result and verified-alignment difference. */
@Composable
internal fun FilterAuditionDialog(render:(File,()->Boolean)->OrderedEffectsAudition.Snapshot,onDismiss:()->Unit){
 val view=androidx.compose.ui.platform.LocalView.current
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val root=remember{File(context.cacheDir,"filter_audition_"+UUID.randomUUID()).apply{check(mkdirs())}}
 val owner=remember{ProjectOperationOwner({DraftWorkspace.remove(root)},{AppLog.error("Audition cleanup failed",it)})}
 var matched by remember{mutableStateOf(false)}
 var snapshot by remember{mutableStateOf<OrderedEffectsAudition.Snapshot?>(null)}
 var index by remember{mutableStateOf(0)};var playing by remember{mutableStateOf<File?>(null)}
 var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 var job by remember{mutableStateOf<Job?>(null)}
 fun perform(action:suspend ()->Unit){val token=owner.begin() ?: return;busy=true;error=null
  val task=scope.launch(start=CoroutineStart.LAZY){try{action()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message ?: "Audition failed"}finally{if(owner.current(token))busy=false}}
  job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
 }
 LaunchedEffect(Unit){perform{val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();render(root){!c.isActive}};currentCoroutineContext().ensureActive();snapshot=result;playing=result.pairs.first().result;if(result.reports.isNotEmpty())view.announceForAccessibility(result.reports.joinToString(". "))}}
 DisposableEffect(Unit){onDispose{owner.dispose()}}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Filter audition")},text={Column(Modifier.heightIn(max=560.dp)){
  Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
   Text("Frozen preview of the settings at opening. No recording or project decisions are changed. Difference is input minus result, not isolated noise. Playback switching restarts the player.")
   snapshot?.let{s->s.reports.forEach{Text(it)};val pair=s.pairs[index];Text(pair.label)
    FileEffectsStrip(pair.input,!busy)
    TextButton(enabled=!busy && !matched && index>0,onClick={index--;playing=s.pairs[index].result;view.announceForAccessibility("Selected "+s.pairs[index].label+" result")}){Text("Previous stage")}
    TextButton(enabled=!busy && !matched && index<s.pairs.lastIndex,onClick={index++;playing=s.pairs[index].result;view.announceForAccessibility("Selected "+s.pairs[index].label+" result")}){Text("Next stage")}
    TextButton(enabled=!busy && !matched,onClick={playing=pair.input;view.announceForAccessibility("Before "+pair.label)}){Text("Stage input")}
    TextButton(enabled=!busy && !matched,onClick={playing=pair.result;view.announceForAccessibility("After "+pair.label)}){Text("Stage result")}
    TextButton(enabled=!busy && !matched && pair.aligned,onClick={perform{val file=withContext(Dispatchers.IO){val c=currentCoroutineContext();File(root,UUID.randomUUID().toString()+".wav").also{OrderedEffectsAudition.difference(pair,it){!c.isActive}}};currentCoroutineContext().ensureActive();playing=file}}){Text("Listen to removed / difference")}
    TextButton(enabled=!busy && !matched,onClick={matched=true}){Text("Open A/B level-matched listening")}
    if(matched)key(index){MatchedListeningPanel(pair){matched=false}}
    if(!pair.aligned)Text("This stage changes time. Input and result have separate timelines; subtracting them would be misleading. Difference is unavailable.")
   }
   if(busy){Text("Rendering preview");TextButton(onClick={job?.cancel()}){Text("Cancel processing")}}
   error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
  }
  if(!matched)playing?.let{key(it.absolutePath){Text("Loudness target: selected audition audio");LoudnessSummaryControl(it,!busy);FilePreviewPlayer(it)}}
 }},confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close audition")}})
}
