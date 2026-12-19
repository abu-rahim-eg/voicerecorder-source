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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
@Composable
internal fun AudioBatchDialog(recordings:List<Recording>,onDismiss:()->Unit){
 val context=LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 val choices=remember{recordings.toList()}
 var selected by remember{mutableStateOf<Set<String>>(emptySet())}
 var chain by remember{mutableStateOf(OrderedAudioEffects())};var editing by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)};var accepted by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf("Choose files, review common filters, then start.")}
 var results by remember{mutableStateOf<List<AudioBatch.Result>>(emptyList())}
 var job by remember{mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 DisposableEffect(Unit){onDispose{latest.value?.cancel()}}
 if(editing){OrderedEffectsEditor("Common batch filter list",chain,onApply={chain=it;editing=false;accepted=false},onDismiss={editing=false});return}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Batch processing")},text={Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState())){
  Text("Up to 100 selected library files, one after another, one frozen common filter list. Outputs are separate WAV float32 copies at each input's decoded rate and mono/stereo channels. No hidden resampling or downmix. Unsupported format/model rate fails that file and continues. Originals unchanged.")
  Text("This batch runs while this window is open, not a durable background job. Closing the screen cancels remaining work; completed copies stay. No crash resume. Temporary decode/effects may need substantial disk space. Compressed decoder may supply 16-bit precision, no restored detail.")
  Text("Selected: "+counted(selected.size,"file")+". Common filters: "+counted(chain.items.size,"filter"))
  if(!busy)choices.forEach{rec->BypassControl(rec.name,rec.file.absolutePath in selected){checked->selected=if(checked)selected+rec.file.absolutePath else selected-rec.file.absolutePath;accepted=false}}
  TextButton(enabled=!busy,onClick={editing=true}){Text("Edit common ordered filters")}
  BypassControl("I reviewed selected files, common filters and separate float WAV output",accepted,!busy){accepted=it}
  Text(status, modifier = Modifier.semantics{liveRegion=LiveRegionMode.Polite})
  results.forEach{r->Text(r.name+": "+(r.destination?.let{"Saved "+File(it).name} ?: "Failed: "+r.failure))}
  if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel remaining batch")}
 }},confirmButton={TextButton(enabled=!busy && accepted && selected.size in 1..100,onClick={
  val files=choices.filter{it.file.absolutePath in selected}.map{it.file};val frozen=OrderedEffectsFile.encode(chain);busy=true;results=emptyList();status="Freezing selected source identities"
  job=scope.launch{try{
   withContext(Dispatchers.IO){val c=currentCoroutineContext();val cancel={!c.isActive};val inputs=AudioBatch.freeze(files,cancel);val effects=OrderedEffectsFile.decode(frozen)
    val root=File(context.cacheDir,"batch_"+UUID.randomUUID()).apply{check(mkdirs())}
    try{AudioBatch.run(inputs,root,RecorderService.recordingsDir(),cancel,progress={n,result->
     scope.launch{results=results+result;status="Completed "+n+" of "+inputs.size;view.announceForAccessibility(status+". "+result.name+if(result.failure==null)" saved" else " failed")}
    }){source,work,stop->
     val direct=runCatching{WavIO.read(source)}.isSuccess
     var session:PrivateAudioEditing.Session?=null
     try{val input=if(direct)source else PrivateAudioEditing.open(source,work,stop).also{session=it}.input
      OrderedEffectsRender.renderWithProgress(context,input,work,effects,{},stop).use{draft->
       val output=File(work,"rendered.wav");draft.saveAs(output,stop);session?.verify(stop);output
      }
     }finally{session?.close()}
    }}finally{DraftWorkspace.remove(root)}
   };status="Batch complete. See each file's result.";view.announceForAccessibility(status)
  }catch(e:CancellationException){status="Batch cancelled. Completed copies retained.";view.announceForAccessibility(status)}catch(e:Exception){status=e.message ?: "Batch failed";view.announceForAccessibility(status);AppLog.error("Batch failed",e)}finally{busy=false}}
 }){Text("Start reviewed batch")}},dismissButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close")}})
}
