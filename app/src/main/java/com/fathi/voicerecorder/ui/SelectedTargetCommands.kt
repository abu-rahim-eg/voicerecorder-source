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
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import java.util.UUID

/** One bottom-toolbar entry reaches the ordinary target commands without scrolling to its row. */
@Composable
internal fun SelectedTargetCommands(project:MultitrackProject,selection:MultitrackEdits.Selection,locked:Set<String>,onUpdate:(MultitrackProject)->Unit,onEq:(String,String)->Unit,onRemove:(String,String)->Unit,onDismiss:()->Unit){
 val track=project.tracks.singleOrNull{it.id in selection.tracks}.takeIf{selection.tracks.size==1 && selection.clips.isEmpty()}
 val clip=project.tracks.flatMap{it.clips}.singleOrNull{it.id in selection.clips}.takeIf{selection.clips.size==1 && selection.tracks.isEmpty()}
 val view=LocalView.current
 var issue by remember{mutableStateOf<String?>(null)}
 fun edit(action:()->MultitrackProject){try{onUpdate(action());issue=null}catch(e:Exception){issue=e.message ?: "Edit refused"}}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Selected target commands")},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
  Text("Decisions only. Originals stay unchanged. Use the fixed movement controls for positions, ripple, reorder and transfer. Multiple selections can move together; select one target for individual sound or trim settings.")
  track?.let{t->
   fun change(value:MultitrackProject.Track)=project.copy(tracks=project.tracks.map{if(it.id==t.id)value else it})
   Text("Track: "+t.name)
   OutlinedTextField(value=t.name,onValueChange={name->edit{change(t.copy(name=name))}},singleLine=true,label={Text("Track name")})
   BypassControl("Mute selected track",t.muted){edit{change(t.copy(muted=it))}}
   BypassControl("Solo selected track",t.solo){edit{change(t.copy(solo=it))}}
   EffectValueControl("Track gain",t.gainDb.toInt(),-120..30," dB",true){edit{change(t.copy(gainDb=it.toDouble()))}}
   EffectValueControl("Track balance",(t.pan*100).toInt(),-100..100," percent",true){edit{change(t.copy(pan=it/100.0))}}
   TextButton(onClick={onEq("track",t.id)}){Text("Equalizer")}
   TextButton(onClick={onRemove("track",t.id)}){Text("Remove track decisions")}
  }
  clip?.let{c->
   val parent=project.tracks.single{t->t.clips.any{it.id==c.id}}
   fun change(value:MultitrackProject.Clip)=project.copy(tracks=project.tracks.map{t->t.copy(clips=t.clips.map{if(it.id==c.id)value else it})})
   Text(SpokenRefs.clip(project,c.id)+" in "+parent.name)
   BypassControl("Mute selected clip",c.muted){edit{change(c.copy(muted=it))}}
   EffectValueControl("Clip gain",c.gainDb.toInt(),-120..30," dB",true){edit{change(c.copy(gainDb=it.toDouble()))}}
   TextButton(onClick={onEq("clip",c.id)}){Text("Equalizer")}
   val lengthMs=Math.round(c.frames*1000.0/project.rate)
   var from by remember(c.id,c.frames){mutableStateOf(0L)};var until by remember(c.id,c.frames){mutableStateOf(lengthMs)}
   var split by remember(c.id,c.frames){mutableStateOf(lengthMs/2)}
   HundredthsField("Trim start offset",from,{v->when{v<0L->"An offset cannot be negative.";v>=lengthMs->"The clip is only "+SpokenTime.length(lengthMs)+" long.";else->null}},{from=it},{view.announceForAccessibility(it)})
   HundredthsField("Trim end offset",until,{v->when{v<=0L->"The end offset must be more than nothing.";v>lengthMs->"The clip is only "+SpokenTime.length(lengthMs)+" long.";else->null}},{until=it},{view.announceForAccessibility(it)})
   TextButton(enabled=parent.id !in locked,onClick={edit{project.trim(c.id,TrimPlan.msToFrames(from,project.rate),TrimPlan.msToFrames(until,project.rate))}}){Text("Apply trim, keep timeline position")}
   HundredthsField("Split offset",split,{v->when{v<=0L->"The split must be after the start.";v>=lengthMs->"The split must be before the end.";else->null}},{split=it},{view.announceForAccessibility(it)})
   TextButton(enabled=parent.id !in locked,onClick={edit{project.split(c.id,TrimPlan.msToFrames(split,project.rate),"c"+UUID.randomUUID().toString().replace("-",""))}}){Text("Split clip")}
   TextButton(onClick={onRemove("clip",c.id)}){Text("Remove clip decisions")}
  }
  issue?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
 }},confirmButton={TextButton(onClick=onDismiss){Text("Close commands")}})
}
