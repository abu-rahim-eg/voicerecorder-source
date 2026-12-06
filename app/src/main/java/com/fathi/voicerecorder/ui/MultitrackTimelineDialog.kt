package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

@Composable
internal fun MultitrackTimelineDialog(project:MultitrackProject,selectedClip:String?=null,onTools:((OrderedAudioEffects.Kind?)->Unit)?=null,onDismiss:()->Unit){
 var index by remember(project,selectedClip){mutableStateOf(selectedClip?.let{ProjectFramePosition.pageFor(project,it)} ?: 0)}
 val page=remember(project,index){MultitrackTimeline.page(project,index)}
 val view=LocalView.current
 AlertDialog(onDismissRequest=onDismiss,title={Text("Audio-first project timeline")},text={Column(Modifier.heightIn(max=520.dp)){
  onTools?.let{EffectsEntryStrip(if(selectedClip==null)"project master" else "clip "+selectedClip,onOpen=it)}
  Text("Read with your screen reader. Each clip has one ordered text description. Read buttons announce text through accessibility, without starting audio playback.")
  selectedClip?.let{Text("Selected clip: "+it+". Its page is opened; use Read clip descriptions to review the surrounding timeline.")}
  Text("Page ${index+1} of ${page.pages}",Modifier.semantics{heading()})
  LazyColumn(Modifier.weight(1f,fill=false)){
   item{Text(page.title);TextButton(onClick={view.announceForAccessibility(page.title)}){Text("Read project summary")}}
   if(page.rows.isEmpty())item{Text("No clips in this project")}
   itemsIndexed(page.rows){row,text->Column(Modifier.padding(vertical=8.dp)){
    Text(text,Modifier.semantics(mergeDescendants=true){})
    TextButton(onClick={view.announceForAccessibility(text)}){Text("Read clip ${index*25+row+1} description")}
   }}
  }
  Row{TextButton(enabled=index>0,onClick={index--}){Text("Previous page")};TextButton(enabled=index+1<page.pages,onClick={index++}){Text("Next page")}}
 }},confirmButton={TextButton(onClick=onDismiss){Text("Return to editor")}})
}
