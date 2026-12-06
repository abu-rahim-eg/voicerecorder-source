package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
import java.io.File

/** Target is explicit. This never captures microphone audio or applies another window's draft. */
@Composable
internal fun EffectsEntryStrip(target:String,enabled:Boolean=true,kinds:List<OrderedAudioEffects.Kind> = QuickFilters.DEFAULT,onCustomize:(()->Unit)?=null,onOpen:(OrderedAudioEffects.Kind?)->Unit){
 Text("Tools for: "+target)
 Row(androidx.compose.ui.Modifier.horizontalScroll(rememberScrollState())) {
  kinds.forEach{k->
   TextButton(enabled=enabled,onClick={onOpen(k)}){Text(k.label+" / settings")}
  }
  TextButton(enabled=enabled,onClick={onOpen(null)}){Text("All filters")}
  onCustomize?.let{c->TextButton(enabled=enabled,onClick=c){Text("Customize quick filters")}}
 }
}

@Composable
internal fun FileEffectsStrip(file:File?,enabled:Boolean=true,beforeOpen:()->Unit={}){
 var request by remember(file){mutableStateOf<List<OrderedAudioEffects.Kind>?>(null)}
 EffectsEntryStrip(file?.name?.let{"original input "+it} ?: "no input selected",enabled && file!=null){kind->beforeOpen();request=kind?.let{listOf(it)} ?: emptyList()}
 if(file==null)Text("Select an audio file to preview and save these tools. No microphone recording is started.")
 else {
  LoudnessSummaryControl(file,enabled)
  Text("Tools open on this window's original input, not its unsaved result. Preview first, then save a separate WAV.")
  request?.let{kinds->OrderedFileEntryDialog(Recording(file,file.name,file.length(),file.lastModified(),file.extension,0),kinds){request=null}}
 }
}
