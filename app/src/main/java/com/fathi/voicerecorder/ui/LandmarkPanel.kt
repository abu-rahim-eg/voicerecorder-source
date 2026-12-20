package com.fathi.voicerecorder.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import com.fathi.voicerecorder.WaveformLandmarkList as L
/** Landmark settings, whole-file list, jump first/last/by number, optional zero-crossing snap, selection bounds from two landmarks. Read-only analysis of the actual playing file. */
@Composable
internal fun LandmarkPanel(file:File,onSeek:((Long)->Unit)?,onSelect:((Long,Long)->Unit)?=null,position:Long?=null){
 val context=androidx.compose.ui.platform.LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 var settings by remember(file){mutableStateOf(L.Settings())};var index by remember(file){mutableStateOf<L.Index?>(null)}
 var busy by remember(file){mutableStateOf(false)};var message by remember(file){mutableStateOf<String?>(null)};var job by remember(file){mutableStateOf<Job?>(null)}
 var snap by remember(file){mutableStateOf(false)};var number by remember(file){mutableStateOf(1)};var second by remember(file){mutableStateOf(2)}
 var region by remember(file){mutableStateOf<Pair<Long,Long>?>(null)};val currentPosition=rememberUpdatedState(position)
 var splitFolder by remember(file){mutableStateOf<String?>(null)}
 LaunchedEffect(region){val r=region;val seek=onSeek;if(r!=null&&seek!=null){while(true){val p=currentPosition.value;if(p!=null&&(p>=r.second||p<r.first-200))seek(r.first);delay(30)}}}
 val latest=rememberUpdatedState(job);DisposableEffect(file){onDispose{latest.value?.cancel()}}
 fun say(text:String){message=text;view.announceForAccessibility(text)}
 fun change(s:L.Settings){settings=s;index=null;message=null}
 fun build(){busy=true;message=null;job=scope.launch{try{val s=settings
  val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();val stop:()->Boolean={!c.isActive};var session:PrivateAudioEditing.Session?=null
   try{val direct=runCatching{WavIO.read(file)}.isSuccess;val input=if(direct)file else PrivateAudioEditing.open(file,context.cacheDir,stop).also{session=it}.input
    val working=File.createTempFile("landmarklist_",".wav",context.cacheDir).also{check(it.delete())}
    try{EqWavRender.render(input,working,EqSnapshot.capture(EqEngine()),stop);val r=L.scan(working,s,stop);session?.verify(stop);r}finally{working.delete()}
   }finally{session?.close()}}
  ensureActive();index=result;number=1;second=minOf(2,maxOf(1,result.landmarks.size));say(result.landmarks.size.toString()+" landmarks found")
 }catch(e:CancellationException){throw e}catch(e:Exception){say(e.message ?: "Landmark list failed");AppLog.error("Landmark list failed",e)}finally{busy=false}}}
 fun msOf(i:L.Index,frame:Long)=frame*1000/i.rate
 fun jump(n:Int){val i=index ?: return;val l=L.byNumber(i.landmarks,n);if(l==null){say("No landmark number "+n);return}
  job=scope.launch{try{var frame=l.frame
   if(snap){val moved=withContext(Dispatchers.IO){runCatching{L.snapToZeroCrossing(file,frame,10)}.getOrNull()};if(moved!=null)frame=moved}
   onSeek?.invoke(msOf(i,frame));say(L.describe(i,n)+if(snap)", snapped to zero crossing if one was within one hundredth" else "")
  }catch(e:CancellationException){throw e}catch(e:Exception){say(e.message ?: "Jump failed")}}}
 Column{
  Text("Landmark list. Amplitude landmarks only, not speech recognition. Presets are starting values, not universal settings.")
  TextButton(enabled=!busy,onClick={change(L.Preset.SPEECH.settings)}){Text(L.Preset.SPEECH.label)}
  TextButton(enabled=!busy,onClick={change(L.Preset.MUSIC.settings)}){Text(L.Preset.MUSIC.label)}
  EffectValueControl("Silence threshold",settings.silenceDb,-100..0," decibels",!busy){change(settings.copy(silenceDb=it))}
  HundredthsField("Minimum silence",settings.minimumSilenceMs.toLong(),{v->when{v<1L->"The shortest silence is one millisecond.";v>60000L->"The longest silence is sixty seconds.";else->null}},{change(settings.copy(minimumSilenceMs=it.toInt()))},{view.announceForAccessibility(it)})
  HundredthsField("Peak window",settings.peakWindowMs.toLong(),{v->when{v<1L->"The shortest peak window is one millisecond.";v>1000L->"The longest peak window is one second.";else->null}},{change(settings.copy(peakWindowMs=it.toInt()))},{view.announceForAccessibility(it)})
  EffectValueControl("Peak sensitivity above silence threshold",settings.peakAboveSilenceDb,0..80," dB",!busy){change(settings.copy(peakAboveSilenceDb=it))}
  val both=settings.types.size==2;val silenceOnly=settings.types==setOf(L.Type.SILENCE)
  TextButton(enabled=!busy,onClick={change(settings.copy(types=setOf(L.Type.SILENCE,L.Type.PEAK)))}){Text(if(both)"Types: silence and peaks, selected" else "Types: silence and peaks")}
  TextButton(enabled=!busy,onClick={change(settings.copy(types=setOf(L.Type.SILENCE)))}){Text(if(silenceOnly)"Types: silence only, selected" else "Types: silence only")}
  TextButton(enabled=!busy,onClick={change(settings.copy(types=setOf(L.Type.PEAK)))}){Text(if(settings.types==setOf(L.Type.PEAK))"Types: peaks only, selected" else "Types: peaks only")}
  TextButton(enabled=!busy,onClick={build()}){Text("Build landmark list")}
  if(busy)TextButton(onClick={job?.cancel();busy=false}){Text("Cancel landmark list")}
  val i=index
  if(i!=null&&i.landmarks.isNotEmpty()){
   TextButton(onClick={snap=!snap}){Text(if(snap)"Zero-crossing snap on" else "Zero-crossing snap off")}
   TextButton(onClick={jump(1)}){Text(if(onSeek==null)"Describe first landmark" else "Jump to first landmark")}
   TextButton(onClick={jump(i.landmarks.size)}){Text("Jump to last landmark")}
   EffectValueControl("Landmark number",number.coerceIn(1,i.landmarks.size),1..i.landmarks.size,"",true){number=it}
   TextButton(onClick={jump(number.coerceIn(1,i.landmarks.size))}){Text("Jump to landmark number")}
   if(onSelect!=null){
    EffectValueControl("Second landmark number",second.coerceIn(1,i.landmarks.size),1..i.landmarks.size,"",true){second=it}
    TextButton(onClick={val b=L.selectionBetween(i,number.coerceIn(1,i.landmarks.size),second.coerceIn(1,i.landmarks.size));if(b==null)say("Choose two different landmarks") else{val s=b.first*1000/i.rate;val e=(b.second*1000+i.rate-1)/i.rate;onSelect(s,e);say("Selected from "+GoToTime.format(s)+" to "+GoToTime.format(e))}}){Text("Select between landmark number and second landmark number")}
   }
   if(onSeek!=null&&position!=null){
    EffectValueControl("Loop second landmark number",second.coerceIn(1,i.landmarks.size),1..i.landmarks.size,"",true){second=it}
    TextButton(onClick={val b=L.selectionBetween(i,number.coerceIn(1,i.landmarks.size),second.coerceIn(1,i.landmarks.size));if(b==null)say("Choose two different landmarks") else{val s=b.first*1000/i.rate;val e=(b.second*1000+i.rate-1)/i.rate;region=s to e;onSeek(s);say("Looping "+GoToTime.format(s)+" to "+GoToTime.format(e)+". Press play. Loop turns back about every 30 to 130 milliseconds late, not sample exact")}}){Text("Loop between landmark number and loop second landmark number")}
    if(region!=null)TextButton(onClick={region=null;say("Landmark loop stopped")}){Text("Stop landmark loop")}
   }
   TextButton(enabled=!busy,onClick={job=scope.launch{busy=true;try{val r=withContext(Dispatchers.IO){val c=currentCoroutineContext();val stop:()->Boolean={!c.isActive};
      val dir=File(file.parentFile,file.nameWithoutExtension+"-split");val base=file.nameWithoutExtension
      val direct=runCatching{WavIO.read(file)}.isSuccess;check(direct){"Split needs a float WAV file. Compressed files are not split here"}
      LandmarkSplit.split(file,i,dir,base,stop)}
     splitFolder=r.first().parentFile?.absolutePath;say("Wrote "+counted(r.size,"numbered file")+", originals untouched")
    }catch(e:CancellationException){throw e}catch(e:Exception){say(e.message ?: "Split failed");AppLog.error("Landmark split failed",e)}finally{busy=false}}}){Text("Split at silences into numbered files")}
   splitFolder?.let{Text("Split files folder: "+it)}
   i.landmarks.take(200).forEachIndexed{k,_->Text(L.describe(i,k+1))}
   if(i.landmarks.size>200)Text("List shows the first 200 of "+i.landmarks.size+". Use landmark number to jump to later ones.")
  } else if(i!=null)Text("No landmarks found with these settings")
  message?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
 }
}
