package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
/**
 * Fade in and fade out for one file. Separate lengths, spoken and typed in hours, minutes, seconds and hundredths:
 * the hundredths place runs 0 to 99 and a hundred of them make one second. Choices of one hundredth to six, plus a custom value.
 * "Preview with changes" checkbox: checked Play uses the fades, unchecked it plays the original. Writes a new copy.
 */
@Composable
internal fun FileFadePanel(file:File){
 val context=androidx.compose.ui.platform.LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 val store=remember{FileFadeSettings.androidStore(context)}
 val saved=remember(file){FileFadeSettings.load(store)}
 var inMs by remember(file){mutableStateOf(saved.inMs)};var outMs by remember(file){mutableStateOf(saved.outMs)}
 var curve by remember(file){mutableStateOf(saved.curve)};var withChanges by remember(file){mutableStateOf(saved.previewEdited)}
 var format by remember(file){mutableStateOf(saved.format ?: TempoPitchFormat.forSource(file))}
 var busy by remember(file){mutableStateOf(false)};var playing by remember(file){mutableStateOf(false)};var progress by remember(file){mutableStateOf(0f)}
 var message by remember(file){mutableStateOf<String?>(null)};var job by remember(file){mutableStateOf<Job?>(null)};var playJob by remember(file){mutableStateOf<Job?>(null)}
 var lastEnd by remember(file){mutableStateOf<Boolean?>(null)};val gen=remember(file){intArrayOf(0)};val opened=remember(file){booleanArrayOf(false)}
 val latestJob=rememberUpdatedState(job);val latestPlay=rememberUpdatedState(playJob)
 val decoded=remember(file){arrayOfNulls<PrivateAudioEditing.Session>(1)}
 DisposableEffect(file){onDispose{latestJob.value?.cancel();latestPlay.value?.cancel();synchronized(decoded){decoded[0]?.close();decoded[0]=null}}}
 fun say(t:String){message=t;view.announceForAccessibility(t)}
 val params=FileFade.Params(inMs,outMs,curve)
 val paramsNow=rememberUpdatedState(params);val editedNow=rememberUpdatedState(withChanges)
 fun inputFor(stop:()->Boolean):File{
  if(runCatching{TempoPitchWavReader(file).close()}.isSuccess)return file
  synchronized(decoded){decoded[0]?.let{return it.input};val s=PrivateAudioEditing.open(file,context.cacheDir,stop);decoded[0]=s;return s.input}
 }
 fun play(end:Boolean,announce:Boolean){
  playJob?.cancel(CancellationException("restart"))
  val my=++gen[0];playing=true;lastEnd=end;message=null
  val where=if(end)"last" else "first"
  playJob=scope.launch{try{
   if(announce)say("Preparing the "+where+" "+counted(FileFade.PREVIEW_SECONDS,"second")+", "+(if(editedNow.value)"with fades" else "original"))
   val pcm=withContext(Dispatchers.IO){val c=currentCoroutineContext();val stop:()->Boolean={!c.isActive}
    FileFade.render(FileFade.readPart(inputFor(stop),end),paramsNow.value,editedNow.value)}
   say("Playing the "+where+" "+counted(FileFade.PREVIEW_SECONDS,"second")+", "+(if(editedNow.value)"with fades" else "original"))
   withContext(Dispatchers.IO){val c=currentCoroutineContext();TempoPitchPreview.play(pcm){!c.isActive}}
   if(announce)say("Finished")
  }catch(e:CancellationException){if(e.message!="restart")view.announceForAccessibility("Stopped");throw e}
  catch(e:Throwable){say(e.message ?: "Preview failed");AppLog.error("Fade preview failed",e)}
  finally{if(my==gen[0])playing=false}}}
 fun persist(){FileFadeSettings.save(store,FileFadeSettings.Values(inMs,outMs,curve,withChanges,format))}
 fun apply(){playJob?.cancel();busy=true;progress=0f;message=null;persist()
  job=scope.launch{try{
   val out=withContext(Dispatchers.IO){val c=currentCoroutineContext();val stop:()->Boolean={!c.isActive}
    FileFade.run(file,file.parentFile ?: file,params,{progress=it},stop,inputFor(stop),format)}
   say(if(out==null)"Cancelled, nothing was written" else "Saved a new file: "+out.name)
  }catch(e:CancellationException){throw e}catch(e:Throwable){say(e.message ?: "Fade failed");AppLog.error("Fade failed",e)}finally{busy=false}}}
 LaunchedEffect(inMs,outMs,curve,withChanges,format){if(!opened[0]){opened[0]=true;return@LaunchedEffect};if(!busy)persist()}
 val on=!busy
 Column{
  Text("Fade in and fade out. File: "+file.name+". Applies to a new copy, the original is not changed. Fades are spoken and typed in hours, minutes, seconds and "+ClockFields.PLACE_WORD+"; the "+ClockFields.PLACE_WORD+" place runs 0 to "+(ClockFields.CARRY-1)+".")
  FadeChoice("Fade in",inMs,on){inMs=it;view.announceForAccessibility("Fade in "+SpokenTime.length(it.toLong()))}
  FadeChoice("Fade out",outMs,on){outMs=it;view.announceForAccessibility("Fade out "+SpokenTime.length(it.toLong()))}
  Text("Curve: "+curve.label)
  TextButton(enabled=on,onClick={curve=FileFade.Curve.values()[(curve.ordinal+1)%FileFade.Curve.values().size];view.announceForAccessibility("Curve "+curve.label)}){Text("Change curve")}
  Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=withChanges,role=Role.Checkbox,onValueChange={withChanges=it
    view.announceForAccessibility(if(it)"Preview with changes, checked. Play uses the fades" else "Preview with changes, unchecked. Play uses the original")
    if(playing)lastEnd?.let{e->play(e,false)}})
   .semantics(mergeDescendants=true){contentDescription="Preview with changes. When checked, Play plays the first or last "+FileFade.PREVIEW_SECONDS+" seconds with the fades. When unchecked, it plays the original.";stateDescription=if(withChanges)"checked" else "not checked"}){
   Checkbox(checked=withChanges,onCheckedChange=null);Text("Preview with changes (unchecked plays the original)")}
  if(busy){LinearProgressIndicator(progress={progress});TextButton(onClick={job?.cancel()}){Text("Stop")}}
  else{
   if(playing)TextButton(onClick={playJob?.cancel()}){Text("Stop playing")}
   TextButton(enabled=!playing,onClick={play(false,true)}){Text("Play first "+counted(FileFade.PREVIEW_SECONDS,"second"))}
   TextButton(enabled=!playing,onClick={play(true,true)}){Text("Play last "+counted(FileFade.PREVIEW_SECONDS,"second"))}
   TextButton(enabled=lastEnd!=null,onClick={lastEnd?.let{play(it,true)}}){Text("Replay with current settings")}
   TextButton(enabled=!params.isIdentity,onClick={apply()}){Text("Apply to a new copy: fade in "+SpokenTime.length(inMs.toLong())+", fade out "+SpokenTime.length(outMs.toLong())+", "+curve.label)}}
  Text("Save as: "+format.label+(if(format==TempoPitchFormat.forSource(file))" (original format)" else ""))
  TextButton(enabled=on,onClick={val all=TempoPitchFormat.values();format=all[(format.ordinal+1)%all.size];view.announceForAccessibility("Save format "+format.label)}){Text("Change save format")}
  TextButton(enabled=on,onClick={inMs=FileFade.DEFAULT_MS;outMs=FileFade.DEFAULT_MS;curve=FileFade.Curve.LINEAR;say("Reset to "+SpokenTime.length(FileFade.DEFAULT_MS.toLong())+" each, linear")}){Text("Reset to "+SpokenTime.length(FileFade.DEFAULT_MS.toLong()))}
  TextButton(enabled=on,onClick={FileFadeSettings.forget(store);inMs=FileFade.DEFAULT_MS;outMs=FileFade.DEFAULT_MS;curve=FileFade.Curve.LINEAR;withChanges=true;format=TempoPitchFormat.forSource(file);say("Remembered values forgotten and reset")}){Text("Forget remembered values")}
  Text("Last values are remembered for next time.")
  message?.let{Text(it)}
 }
}
/** A fade length spoken and typed in hundredths: the place runs 0 to 99 and a hundred of them make one second.
 * The old five and fifteen millisecond choices are gone, because neither can be said in this place. */
@Composable
internal fun FadeChoice(label:String,value:Int,enabled:Boolean,onChange:(Int)->Unit){
 val view=LocalView.current
 var custom by remember{mutableStateOf(false)}
 val presets=listOf(0)+FileFade.CHOICES_HUNDREDTHS
 val isCustom=value!=0 && value !in presets
 Column{
  Text(label+": "+SpokenTime.length(value.toLong())+(if(isCustom)" (custom)" else ""))
  for(row in presets.chunked(3))Row{for(ms in row){
   val name=if(ms==0)"Off" else SpokenTime.length(ms.toLong());val sel=ms==value
   TextButton(enabled=enabled,modifier=Modifier.heightIn(min=48.dp).selectable(selected=sel,enabled=enabled,role=Role.RadioButton,onClick={onChange(ms)}).semantics{contentDescription=label+" "+(if(ms==0)"off" else SpokenTime.length(ms.toLong()));stateDescription=if(sel)"selected" else "not selected"},onClick={onChange(ms)}){Text(name)}}}
  TextButton(enabled=enabled,modifier=Modifier.semantics{contentDescription="Type a custom "+label+" in hours, minutes, seconds and "+ClockFields.PLACE_WORD},onClick={custom=!custom}){Text(if(custom)"Close custom value" else "Custom value")}
  if(custom)HundredthsField(label+" custom",value.toLong(),
   {v->when{v<0L->"A fade cannot be negative.";v>FileFade.MAX_MS.toLong()->"The most is "+ClockFields.speak(FileFade.MAX_MS.toLong())+".";else->null}},
   {onChange(it.toInt())},
   {view.announceForAccessibility(it)})
 }
}
