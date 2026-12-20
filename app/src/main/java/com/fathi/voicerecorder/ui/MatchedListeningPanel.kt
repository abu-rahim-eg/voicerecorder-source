package com.fathi.voicerecorder.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Independent listening lifetime; close pauses playback before its owned files are removed. */
@Composable internal fun MatchedListeningPanel(pair:OrderedEffectsAudition.PairFiles,onRaw:()->Unit){
 val context=LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 val root=remember{File(context.cacheDir,"matched_listen_"+UUID.randomUUID()).apply{check(mkdirs())}}
 val owner=remember{ProjectOperationOwner({DraftWorkspace.remove(root)},{AppLog.error("Listening cleanup failed",it)})}
 var copies by remember{mutableStateOf<MatchedListeningCopies.Result?>(null)};var selected by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 DisposableEffect(Unit){onDispose{owner.dispose()}}
 Text("A/B listening match: whole-file linked-channel RMS, attenuation only, not a loudness or perceived-loudness certification. Separate private listening copies never affect exported audio or raw difference. Time-changing pairs keep separate timelines; switching restarts playback. No automatic gain boost or limiter.")
 TextButton(enabled=!busy && copies==null,onClick={val token=owner.begin();if(token!=null){busy=true;error=null;val task=scope.launch(start=CoroutineStart.LAZY){try{val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();MatchedListeningCopies.render(pair,root){!c.isActive}};ensureActive();if(owner.current(token)){copies=result;selected=false;view.announceForAccessibility("RMS-matched listening ready. Input gain ${result.inputGain}, result gain ${result.resultGain}. Export unchanged.")}}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message;view.announceForAccessibility(error)}finally{if(owner.current(token))busy=false}};task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()}}){Text("Prepare RMS-matched A/B listening")}
 copies?.let{value->
  Text("Listening gains: input ${value.inputGain}, result ${value.resultGain}. These gains are not export settings.")
  TextButton(enabled=!busy,onClick={selected=false;view.announceForAccessibility("Matched input selected")}){Text("Matched input A")}
  TextButton(enabled=!busy,onClick={selected=true;view.announceForAccessibility("Matched result selected")}){Text("Matched result B")}
  key(selected,value){FilePreviewPlayer(if(selected)value.result else value.input)}
 }
 TextButton(enabled=!busy,onClick=onRaw){Text("Close matched listening, return to raw preview")}
 SpokenNotice(error)
}
