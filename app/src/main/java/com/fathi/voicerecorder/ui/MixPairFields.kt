package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.ClockFields

/** The start and the end of the mix, on screen whether or not a rendered preview is showing.
 * With a project open the values come from the project and its length; with no audio they are still shown and read as zero.
 * onApply returns the values that were actually stored, so the announcement matches where the marker landed. */
@Composable
internal fun MixPairFields(fromMs:Long,toMs:Long,totalMs:Long,onApply:(Long,Long)->Pair<Long,Long>,say:(String)->Unit){
 var boxes by remember{mutableStateOf("")}
 val startFocus=remember{FocusRequester()}
 val endFocus=remember{FocusRequester()}
 var focusBack by remember{mutableStateOf<FocusRequester?>(null)}
 fun openBoxes(name:String){
  say(name+", "+ClockFields.speak(if(name=="Start") fromMs else toMs)+". "+
   (if(name=="Start") "Where the mix starts. Playback and the rendered file start there."
    else "Where the mix ends. Playback stops there, and the rendered file ends there too."))
  boxes=name
 }
 Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.Top){
  ClockBoundField("Start",fromMs,
   check={ ClockFields.checkStart(it,toMs,totalMs) },
   onCommit={ ms->val applied=onApply(ms,toMs);say("Start of the mix, "+ClockFields.speak(applied.first)+". Playback starts there.") },
   announce={ say(it) },onOpenBoxes={ openBoxes("Start") },boxesFocus=startFocus,modifier=Modifier.width(170.dp))
  ClockBoundField("End",toMs,
   check={ ClockFields.checkEnd(it,fromMs,totalMs) },
   onCommit={ ms->val applied=onApply(fromMs,ms);say("End of the mix, "+ClockFields.speak(applied.second)+". Playback stops there and the rendered file ends there.") },
   announce={ say(it) },onOpenBoxes={ openBoxes("End") },boxesFocus=endFocus,modifier=Modifier.width(170.dp))
 }
 if(boxes.isNotEmpty()){
  val forStart=boxes=="Start"
  val boxes0=boxes
  ClockBoxesDialog(
   name = boxes,
   ms = if(forStart) fromMs else toMs,
   check = { if(forStart) ClockFields.checkStart(it,toMs,totalMs) else ClockFields.checkEnd(it,fromMs,totalMs) },
   onApply = { ms ->
    if(forStart){ val applied=onApply(ms,toMs);say("Start of the mix, "+ClockFields.speak(applied.first)+". Playback starts there.") }
    else { val applied=onApply(fromMs,ms);say("End of the mix, "+ClockFields.speak(applied.second)+". Playback stops there and the rendered file ends there.") }
   },
   onClose = {
    val ms=if(forStart) fromMs else toMs
    focusBack = if(forStart) startFocus else endFocus
    boxes=""
    say(boxes0+" of the mix is "+ClockFields.written(ms)+", "+ClockFields.speak(ms)+".")
   },
   announce = { say(it) })
 }
 LaunchedEffect(focusBack){ focusBack?.let{ runCatching { it.requestFocus() }; focusBack=null } }
}

/** Shown when no rendered preview exists yet, so the pair is never off screen. With no project there is nothing to store. */
@Composable
internal fun MixPairRow(project:com.fathi.voicerecorder.MultitrackProject?,onUpdate:(com.fathi.voicerecorder.MultitrackProject)->Unit,say:(String)->Unit){
 val rate=project?.rate ?: 48000
 val pair=project?.mixPair ?: (0L to 0L)
 val total=project?.let{it.durationFrames*1000L/it.rate} ?: 0L
 MixPairFields(pair.first*1000L/rate,pair.second*1000L/rate,total,{from,to->
  val cur=project
  if(cur==null) 0L to 0L
  else {
   val fromFrame=(from*cur.rate/1000L).coerceIn(0L,cur.durationFrames)
   val toFrame=(to*cur.rate/1000L).coerceIn(0L,cur.durationFrames)
   onUpdate(cur.copy(mixStartFrame=fromFrame,mixEndFrame=toFrame))
   (fromFrame*1000L/cur.rate) to (toFrame*1000L/cur.rate)
  }
 },say)
}
