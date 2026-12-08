package com.fathi.voicerecorder.ui

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.fathi.voicerecorder.*
import kotlinx.coroutines.delay
import java.io.File

/** Bottom quick-button bar over a rendered mixed preview. Render-then-play: a change to tracks, mute, solo or filters
 * needs a new render before it is heard. Position is kept when the file is replaced by a render of the same project length. */
@Composable
internal fun MultitrackPlayerBar(project:MultitrackProject,file:File,startMs:Long,label:String,busy:Boolean,
 onPosition:(Long)->Unit,onUnmuteAll:()->Unit,onUnsoloAll:()->Unit,onToggleAb:()->Unit,onMixPair:(Long,Long)->Unit) {
 val context=LocalContext.current;val view=LocalView.current
 val transport=remember(file,project.rate,project.durationFrames){MultitrackTransport(project.rate,project.durationFrames.coerceAtLeast(1))}
 val player=remember(file){ExoPlayer.Builder(context).build().apply{
  setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true);setHandleAudioBecomingNoisy(true)}}
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(player,lifecycle){
  val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_STOP)player.pause()}
  lifecycle.lifecycle.addObserver(o)
  onDispose{lifecycle.lifecycle.removeObserver(o);try{ResourceCleanup.all({player.release()})}catch(e:Exception){AppLog.error("Multitrack player cleanup failed",e)}}
 }
 var error by remember(file){mutableStateOf<String?>(null)}
 var posMs by remember(file){mutableStateOf(startMs)}
 // The spoken words and the frame helpers are declared before the loops that use them.
 fun say(text:String){view.announceForAccessibility(text)}
 fun frame()=transport.toFrame(player.currentPosition)
 fun stopHere(){player.pause();transport.stop(frame())}
 var scrubbing by remember(file){mutableStateOf(false)}
 DisposableEffect(player){
  val l=object:Player.Listener{override fun onPlayerError(e:androidx.media3.common.PlaybackException){error="Playback failed: "+PlaybackError.spoken(e.errorCodeName);AppLog.error("Multitrack playback failed",e)}}
  player.addListener(l);onDispose{player.removeListener(l)}
 }
 LaunchedEffect(player){
  try{player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.prepare();transport.moveCursor(transport.toFrame(startMs));player.seekTo(transport.toMs(transport.cursor))}
  catch(e:Exception){error="Playback could not start: "+(e.message ?: e.javaClass.simpleName)}
 }
 LaunchedEffect(player){while(true){
  posMs=player.currentPosition;onPosition(posMs)
  if(player.isPlaying){
   if(transport.atMixEnd(transport.toFrame(posMs))){player.pause();transport.stop(transport.toFrame(posMs));say("End of the mix, stopped at "+ClockFields.speak(transport.toMs(transport.mixEnd)))}
   else transport.nextJump(transport.toFrame(posMs))?.let{player.seekTo(transport.toMs(it))}}
  delay(50)}}
 LaunchedEffect(scrubbing){if(scrubbing){val w=transport.scrubWindow();player.seekTo(transport.toMs(w.first));player.play();delay(transport.toMs(w.last-w.first+1));player.pause();player.seekTo(transport.toMs(transport.cursor));scrubbing=false}}
 // The start and the end of the mix: the same one field and the same four boxes as the player, on this bar too.
 // The mix begins at the start and the file it renders ends at the end. The pair belongs to this open bar: it is not saved with
 // the project and it is forgotten when the bar closes.
 val mixKey=project.name+"|"+project.rate+"|"+project.durationFrames
 val totalMs=transport.toMs(project.durationFrames)
 val storedPair=project.mixPair
 var mixFromMs by remember(mixKey){mutableStateOf(transport.toMs(storedPair.first))}
 var mixToMs by remember(mixKey){mutableStateOf(transport.toMs(storedPair.second))}
 var boxes by remember{mutableStateOf("")}
 val startBoxesFocus=remember{FocusRequester()}
 val endBoxesFocus=remember{FocusRequester()}
 var focusBack by remember{mutableStateOf<FocusRequester?>(null)}
 LaunchedEffect(mixKey){
  if(totalMs>0L){transport.setMixStart(transport.toFrame(mixFromMs));transport.setMixEnd(transport.toFrame(mixToMs))}
 }
 fun applyPair(newFrom:Long,newTo:Long){
  transport.setMixStart(transport.toFrame(newFrom));transport.setMixEnd(transport.toFrame(newTo))
  mixFromMs=transport.toMs(transport.mixStart);mixToMs=transport.toMs(transport.mixEnd)
  // Saved with the project: the pair is part of his saved decisions.
  onMixPair(transport.mixStart,transport.mixEnd)
  val at=transport.toFrame(player.currentPosition)
  if(player.isPlaying && at>=transport.mixEnd){player.pause();transport.stop(at);say("End of the mix, stopped at "+ClockFields.speak(mixToMs))}
  else if(at<transport.mixStart || at>transport.mixEnd){transport.moveCursor(at);player.seekTo(transport.toMs(transport.cursor))}
 }
 val bounded=mixFromMs>0L || mixToMs<totalMs
 fun openBoxes(name:String){
  say(name+", "+ClockFields.speak(if(name=="Start") mixFromMs else mixToMs)+". "+
   (if(name=="Start") "Where the mix starts. Playback and the rendered file start there."
    else "Where the mix ends. Playback stops there, and the rendered file ends there too."))
  boxes=name
 }
 Column(Modifier.fillMaxWidth()){
  // The number counts from the start of the mix when a pair is set, and the line also says where that is in the file.
  Text("Player: "+label+". "+
   (if(bounded) MultitrackStatus.clock((transport.toFrame(posMs)-transport.mixStart).coerceAtLeast(0L),project.rate)+" from the start of the mix, "+
     MultitrackStatus.clock(transport.toFrame(posMs),project.rate)+" from the start of the file, of "
    else MultitrackStatus.clock(transport.toFrame(posMs),project.rate)+" of ")+
   MultitrackStatus.clock(project.durationFrames,project.rate)+
   (if(bounded) ". Mix from "+ClockFields.speak(mixFromMs)+" to "+ClockFields.speak(mixToMs) else ""))
  error?.let{Text(it)}
  Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.Top){
   ClockBoundField("Start",mixFromMs,
    check={ ClockFields.checkStart(it,mixToMs,totalMs) },
    onCommit={ ms -> applyPair(ms,mixToMs);say("Start of the mix, "+ClockFields.speak(mixFromMs)+". Playback starts there.") },
    announce={ say(it) },onOpenBoxes={ openBoxes("Start") },boxesFocus=startBoxesFocus,modifier=Modifier.width(170.dp))
   TextButton(onClick={if(player.playbackState==Player.STATE_ENDED){transport.moveCursor(transport.mixStart);player.seekTo(transport.toMs(transport.mixStart))};player.play();transport.playFromCursor()},modifier=Modifier.semantics{contentDescription="Play from here"}){Text("Play")}
   TextButton(onClick={stopHere();say(MultitrackStatus.spoken(transport.cursor,project,false))},modifier=Modifier.semantics{contentDescription="Stop where it is"}){Text("Stop")}
   TextButton(onClick={player.seekTo(transport.toMs(transport.playFromStopWithPreroll()));player.play()},modifier=Modifier.semantics{contentDescription="Play from last stop, two seconds earlier"}){Text("From last stop")}
   TextButton(onClick={transport.moveCursor(frame());player.seekTo(transport.toMs(transport.cursor));say("Cursor set at "+MultitrackStatus.clock(transport.cursor,project.rate))},modifier=Modifier.semantics{contentDescription="Put the cursor here"}){Text("Cursor here")}
   ClockBoundField("End",mixToMs,
    check={ ClockFields.checkEnd(it,mixFromMs,totalMs) },
    onCommit={ ms -> applyPair(mixFromMs,ms);say("End of the mix, "+ClockFields.speak(mixToMs)+". Playback stops there and the rendered file ends there.") },
    announce={ say(it) },onOpenBoxes={ openBoxes("End") },boxesFocus=endBoxesFocus,modifier=Modifier.width(170.dp))
   TextButton(onClick={transport.moveCursor(frame());scrubbing=true},enabled=!busy,modifier=Modifier.semantics{contentDescription="Hear a short loop around the cursor"}){Text("Scrub")}
   TextButton(onClick={try{val f=frame();transport.setLoopStart(f);say("Loop start set at "+ClockFields.speak(transport.toMs(f)))}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Set loop start here, between the start and the end of the mix"}){Text("Loop in")}
   TextButton(onClick={try{val f=frame();transport.setLoopEnd(f);say("Loop end set at "+ClockFields.speak(transport.toMs(f)))}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Set loop end here, between the start and the end of the mix"}){Text("Loop out")}
   TextButton(onClick={try{transport.setLoop(!transport.loopOn);say(if(transport.loopOn)"Region loop on" else "Region loop off")}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Region loop on or off"}){Text("Loop")}
   TextButton(onClick={say(MultitrackStatus.spoken(frame(),project,player.isPlaying))},modifier=Modifier.semantics{contentDescription="Say position, percent and muted and solo tracks"}){Text("Status")}
   TextButton(enabled=!busy,onClick={onUnmuteAll();say("All tracks unmuted. Render again to hear it.")},modifier=Modifier.semantics{contentDescription="Unmute all tracks"}){Text("Unmute all")}
   TextButton(enabled=!busy,onClick={onUnsoloAll();say("Solo cleared on all tracks. Render again to hear it.")},modifier=Modifier.semantics{contentDescription="Clear solo on all tracks"}){Text("Unsolo all")}
   TextButton(enabled=!busy,onClick={onToggleAb()},modifier=Modifier.semantics{contentDescription="Switch between with filters and without filters, same position"}){Text("A/B")}
  }
  if(boxes.isNotEmpty()) {
   val forStart = boxes=="Start"
   val boxes0 = boxes
   ClockBoxesDialog(
    name = boxes,
    ms = if(forStart) mixFromMs else mixToMs,
    check = { if(forStart) ClockFields.checkStart(it,mixToMs,totalMs) else ClockFields.checkEnd(it,mixFromMs,totalMs) },
    onApply = { ms ->
     if(forStart){ applyPair(ms,mixToMs);say("Start of the mix, "+ClockFields.speak(mixFromMs)+". Playback starts there.") }
     else { applyPair(mixFromMs,ms);say("End of the mix, "+ClockFields.speak(mixToMs)+". Playback stops there and the rendered file ends there.") }
    },
    onClose = {
     val ms=if(forStart) mixFromMs else mixToMs
     focusBack = if(forStart) startBoxesFocus else endBoxesFocus
     boxes=""
     say(boxes0+" of the mix is "+ClockFields.written(ms)+", "+ClockFields.speak(ms)+".")
    },
    announce = { say(it) })
  }
  LaunchedEffect(focusBack){ focusBack?.let{ runCatching { it.requestFocus() }; focusBack=null } }
 }
}
