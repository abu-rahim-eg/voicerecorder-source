package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fathi.voicerecorder.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File

/** Temporary EQ audition only. Caller alone decides Use or Cancel. No audio saved here. */
@Composable
internal fun TemporaryEqPreview(input: File,engine: EqEngine,initialPosition: Long,initialPlaying: Boolean,release: ()->Unit,onUse: ()->Unit,onCancel: ()->Unit) {
 var issue by remember {mutableStateOf<String?>(null)}
 var preview by remember {mutableStateOf<ContinuousPreview?>(null)}
 var position by remember {mutableStateOf(initialPosition)};var duration by remember {mutableStateOf(0L)}
 var playing by remember {mutableStateOf(initialPlaying)};var loop by remember {mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 val lifecycle=LocalLifecycleOwner.current
 DisposableEffect(Unit) {
  var created: ContinuousPreview?=null
  try {created=ContinuousPreview(input,input,previewEq=engine,released=release,failure={ e ->scope.launch {issue=e.message ?: "Temporary EQ preview failed"} }).also {it.seekTo(initialPosition);it.playing=initialPlaying};preview=created;duration=created.durationMs}
  catch(e:Exception) {release();issue=e.message ?: "Temporary EQ preview unavailable"}
  val observer=LifecycleEventObserver {_,event->if(event==Lifecycle.Event.ON_STOP)created?.playing=false};lifecycle.lifecycle.addObserver(observer)
  onDispose {lifecycle.lifecycle.removeObserver(observer);created?.close()}
 }
 LaunchedEffect(preview) {while(isActive){preview?.let {position=it.positionMs;playing=it.playing};delay(100)}}
 Surface {Column(Modifier.fillMaxSize()) {
  Text("Temporary EQ preview",modifier=Modifier.semantics{heading()})
  Row {TextButton(onClick=onUse) {Text("Use in draft")};TextButton(onClick=onCancel) {Text("Cancel EQ changes")}}
  Text("Temporary EQ on the input immediately before this chain stage. Later stages are not heard here. Changes affect preview blocks, not the accepted draft. Use applies settings; Cancel discards them. Playback may clip overrange audio.")
  Row {
   TextButton(onClick={preview?.side=AlignedPreviewPcm.Side.ORIGINAL}) {Text("Stage input")}
   TextButton(onClick={preview?.side=AlignedPreviewPcm.Side.PROCESSED}) {Text("Temporary EQ")}
   TextButton(onClick={preview?.side=AlignedPreviewPcm.Side.REMOVED}) {Text("Difference")}
  }
  issue?.let {Text(it)}
  EqualizerScreen(engine,Modifier.weight(1f),input,allowFileEdits=false,onOpenFileEdit={preview?.playing=false})
  PreviewControls(input.name,position,duration,playing,loop,onSeek={preview?.seekTo(it)},onToggle={preview?.togglePlaying()},onLoop={loop=it;preview?.loop=it},sourcePath=input.absolutePath)
 }}
}
