package com.fathi.voicerecorder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import com.fathi.voicerecorder.ClockFields
import com.fathi.voicerecorder.ClockPosition
import kotlinx.coroutines.delay

/** Playback controls only. Never dispatches recording service actions.
 * The start field sits left of the delay button and the end field right of the forward button, and they are there only while the
 * repeat box is on: with it off there is no pair to use, and the whole file plays and renders. Toggling the repeat box keeps the
 * values he set for as long as the window stays open, and a fresh start gives the new file its own start and its own end.
 * The end bounds the preview and the render of that file while the repeat box is on: playback stops there, or goes back to the
 * start. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PreviewControls(filename: String,position: Long,duration: Long,playing: Boolean,loop: Boolean,
    onSeek: (Long)->Unit,onToggle: ()->Unit,onLoop: (Boolean)->Unit,sourcePath: String?=null) {
 var goToTime by remember{mutableStateOf(false)}
 // Which end the four boxes are open for, if any. One dialog serves both.
 var boxes by remember{mutableStateOf("")}
 val startBoxesFocus=remember{FocusRequester()}
 val endBoxesFocus=remember{FocusRequester()}
 var focusBack by remember{mutableStateOf<FocusRequester?>(null)}
 fun purpose(name:String)= if(name=="Start") "Where the file starts. The cursor and playback start there."
   else "Where the file ends. Playback stops there, and anything that runs to the end of the file stops there too."
 val view=LocalView.current
 val announce:(String)->Unit = { view.announceForAccessibility(it) }
 // One start and one end for this window. They survive a rotation and are gone when the window is opened again.
 var startMs by rememberSaveable(filename){mutableStateOf(0L)}
 var endMs by rememberSaveable(filename){mutableStateOf(0L)}
 var endChosen by rememberSaveable(filename){mutableStateOf(false)}
 fun openBoxes(name:String){
  val ms=if(name=="Start") startMs else endMs
  announce(name+", "+ClockFields.speak(ms)+". "+purpose(name))
  boxes=name
 }
 // With the repeat box off there is no pair, so nothing is bounded: the whole file plays, seeks and renders.
 val boundStart=if(loop) startMs else 0L
 val boundEnd=if(loop) endMs else 0L
 LaunchedEffect(duration){
  if(duration>0){
   if(!endChosen || endMs<=0L || endMs>duration){ endMs=duration }
   if(startMs>=endMs){ startMs=0L }
  }
 }
 // A render of this same file stops at the end field too. The bound belongs to this open window.
 LaunchedEffect(endMs,sourcePath,loop){ if(sourcePath!=null) com.fathi.voicerecorder.RenderEnd.setPath(sourcePath,if(loop) endMs else 0L) }
 DisposableEffect(sourcePath){ onDispose { com.fathi.voicerecorder.RenderEnd.clear(sourcePath) } }
 val boundSeek:(Long)->Unit = { target -> onSeek(ClockFields.inside(target,boundStart,boundEnd)) }
 // The position line under the slider is plain text, so a seek button that only moved the cursor was silent. Every seek
 // from these buttons says where it landed, in the same words as the line.
 fun seekAndSay(target:Long){
  boundSeek(target)
  val landed=com.fathi.voicerecorder.PlaybackPosition.clamp(ClockFields.inside(target,boundStart,boundEnd),duration)
  announce("Position "+ClockPosition.spoken(ClockPosition.of(landed,boundStart,boundEnd,duration)))
 }
 fun toggleAndSay(){
  onToggle()
  announce(if(playing)"Paused" else "Playing")
 }
 // Playback stops at the end, or returns to the start when loop is on.
 var endReached by remember{mutableStateOf(false)}
 LaunchedEffect(position,endMs,startMs,loop,playing){
  if(loop && duration>0 && endMs>startMs){
   if(position>=endMs){
    if(!endReached){ endReached=true; if(loop) onSeek(startMs) else { onSeek(endMs); if(playing) onToggle() } }
   } else endReached=false
  }
 }
 val safePosition=com.fathi.voicerecorder.PlaybackPosition.clamp(position,duration)
 // The start box and the end box define the file, so the number he hears counts from the start box, and the same
 // line says where that is in the file so nothing has to be worked out.
 val reading=ClockPosition.of(safePosition,boundStart,boundEnd,duration)
 val percent=ClockPosition.percent(reading)
 val latestPosition by rememberUpdatedState(position);val latestDuration by rememberUpdatedState(duration);val latestSeek by rememberUpdatedState(boundSeek)
 Column {
  Text(filename,style=MaterialTheme.typography.titleSmall)
  Text("Position "+ClockPosition.spoken(reading)+", "+percent+" percent from the start box to the end box")
  Slider(value=reading.relativeMs.toFloat(),onValueChange={ latestSeek(ClockPosition.fileMs(boundStart,it.toLong())) },valueRange=0f..reading.spanMs.toFloat(),enabled=duration>0,modifier=Modifier.sliderA11y("Audio preview position",ClockPosition.spoken(reading)).valueActions("Audio preview position",reading.relativeMs.toDouble(),com.fathi.voicerecorder.ValueSpec(0.0,reading.spanMs.toDouble(),100.0,1000.0,0.0,false){ClockPosition.spokenAt(reading,it.toLong())},duration>0){s->latestSeek(ClockPosition.fileMs(boundStart,s.toLong()))})
  if(duration>0 && loop) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) {
   ClockBoundField("Start",startMs,
    check={ ClockFields.checkStart(it,endMs,duration) },
    onCommit={ ms -> startMs=ms; if(position<ms) onSeek(ms) },
    announce=announce, onOpenBoxes={ openBoxes("Start") }, boxesFocus=startBoxesFocus, modifier=Modifier.weight(1f))
   Column(Modifier.padding(horizontal=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
    Row(verticalAlignment=Alignment.CenterVertically) {
     PreviewSeekButton(false) { seekAndSay(com.fathi.voicerecorder.PlaybackPosition.shift(latestPosition,-5000,latestDuration)) }
     Box(Modifier.minimumInteractiveComponentSize().combinedClickable(role=Role.Button,onClickLabel=if(playing) "Pause preview" else "Play preview",onLongClickLabel="Restart preview from the start field",onClick={ toggleAndSay() },onLongClick={ seekAndSay(boundStart); announce("Restarting from the start box") }).semantics { contentDescription=if(playing) "Pause audio preview" else "Play audio preview" },contentAlignment=Alignment.Center) {
      Icon(if(playing) AppIcons.Pause else Icons.Filled.PlayArrow,contentDescription=null)
     }
     PreviewSeekButton(true) { seekAndSay(com.fathi.voicerecorder.PlaybackPosition.shift(latestPosition,5000,latestDuration)) }
    }
   }
   ClockBoundField("End",endMs,
    check={ ClockFields.checkEnd(it,startMs,duration) },
    onCommit={ ms -> endMs=ms; endChosen=true; if(position>ms) onSeek(ms) },
    announce=announce, onOpenBoxes={ openBoxes("End") }, boxesFocus=endBoxesFocus, modifier=Modifier.weight(1f))
  } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
   PreviewSeekButton(false) { seekAndSay(com.fathi.voicerecorder.PlaybackPosition.shift(latestPosition,-5000,latestDuration)) }
   Box(Modifier.minimumInteractiveComponentSize().combinedClickable(role=Role.Button,onClickLabel=if(playing) "Pause preview" else "Play preview",onLongClickLabel="Restart preview from the start field",onClick={ toggleAndSay() },onLongClick={ seekAndSay(boundStart); announce("Restarting from the start box") }).semantics { contentDescription=if(playing) "Pause audio preview" else "Play audio preview" },contentAlignment=Alignment.Center) {
    Icon(if(playing) AppIcons.Pause else Icons.Filled.PlayArrow,contentDescription=null)
   }
   PreviewSeekButton(true) { seekAndSay(com.fathi.voicerecorder.PlaybackPosition.shift(latestPosition,5000,latestDuration)) }
  }
  if(duration>0 && loop && boxes.isNotEmpty()) {
   val forStart = boxes=="Start"
   val boxes0 = boxes
   ClockBoxesDialog(
    name = boxes,
    ms = if(forStart) startMs else endMs,
    check = { if(forStart) ClockFields.checkStart(it,endMs,duration) else ClockFields.checkEnd(it,startMs,duration) },
    onApply = { ms ->
     if(forStart){ startMs=ms; if(position<ms) onSeek(ms); announce("Start, "+ClockFields.speak(ms)+". The cursor and playback are there now.") }
     else { endMs=ms; endChosen=true; if(position>ms) onSeek(ms); announce("End, "+ClockFields.speak(ms)+". Playback stops there, and anything that runs to the end of the file stops there too.") }
    },
    onClose = {
     val ms=if(forStart) startMs else endMs
     focusBack = if(forStart) startBoxesFocus else endBoxesFocus
     boxes=""
     announce(boxes0+" is "+ClockFields.written(ms)+", "+ClockFields.speak(ms)+".")
    },
    announce = announce)
  }
  LaunchedEffect(focusBack){ focusBack?.let{ runCatching { it.requestFocus() }; focusBack=null } }
  if(duration>0)TextButton(onClick={goToTime=true}){Icon(AppIcons.AccessTime,contentDescription=null);Text("Go to time")}
  if(goToTime && duration>0)GoToTimeDialog(safePosition,duration,boundSeek){goToTime=false}
  Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(checked=loop,onCheckedChange={ onLoop(it); announce(if(it)"Loop on. The start and end fields bound the file." else "Loop off. The whole file plays and renders.") },modifier=Modifier.semantics { contentDescription="Loop audio preview" });Text("Loop") }
 }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PreviewSeekButton(forward: Boolean,seek: ()->Unit) {
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var resumed by remember { mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
 DisposableEffect(lifecycle) {
  val observer=androidx.lifecycle.LifecycleEventObserver { _,_ -> resumed=lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
  lifecycle.lifecycle.addObserver(observer)
  onDispose { lifecycle.lifecycle.removeObserver(observer) }
 }
 val source=remember { MutableInteractionSource() };val pressed by source.collectIsPressedAsState()
 var repeating by remember { mutableStateOf(false) };val latest by rememberUpdatedState(seek)
 LaunchedEffect(pressed,repeating,resumed) { if(!pressed || !resumed) repeating=false;while(pressed && repeating && resumed) { latest();delay(200) } }
 val label=if(forward) "Forward five seconds" else "Back five seconds"
 Box(Modifier.minimumInteractiveComponentSize().combinedClickable(interactionSource=source,indication=LocalIndication.current,role=Role.Button,onClickLabel=label,onLongClickLabel="Repeat seek until released",onClick=seek,onLongClick={ repeating=true }).semantics { contentDescription=label },contentAlignment=Alignment.Center) {
  Icon(if(forward) AppIcons.FastForward else AppIcons.FastRewind,contentDescription=null)
 }
}
