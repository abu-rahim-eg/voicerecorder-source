package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
import java.io.File

/** Target is explicit. This never captures microphone audio or applies another window's draft.
 * rate and channels are optional: when known, the row drops filters that could not run on that file. */
@Composable
internal fun EffectsEntryStrip(target:String,enabled:Boolean=true,kinds:List<OrderedAudioEffects.Kind> = QuickFilters.DEFAULT,onCustomize:(()->Unit)?=null,rate:Int?=null,channels:Int?=null,onOpen:(OrderedAudioEffects.Kind?)->Unit){
 val shown=QuickFilters.usable(kinds,rate,channels)
 val hidden=kinds.filterNot{it in shown}
 Text("Tools for: "+target)
 if(hidden.isNotEmpty())Text("Hidden here because this file cannot run them: "+hidden.joinToString(", "){it.label})
 Row(androidx.compose.ui.Modifier.horizontalScroll(rememberScrollState())) {
  shown.forEach{k->
   TextButton(enabled=enabled,onClick={onOpen(k)}){Text(k.label+" / settings")}
  }
  TextButton(enabled=enabled,onClick={onOpen(null)}){Text("All filters")}
  onCustomize?.let{c->TextButton(enabled=enabled,onClick=c){Text("Customize quick filters")}}
 }
}

@Composable
internal fun FileEffectsStrip(file:File?,enabled:Boolean=true,beforeOpen:()->Unit={}){
 var request by remember(file){mutableStateOf<List<OrderedAudioEffects.Kind>?>(null)}
 val header=remember(file){file?.let{runCatching{WavIO.read(it)}.getOrNull()}}
 EffectsEntryStrip(file?.name?.let{"original input "+it} ?: "no input selected",enabled && file!=null,rate=header?.sampleRate,channels=header?.channels){kind->beforeOpen();request=kind?.let{listOf(it)} ?: emptyList()}
 if(file==null)Text("Select an audio file to preview and save these tools. No microphone recording is started.")
 else {
  LoudnessSummaryControl(file,enabled)
  Text("Tools open on this window's original input, not its unsaved result. Preview first, then save a separate WAV.")
  request?.let{kinds->OrderedFileEntryDialog(Recording(file,file.name,file.length(),file.lastModified(),file.extension,0),kinds){request=null}}
 }
}
