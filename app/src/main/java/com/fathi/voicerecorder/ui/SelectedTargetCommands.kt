package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import java.util.UUID

/** One bottom-toolbar entry reaches the ordinary target commands without scrolling to its row. */
@Composable
internal fun SelectedTargetCommands(project:MultitrackProject,selection:MultitrackEdits.Selection,locked:Set<String>,onUpdate:(MultitrackProject)->Unit,onEq:(String,String)->Unit,onRemove:(String,String)->Unit,onDismiss:()->Unit){
 val track=project.tracks.singleOrNull{it.id in selection.tracks}.takeIf{selection.tracks.size==1 && selection.clips.isEmpty()}
 val clip=project.tracks.flatMap{it.clips}.singleOrNull{it.id in selection.clips}.takeIf{selection.clips.size==1 && selection.tracks.isEmpty()}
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
   var from by remember(c.id,c.frames){mutableStateOf("0s")};var until by remember(c.id,c.frames){mutableStateOf(TypedTimes.exact(c.frames,project.rate))}
   var split by remember(c.id,c.frames){mutableStateOf(TypedTimes.exact(c.frames/2,project.rate))}
   OutlinedTextField(value=from,onValueChange={from=it},label={Text("Trim start offset, seconds or ms like 1.5s or 250ms")},singleLine=true)
   OutlinedTextField(value=until,onValueChange={until=it},label={Text("Trim end offset, seconds or ms like 1.5s or 250ms")},singleLine=true)
   TextButton(enabled=parent.id !in locked,onClick={edit{project.trim(c.id,TypedTimes.parseFramesOrBare(from,project.rate),TypedTimes.parseFramesOrBare(until,project.rate))}}){Text("Apply trim, keep timeline position")}
   OutlinedTextField(value=split,onValueChange={split=it},label={Text("Split offset, seconds or ms like 1.5s or 250ms")},singleLine=true)
   TextButton(enabled=parent.id !in locked,onClick={edit{project.split(c.id,TypedTimes.parseFramesOrBare(split,project.rate),"c"+UUID.randomUUID().toString().replace("-",""))}}){Text("Split clip")}
   TextButton(onClick={onRemove("clip",c.id)}){Text("Remove clip decisions")}
  }
  issue?.let{Text(it,color=MaterialTheme.colorScheme.error)}
 }},confirmButton={TextButton(onClick=onDismiss){Text("Close commands")}})
}
