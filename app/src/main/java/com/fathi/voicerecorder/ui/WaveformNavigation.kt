package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
/** Analysis uses the actual playing file, not another window's original. */
@Composable
internal fun WaveformNavigation(file:File,position:Long,onSelect:((Long,Long)->Unit)?=null,onSeek:(Long)->Unit){
 val context=LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 var expanded by remember(file){mutableStateOf(false)}
 var busy by remember(file){mutableStateOf(false)};var message by remember(file){mutableStateOf<String?>(null)}
 var job by remember(file){mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job);val seek by rememberUpdatedState(onSeek)
 DisposableEffect(file){onDispose{latest.value?.cancel()}}
 fun find(quiet:Boolean,forward:Boolean){val opening=position;busy=true;message=null;job=scope.launch{try{
  val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();WaveformLandmarks.measure(file,context.cacheDir,opening,WaveformLandmarks.Settings()){!c.isActive}}
  ensureActive();val frame=if(quiet)if(forward)result.nextSilence else result.previousSilence else if(forward)result.nextPeak else result.previousPeak
  message=if(frame==null)"No "+(if(forward)"next " else "previous ")+(if(quiet)"silence" else "local loud peak")+" found" else {val ms=if(forward)(frame*1000+result.rate-1)/result.rate else frame*1000/result.rate;seek(ms);(if(quiet)"Silence " else "Local loud peak ")+GoToTime.format(ms)}
  view.announceForAccessibility(message)
 }catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Landmark analysis failed";view.announceForAccessibility(message);AppLog.error("Waveform navigation failed",e)}finally{busy=false}}}
 Column {
  TextButton(enabled=!busy,onClick={expanded=!expanded}){Text(if(expanded)"Hide waveform navigation" else "Waveform navigation")}
  if(expanded){
  Text("Waveform landmarks, read-only. Silence starts: at least 200 ms at or below minus 60 decibels on every channel. Local peaks: 20 ms linked peak envelope turning points above that threshold, not clipping or speech recognition. No playback start. Analysis is relative to position when pressed.")
  TextButton(enabled=!busy,onClick={find(true,false)}){Text("Previous silence")}
  TextButton(enabled=!busy,onClick={find(true,true)}){Text("Next silence")}
  TextButton(enabled=!busy,onClick={find(false,false)}){Text("Previous loud peak")}
  TextButton(enabled=!busy,onClick={find(false,true)}){Text("Next loud peak")}
  if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel landmark analysis")}
  message?.let{Text(it)}
  LandmarkPanel(file,onSeek,onSelect,position)
  TempoPitchPanel(file,position)
  FileFadePanel(file)
  }
 }
}
