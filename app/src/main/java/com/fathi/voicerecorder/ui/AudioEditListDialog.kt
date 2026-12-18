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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.io.File
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

@Composable
internal fun AudioEditListDialog(initial:AudioEditList,rate:Int,onApply:(AudioEditList)->Unit,onDismiss:()->Unit,persistentSource:AudioArrangementJournal.Source?=null){
 var plan by remember{mutableStateOf(initial)};var history by remember{mutableStateOf(AudioArrangementHistory(initial))}
 var historyVersion by remember{mutableStateOf(0)}
 var selected by remember{mutableStateOf(0)};var fromMs by remember{mutableStateOf(0L)};var untilMs by remember{mutableStateOf(Math.round(initial.segments[0].frames*1000.0/rate))};var splitMs by remember{mutableStateOf(Math.round(initial.segments[0].frames*500.0/rate))}
 val view=LocalView.current;val context=LocalContext.current;val scope=rememberCoroutineScope()
 var busy by remember{mutableStateOf(persistentSource!=null)}
 var diskSnapshot by remember{mutableStateOf<AudioArrangementHistory.Snapshot?>(null)}
 var replacePrompt by remember{mutableStateOf(false)}
 var recovered by remember{mutableStateOf<AudioArrangementHistory.Snapshot?>(null)}
 var diskReady by remember{mutableStateOf(persistentSource==null)}
 var issue by remember{mutableStateOf<String?>(null)}
 var feedback by remember{mutableStateOf<String?>(null)}
 fun select(index:Int){selected=index;history.select(index);fromMs=0L;untilMs=Math.round(plan.segments[index].frames*1000.0/rate);splitMs=Math.round(plan.segments[index].frames*500.0/rate)}
 LaunchedEffect(persistentSource){
  if(persistentSource!=null)try{
   recovered=withContext(Dispatchers.IO){check(DraftJournal.identity(File(persistentSource.original.path))==persistentSource.original){"Original changed; history unavailable"};AudioArrangementJournal.load(context.filesDir,persistentSource)}
   diskSnapshot=recovered;diskReady=true
  }catch(e:CancellationException){throw e}catch(e:Exception){issue="History unavailable. "+e.message;diskReady=false}finally{busy=false}
 }
 fun change(label:String,action:(AudioArrangementHistory)->Unit):Boolean {
  if(busy || !diskReady || recovered!=null)return false
  busy=true
  scope.launch{try{
   val candidate=AudioArrangementHistory.restore(history.snapshot());action(candidate)
   if(persistentSource!=null)withContext(Dispatchers.IO){
    check(DraftJournal.identity(File(persistentSource.original.path))==persistentSource.original){"Original changed; edit not applied"}
    AudioArrangementJournal.save(context.filesDir,persistentSource,candidate.snapshot(),expected=diskSnapshot,checkExisting=true)
   }
   if(persistentSource!=null)diskSnapshot=candidate.snapshot()
   history=candidate;historyVersion++;plan=candidate.current.plan;select(candidate.current.selected);recovered=null;issue=null
   val message=label+". "+AudioEditListReadout.rows(plan)[selected].describe(rate);feedback=message;view.announceForAccessibility(message)
  }catch(e:CancellationException){throw e}catch(e:Exception){issue=e.message ?: "Invalid edit";view.announceForAccessibility("Edit not applied. "+issue)}finally{busy=false}}
  return true
 }
 fun edit(label:String,index:Int=selected,nextIndex:Int=index,action:()->AudioEditList):Boolean = change(label){candidate->val next=action();candidate.commit(next,nextIndex.coerceIn(next.segments.indices))}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Non-destructive audio arrangement")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
  Text("Source audio is unchanged. Segments point into the source and play in list order. Split, trim, delete, duplicate and reorder decisions do not encode audio. Previews decode/render privately; final compressed export encodes once. This is not the compressed-frame-copy optimization. No fades/overlaps or generated silence here.")
  Text(if(persistentSource==null)"Session history only." else "Private draft history persists after close or interruption: 100 changes, 8 MiB per original, 64 originals, 64 MiB total. No audio or filters stored. Use arrangement applies the current draft. Close keeps its saved history without applying it. Limits stop edits instead of deleting history.")
  recovered?.let{saved->
   Text("Saved draft available: "+counted(saved.current.plan.segments.size,"segment")+", about ${SpokenTime.position(saved.current.plan.frames,rate)}. Explicit restore only. Restore it or explicitly start a fresh draft before editing.")
   TextButton(enabled=!busy && diskReady,onClick={history=AudioArrangementHistory.restore(saved);historyVersion++;plan=history.current.plan;select(history.current.selected);recovered=null;feedback="Saved draft and undo/redo restored";view.announceForAccessibility(feedback)}){Text("Restore saved draft with undo / redo")}
   TextButton(enabled=!busy && diskReady,onClick={replacePrompt=true}){Text("Start a fresh draft instead")}
  }
  if(busy)Text("Checking or saving private decision history")
  Text("$rate Hz, "+SpokenTime.position(plan.frames,rate)+" long, "+counted(plan.segments.size,"segment"))
  AudioEditListReadout.rows(plan).forEach{i->
   val index=i.index
   TextButton(enabled=!busy && diskReady,modifier=Modifier.semantics{
    this.selected=index==selected
    contentDescription=i.describe(rate)
    customActions=buildList{
     add(CustomAccessibilityAction("Select segment"){select(index);true})
     if(index==selected)add(CustomAccessibilityAction("Split at numeric offset field"){edit("Segment split",index){plan.split(index,TrimPlan.msToFrames(splitMs,rate))}})
     if(plan.segments.size<10000)add(CustomAccessibilityAction("Duplicate segment"){edit("Segment duplicated",index,index+1){plan.duplicate(index)}})
     if(plan.segments.size>1)add(CustomAccessibilityAction("Delete segment decisions"){edit("Segment decisions deleted; source unchanged",index){plan.remove(index)}})
     if(index>0)add(CustomAccessibilityAction("Move segment earlier"){edit("Segment moved earlier",index,index-1){plan.move(index,-1)}})
     if(index<plan.segments.lastIndex)add(CustomAccessibilityAction("Move segment later"){edit("Segment moved later",index,index+1){plan.move(index,1)}})
    }
   },onClick={select(index)}){Text((if(index==selected)"Selected: " else "")+i.describe(rate))}
  }
  HundredthsField("Split offset in the selected segment",splitMs,{v->val len=Math.round(plan.segments[selected].frames*1000.0/rate);when{v<=0L->"The split must be after the start.";v>=len->"The split must be before the end.";else->null}},{splitMs=it},{view.announceForAccessibility(it)})
  TextButton(enabled=!busy && diskReady,onClick={edit("Segment split"){plan.split(selected,TrimPlan.msToFrames(splitMs,rate))}}){Text("Split segment")}
  HundredthsField("Trim start offset",fromMs,{v->if(v<0L)"An offset cannot be negative." else null},{fromMs=it},{view.announceForAccessibility(it)})
  HundredthsField("Trim end offset",untilMs,{v->val len=Math.round(plan.segments[selected].frames*1000.0/rate);when{v<=0L->"The end offset must be more than nothing.";v>len->"The segment is only "+SpokenTime.length(len)+" long.";else->null}},{untilMs=it},{view.announceForAccessibility(it)})
  TextButton(enabled=!busy && diskReady,onClick={edit("Segment trimmed"){plan.trim(selected,TrimPlan.msToFrames(fromMs,rate),TrimPlan.msToFrames(untilMs,rate))}}){Text("Keep selected range")}
  Row{
   TextButton(enabled=!busy && diskReady && selected>0,onClick={edit("Segment moved earlier",nextIndex=selected-1){plan.move(selected,-1)}}){Text("Move earlier")}
   TextButton(enabled=!busy && diskReady && selected<plan.segments.lastIndex,onClick={edit("Segment moved later",nextIndex=selected+1){plan.move(selected,1)}}){Text("Move later")}
  }
  TextButton(enabled=!busy && diskReady && plan.segments.size<10000,onClick={edit("Segment duplicated",nextIndex=selected+1){plan.duplicate(selected)}}){Text("Duplicate segment")}
  TextButton(enabled=!busy && diskReady && plan.segments.size>1,onClick={edit("Segment decisions deleted; source unchanged"){plan.remove(selected)}}){Text("Delete segment decisions")}
  Text("Undo / redo: up to 100 changes. Revision $historyVersion. Selection is saved with the next edit.")
  TextButton(enabled=!busy && diskReady && history.canUndo,onClick={change("Arrangement change undone"){it.undo()}}){Text("Undo arrangement change")}
  TextButton(enabled=!busy && diskReady && history.canRedo,onClick={change("Arrangement change redone"){it.redo()}}){Text("Redo arrangement change")}
  feedback?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  issue?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
 }},confirmButton={TextButton(enabled=!busy && diskReady && recovered==null,onClick={onApply(plan)}){Text("Use arrangement")}},dismissButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close without applying")}})
 if(replacePrompt)AlertDialog(onDismissRequest={replacePrompt=false},title={Text("Replace saved draft history?")},text={Text("The first new edit replaces this original's saved draft and its undo/redo. No audio or named snapshots are deleted. Closing now without editing leaves the saved draft intact.")},confirmButton={TextButton(onClick={recovered=null;replacePrompt=false;feedback="Fresh draft selected; saved history changes only on next edit"}){Text("Use current arrangement as fresh draft")}},dismissButton={TextButton(onClick={replacePrompt=false}){Text("Keep saved draft")}})
}
