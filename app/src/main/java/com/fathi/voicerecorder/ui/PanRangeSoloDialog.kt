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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Whole-file solo preview of what a pan range mute removes.
 * Prepared on demand from the current settings, spoken while it prepares, and marked out of date
 * in words when the settings have changed since the preview was prepared. */
@Composable
internal fun PanRangeSoloDialog(source:File,label:String,params:PanRangeMute.Parameters,onDismiss:()->Unit){
 val view=LocalView.current
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val root=remember{File(context.cacheDir,"panrange_solo")}
 val owner=remember{ProjectOperationOwner({},{AppLog.error("Solo preview cleanup failed",it)})}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf<String?>(null)}
 val percent=remember{mutableIntStateOf(0)}
 var job by remember{mutableStateOf<Job?>(null)}
 var ready by remember{mutableStateOf<File?>(null)}
 var stale by remember{mutableStateOf(false)}
 val fingerprint=remember(source,params){PanRangeSolo.fingerprint(source,params)}
 fun perform(action:suspend ()->Unit){
  val token=owner.begin() ?: return
  busy=true;error=null;percent.intValue=0
  val task=scope.launch(start=CoroutineStart.LAZY){try{action()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message ?: "Preview failed"}finally{if(owner.current(token))busy=false}}
  job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
 }
 LaunchedEffect(fingerprint){
  val cached=PanRangeSoloCache.find(source,params)
  if(cached!=null){ready=cached;stale=false;view.announceForAccessibility("Ready. The prepared preview matches the current settings.")}
  else if(PanRangeSoloCache.hasAny(source)){stale=true;view.announceForAccessibility("The preview you prepared before is out of date because the pan settings changed. Prepare it again.")}
  else view.announceForAccessibility("Press Prepare the preview to hear what "+label+" removes, over the whole file.")
 }
 DisposableEffect(Unit){onDispose{owner.dispose()}}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Hear what the mute removes")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())){
  Text("Plays only the sound the pan range mute takes away from "+label+", over the whole file. It runs the same filter on the same audio and subtracts the result from the input, so what you hear is the part that will be muted, not an estimate. It uses this recording as it is, before any arrangement edits. Nothing in the recording changes.")
  if(stale)Text("The preview you prepared before is out of date, because the pan settings changed. Prepare it again.")
  TextButton(enabled=!busy,onClick={perform{
   val file=withContext(Dispatchers.IO){val c=currentCoroutineContext()
    if(!root.isDirectory)check(root.mkdirs())
    File(root,UUID.randomUUID().toString()+".wav").also{PanRangeSolo.render(source,it,params,{p->percent.intValue=p},{!c.isActive})}}
   currentCoroutineContext().ensureActive()
   ready=file;stale=false;PanRangeSoloCache.put(source,params,file)
   view.announceForAccessibility("Ready. The preview matches the current settings.")}}){Text("Prepare the preview")}
  if(busy){Text("Preparing, "+percent.intValue+" percent");TextButton(onClick={job?.cancel()}){Text("Cancel preparing")}}
  error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
  ready?.let{file->Text("Ready. This preview matches the current settings.");FilePreviewPlayer(file)}
 }},confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close")}})
}

/** One prepared preview per source file, remembered together with the settings it was prepared from. */
private object PanRangeSoloCache {
 private val entries=mutableMapOf<String,Pair<String,File>>()
 fun find(source:File,params:PanRangeMute.Parameters):File?{
  val entry=entries[source.absolutePath] ?: return null
  if(entry.first!=PanRangeSolo.fingerprint(source,params) || !entry.second.isFile)return null
  return entry.second
 }
 fun hasAny(source:File):Boolean=entries.containsKey(source.absolutePath)
 fun put(source:File,params:PanRangeMute.Parameters,file:File){entries[source.absolutePath]=PanRangeSolo.fingerprint(source,params) to file}
}
