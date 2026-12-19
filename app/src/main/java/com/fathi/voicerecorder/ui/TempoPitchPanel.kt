package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
/**
 * Tempo and pitch window. Writes a new numbered copy (WAV, FLAC or MP3); the source is never changed. Sonic is the only engine.
 * Keep pitch ON: tempo changes speed only (Sonic speed) and pitch is separate. OFF: tape style (Sonic rate), speed and voice height together.
 * Preview: a checkbox "Preview with changes" decides what Play plays: checked, the edited sound with the current settings; unchecked, the original.
 * Last values are remembered globally in app settings.
 */
@Composable
internal fun TempoPitchPanel(file:File,positionMs:Long?=null){
 val context=androidx.compose.ui.platform.LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 val store=remember{TempoPitchSettings.androidStore(context)}
 val saved=remember(file){TempoPitchSettings.load(store)}
 var tempo by remember(file){mutableStateOf(saved.tempoPercent)};var pitch by remember(file){mutableStateOf(saved.pitchQuarters)}
 var keepPitch by remember(file){mutableStateOf(saved.keepPitch)};var withChanges by remember(file){mutableStateOf(saved.previewEdited)}
 var format by remember(file){mutableStateOf(saved.format ?: TempoPitchFormat.forSource(file))}
 var busy by remember(file){mutableStateOf(false)};var previewing by remember(file){mutableStateOf(false)}
 var progress by remember(file){mutableStateOf(0f)};var message by remember(file){mutableStateOf<String?>(null)}
 var job by remember(file){mutableStateOf<Job?>(null)};var previewJob by remember(file){mutableStateOf<Job?>(null)}
 var remembered by remember(file){mutableStateOf(true)};val gen=remember(file){intArrayOf(0)};val opened=remember(file){booleanArrayOf(false)}
 val latestJob=rememberUpdatedState(job);val latestPreview=rememberUpdatedState(previewJob)
 // One private decoded copy per window for compressed files: the first preview decodes, later previews and Save reuse it.
 val decoded=remember(file){arrayOfNulls<PrivateAudioEditing.Session>(1)}
 DisposableEffect(file){onDispose{latestJob.value?.cancel();latestPreview.value?.cancel();synchronized(decoded){decoded[0]?.close();decoded[0]=null}}}
 fun say(t:String){message=t;view.announceForAccessibility(t)}
 fun valuesNow()=TempoPitchSettings.Values(tempo,pitch,keepPitch,withChanges,format)
 fun persist(){TempoPitchSettings.save(store,valuesNow());remembered=true}
 val params=TempoPitchParams.clamped(tempo/100f,PitchSteps.semitones(pitch),keepPitch)
 val positionNow=rememberUpdatedState(positionMs)
 val paramsNow=rememberUpdatedState(params);val editedNow=rememberUpdatedState(withChanges)
 /** WAV is read directly; any other format uses the one private decoded copy of this window. */
 fun inputFor(stop:()->Boolean):File{
  if(runCatching{TempoPitchWavReader(file).close()}.isSuccess)return file
  synchronized(decoded){
   decoded[0]?.let{return it.input}
   val s=PrivateAudioEditing.open(file,context.cacheDir,stop);decoded[0]=s;return s.input}
 }
 fun startPreview(announceStart:Boolean){
  previewJob?.cancel(CancellationException("restart"))
  val my=++gen[0];previewing=true;message=null
  previewJob=scope.launch{try{
   val engine:TempoPitchEngine=TempoPitchEngineFactory.create()
   val from=positionNow.value ?: 0L
   if(announceStart)say("Preparing a "+TempoPitchPreview.DEFAULT_SECONDS+" second preview of the "+(if(editedNow.value)"edited sound" else "original"))
   val rendered=withContext(Dispatchers.IO){val c=currentCoroutineContext();val stop:()->Boolean={!c.isActive}
    val input=inputFor(stop)
    val seg=TempoPitchPreview.readSegment(input,from)
    if(editedNow.value)TempoPitchPreview.render(seg,0,engine,paramsNow.value,isCancelled=stop)
    else{require(seg.samples.isNotEmpty()){"Nothing to preview here, move the position earlier"};seg}}
   if(rendered==null){say("Preview cancelled");return@launch}
   if(announceStart)say("Playing the "+(if(editedNow.value)"edited sound" else "original")+" from "+com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(from))
   withContext(Dispatchers.IO){val c=currentCoroutineContext();TempoPitchPreview.play(rendered){!c.isActive}}
   if(announceStart)say("Preview finished")
  }catch(e:CancellationException){if(e.message!="restart")view.announceForAccessibility("Preview stopped");throw e}
  catch(e:Throwable){say(e.message ?: "Preview failed");AppLog.error("Tempo and pitch preview failed",e)}
  finally{if(my==gen[0])previewing=false}}}
 fun apply(){previewJob?.cancel();busy=true;progress=0f;message=null;persist()
  job=scope.launch{try{
   val engine:TempoPitchEngine=TempoPitchEngineFactory.create()
   val out=withContext(Dispatchers.IO){val c=currentCoroutineContext()
    val stop:()->Boolean={!c.isActive};val input=inputFor(stop)
    TempoPitchJob.run(file,file.parentFile ?: file,engine,params,{progress=it},stop,input,format)}
   say(if(out==null)"Cancelled, nothing was written" else "Saved a new file: "+out.name)
  }catch(e:CancellationException){throw e}catch(e:Throwable){say(e.message ?: "Tempo and pitch failed");AppLog.error("Tempo and pitch failed",e)}finally{busy=false}}}
 fun summary()=if(keepPitch)"Tempo "+tempo+" percent, pitch "+PitchSteps.spoken(pitch)+", keep pitch on" else "Tempo "+tempo+" percent, tape style, pitch follows tempo"
 // Values are remembered as they change. Preview only starts when Play is pressed, or restarts when the checkbox changes during playback.
 LaunchedEffect(tempo,pitch,keepPitch,withChanges){if(!opened[0]){opened[0]=true;return@LaunchedEffect};if(!busy)persist()}
 val controlsOn=!busy
 Column{
  Text("Tempo and pitch. File: "+file.name+". Applies to a new copy, the original is not changed. Other formats are decoded first.")
  EffectValueControl("Tempo",tempo,50..200," percent",controlsOn,5){tempo=it}
  if(keepPitch)PitchQuarterControl(pitch,controlsOn){pitch=it}
  else Text("Pitch follows tempo, "+tempo+" percent. Turn on Keep pitch to set pitch by itself.",Modifier.semantics{contentDescription="Pitch follows tempo, "+tempo+" percent. Pitch control is off."})
  TempoPitchSwitch("Keep pitch",if(keepPitch)"When on, tempo changes only the speed and the voice height stays the same." else "Off: tape style, speed and voice height change together.",keepPitch,controlsOn){keepPitch=it;if(!it)pitch=0
   view.announceForAccessibility(if(it)"Keep pitch on. Voice height stays the same" else "Keep pitch off. Pitch follows tempo")}
  Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=withChanges,role=Role.Checkbox,onValueChange={withChanges=it
    view.announceForAccessibility(if(it)"Preview with changes, checked. Play uses the edited sound" else "Preview with changes, unchecked. Play uses the original")
    if(previewing)startPreview(false)})
   .semantics(mergeDescendants=true){contentDescription="Preview with changes. When checked, Play plays the edited sound with the current settings. When unchecked, Play plays the original file.";stateDescription=if(withChanges)"checked" else "not checked"}){
   Checkbox(checked=withChanges,onCheckedChange=null);Text("Preview with changes (unchecked plays the original)")}
  TextButton(enabled=controlsOn,onClick={tempo=100;pitch=0;keepPitch=true;say("Reset to 100 percent, 0 semitones, keep pitch on")}){Text("Reset to 100 percent and 0 semitones")}
  Text("Save as: "+format.label+(if(format==TempoPitchFormat.forSource(file))" (original format)" else ""))
  TextButton(enabled=controlsOn,onClick={val all=TempoPitchFormat.values();format=all[(format.ordinal+1)%all.size];persist();view.announceForAccessibility("Save format "+format.label)}){Text("Change save format")}
  Text("Engine: Sonic, Apache-2.0, made for speech")
  Text(if(remembered)"Remembered from last time. Values are saved when you change them." else "Values not saved yet.")
  TextButton(enabled=controlsOn,onClick={TempoPitchSettings.forget(store);tempo=100;pitch=0;keepPitch=true;withChanges=true;format=TempoPitchFormat.forSource(file);remembered=false;say("Remembered values forgotten and reset")}){Text("Forget remembered values")}
  if(busy){LinearProgressIndicator(progress={progress});TextButton(onClick={job?.cancel()}){Text("Stop")}}
  else{
   if(previewing)TextButton(onClick={previewJob?.cancel()}){Text("Stop playing")}
   else TextButton(enabled=!params.isIdentity || !withChanges,onClick={startPreview(true)}){Text("Play "+TempoPitchPreview.DEFAULT_SECONDS+" seconds from the current position ("+(if(withChanges)"edited" else "original")+")")}
   TextButton(enabled=!params.isIdentity,onClick={apply()}){Text("Apply to a new copy: "+summary())}}
  message?.let{Text(it)}
 }
}
@Composable
private fun TempoPitchSwitch(label:String,detail:String,checked:Boolean,enabled:Boolean,onChange:(Boolean)->Unit){
 Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=checked,enabled=enabled,role=Role.Switch,onValueChange=onChange)
  .semantics(mergeDescendants=true){contentDescription=label+". "+detail;stateDescription=if(checked)"on" else "off"}){
  Column(Modifier.weight(1f)){Text(label);Text(detail)}
  Switch(checked=checked,onCheckedChange=null,enabled=enabled)}
}
