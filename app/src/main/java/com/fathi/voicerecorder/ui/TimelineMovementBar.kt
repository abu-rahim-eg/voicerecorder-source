package com.fathi.voicerecorder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import java.util.Locale

/** Fixed outside the timeline scroller. Selection and edit-mode choices are session-only. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TimelineMovementBar(project:MultitrackProject,selection:MultitrackEdits.Selection,locked:Set<String>,enabled:Boolean,canUndo:Boolean,step:TimelineMovement.Step,onStep:(TimelineMovement.Step)->Unit,ripple:MultitrackEdits.Ripple,onRipple:(MultitrackEdits.Ripple)->Unit,
 onMove:(Long,MultitrackEdits.Ripple,Long?)->TimelineMovement.Report?,onClear:()->Unit,onUndo:()->Unit,onCommands:()->Unit,onFilters:()->Unit,onDescribe:()->Unit,onLock:()->Unit,onReorder:(Int)->Unit,onTransfer:(String,Boolean)->Unit){
 var snap by remember{mutableStateOf(false)};var choosing by remember{mutableStateOf(false)}
 var transfer by remember{mutableStateOf(false)};var text by remember{mutableStateOf("1")}
 val unit=TimelineMovement.Unit.MILLISECONDS;var issue by remember{mutableStateOf<String?>(null)}
 val view=LocalView.current
 val selected=selection.tracks.isNotEmpty() || selection.clips.isNotEmpty()
 fun move(direction:Int){
  val frames=step.frames(project.rate)
  onMove(if(direction<0)-frames else frames,ripple,if(snap)maxOf(1L,project.rate/100L)else null)?.let{report->
   val label="Moved "+SpokenTime.positionFromMilliseconds(Math.round(report.deltaMilliseconds))+". "+String.format(Locale.US,"%.1f",report.percentage ?: 0.0)+" percent of reference project. New start "+SpokenTime.count(Math.round(report.startMilliseconds))
   view.announceForAccessibility(label)
  }
 }
 Surface(tonalElevation=3.dp,modifier=Modifier.semantics{
  customActions=listOf(
   CustomAccessibilityAction("Move selection earlier by "+spokenSize(step)){if(enabled && selected){move(-1);true}else false},
   CustomAccessibilityAction("Move selection later by "+spokenSize(step)){if(enabled && selected){move(1);true}else false},
   CustomAccessibilityAction("Choose move size, currently "+spokenSize(step)){if(enabled){choosing=true;true}else false},
   CustomAccessibilityAction("Ripple "+MultitrackEdits.spoken(ripple)+", change it"){if(enabled){onRipple(MultitrackEdits.Ripple.values()[(ripple.ordinal+1)%3]);true}else false},
   CustomAccessibilityAction("Snap "+if(snap)"on" else "off"+", change it"){if(enabled){snap=!snap;view.announceForAccessibility("Snap "+if(snap)"on, 10 milliseconds, clip and loop edges" else "off");true}else false},
   CustomAccessibilityAction("Undo"){if(enabled && canUndo){onUndo();true}else false},
   CustomAccessibilityAction("Clear selection"){if(enabled && selected){onClear();true}else false},
   CustomAccessibilityAction("Describe selection"){if(enabled && selected){onDescribe();true}else false},
   CustomAccessibilityAction("Lock or unlock movement"){if(enabled && selected){onLock();true}else false}
  )
 }){Column(Modifier.fillMaxWidth()){
  Text("Selected: "+counted(selection.tracks.size,"track")+", "+clipCount(selection.clips.size)+". Movement modes and locks are session-only.")
  Text("Hold-drag uses the chosen step per 24 dp, not a waveform scale. Ripple shifts later starts; overlapping clips are not trimmed.")
  Text("Movement-locked tracks: "+project.tracks.filter{it.id in locked}.joinToString{it.name}.ifEmpty{"none"})
  Row(Modifier.horizontalScroll(rememberScrollState())){
   EffectStepButton("<","Move selection left",enabled && selected){move(-1)}
   Box(Modifier.minimumInteractiveComponentSize().combinedClickable(enabled=enabled,onClick={choosing=true},onLongClick={choosing=true},onLongClickLabel="Choose movement step").semantics{role=Role.Button;contentDescription="Move size, "+spokenSize(step)+". Tap or hold to choose"}){Text("Move size: "+spokenSize(step))}
   EffectStepButton(">","Move selection right",enabled && selected){move(1)}
   TextButton(enabled=enabled,onClick={onRipple(MultitrackEdits.Ripple.values()[(ripple.ordinal+1)%3])}){Text("Ripple "+MultitrackEdits.spoken(ripple))}
   TextButton(enabled=enabled,onClick={snap=!snap}){Text("Snap "+if(snap)"on, 10 milliseconds, clip and loop edges" else "off")}
   TextButton(enabled=enabled && canUndo,onClick=onUndo){Text("Undo")}
   TextButton(enabled=enabled && selected,onClick=onClear){Text("Clear selection")}
  }
  Row(Modifier.horizontalScroll(rememberScrollState())){
   TextButton(enabled=enabled && selected,onClick=onCommands){Text("Target commands")}
   TextButton(enabled=enabled && selected,onClick=onFilters){Text("Filters")}
   TextButton(enabled=enabled && selected,onClick=onDescribe){Text("Describe")}
   TextButton(enabled=enabled && selected,onClick=onLock){Text("Movement lock / unlock")}
   TextButton(enabled=enabled && selection.tracks.size==1 && selection.clips.isEmpty(),onClick={onReorder(-1)}){Text("Track up")}
   TextButton(enabled=enabled && selection.tracks.size==1 && selection.clips.isEmpty(),onClick={onReorder(1)}){Text("Track down")}
   TextButton(enabled=enabled && selected,onClick={transfer=true}){Text("Transfer selection")}
  }
 }}
 if(choosing)AlertDialog(onDismissRequest={choosing=false},title={Text("Movement step")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){
  Text("Steps are in hundredths: ten milliseconds a step. Milliseconds round to the nearest sample. Hold left/right to repeat until release. Snap may alter actual movement; announcements report actual movement.")
  TimelineMovement.millisecondPresets.forEach{value->TextButton(onClick={onStep(TimelineMovement.Step(value,unit));choosing=false},modifier=Modifier.semantics{contentDescription=spokenSize(TimelineMovement.Step(value,unit))}){Text(spokenSize(TimelineMovement.Step(value,unit)))}}
  OutlinedTextField(value=text,onValueChange={text=it},singleLine=true,label={Text(if(unit==TimelineMovement.Unit.MILLISECONDS)"Custom step, a whole number of hundredths" else "Custom step, a whole number of frames")})
  issue?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
 }},confirmButton={TextButton(onClick={
   val typed=text.trim().toLongOrNull()
   if(typed==null || typed<=0L){issue=if(unit==TimelineMovement.Unit.MILLISECONDS)"Type a whole number of hundredths, 10 or more, for example 20. A hundred of them make one second." else "Type a whole number of frames, 1 or more."}
   else if(unit==TimelineMovement.Unit.MILLISECONDS && typed%10L!=0L){issue="A move size is a whole number of hundredths: ten milliseconds, twenty, thirty. One-millisecond steps are gone."}
   else try{val candidate=TimelineMovement.Step(typed,unit);candidate.frames(project.rate);onStep(candidate);choosing=false;issue=null;view.announceForAccessibility("Move size "+spokenSize(candidate))}catch(e:Exception){issue=if(unit==TimelineMovement.Unit.MILLISECONDS)"That step is too large. Type a smaller whole number of hundredths." else "That step is too large. Type a smaller whole number of frames."}
  }){Text("Use this size")}},dismissButton={TextButton(onClick={choosing=false}){Text("Cancel")}})
 if(transfer)AlertDialog(onDismissRequest={transfer=false},title={Text("Transfer selection to track")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){
  Text("Choose keep start times, or start at the cursor: the earliest clip starts at the cursor and the others keep their gaps. Source audio is kept. Locked tracks are refused. Overlaps are allowed and spoken.")
  project.tracks.forEach{track->
   TextButton(enabled=track.id !in locked,onClick={onTransfer(track.id,false);transfer=false},modifier=Modifier.semantics{contentDescription="Move selection to track "+track.name+", keep start times"}){Text(track.name+", keep start times")}
   TextButton(enabled=track.id !in locked,onClick={onTransfer(track.id,true);transfer=false},modifier=Modifier.semantics{contentDescription="Move selection to track "+track.name+", first clip starts at the cursor"}){Text(track.name+", start at the cursor")}
  }
 }},confirmButton={TextButton(onClick={transfer=false}){Text("Close")}})
}

/** The size the way the rest of the program speaks a time: 1 millisecond, 20 milliseconds, 1 second. */
internal fun spokenSize(step: TimelineMovement.Step): String =
 if(step.unit==TimelineMovement.Unit.MILLISECONDS) SpokenTime.position(step.value,1000) else step.value.toString()+" frames"
