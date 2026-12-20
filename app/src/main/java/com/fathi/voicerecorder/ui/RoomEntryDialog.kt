package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Explicit decode/resample copy before neural processing. Original format/data are never replaced. */
@Composable
internal fun RoomEntryDialog(recording: Recording,onDismiss: ()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var accepted by remember{mutableStateOf(false)}
 var prepared by remember {mutableStateOf<Recording?>(null)}
 var busy by remember {mutableStateOf(false)};var message by remember {mutableStateOf<String?>(null)}
 var job by remember {mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 DisposableEffect(Unit) {onDispose {latest.value?.cancel()}}
 val direct=remember(recording) {runCatching {WavIO.read(recording.file).sampleRate==44100}.getOrDefault(false)}
 if(direct) {EnhancementDialog(recording,initialRoom=true,onDismiss=onDismiss);return}
 prepared?.let {EnhancementDialog(it,initialRoom=true,onDismiss=onDismiss);return}
 val speechView=LocalView.current
 LaunchedEffect(message){message?.let{speechView.announceForAccessibility(it)}}
 AlertDialog(onDismissRequest={job?.cancel();onDismiss()},title={Text("Prepare audio for neural room dereverb")},text={Column {
  FileEffectsStrip(recording.file,!busy)
  Text("Input: "+recording.name)
  Text("MP3, AAC/M4A, FLAC, OGG Opus/Vorbis and other audio can be decoded only when this Android device provides the codec. WAV PCM16/24/float is handled locally. Unsupported, encrypted or multichannel audio is refused, never silently downmixed.")
  Text("This explicitly saves a separate 44100 hertz float WAV working copy, preserving mono/stereo channels. Rate conversion uses a low-pass filter. It does not restore lost frequencies or undo lossy compression. Extra disk space is needed. The original stays unchanged. The room result will also be a separate WAV; matching compressed export is not automatic.")
  BypassControl("I accept decoding and 44100 Hz float working-copy conversion, preserving channels",accepted,!busy){accepted=it}
  message?.let {Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  if(busy)Text("Decoding and resampling locally. Close requests cancellation before publication. A copy already saved is kept in the library.")
 }},confirmButton={TextButton(enabled=!busy && accepted,onClick={require(accepted);busy=true;job=scope.launch {
  try {
   val result=withContext(Dispatchers.IO) {
    val c=kotlin.coroutines.coroutineContext;val cancel={!c.isActive};val identity=DraftJournal.identity(recording.file,cancel)
    val root=File(context.cacheDir,"room_prepare_"+UUID.randomUUID()).apply {check(mkdirs())}
    try {
     val wave=if(recording.ext.equals("wav",true))recording.file else File(root,"decoded.wav").also {RoomDecode.render(recording.file,it,cancel)}
     val converted=File(root,"converted.wav");MonoPreparation.renderChannels(wave,converted,44100,true,cancel)
     check(DraftJournal.identity(recording.file,cancel)==identity) {"Original changed during preparation"}
     val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_room_work_"+UUID.randomUUID().toString().take(8)+".wav")
     VerifiedAudioCopy.save(converted,DraftJournal.identity(converted,cancel),target,root,cancel)
     Recording(target,target.name,target.length(),target.lastModified(),"wav",(WavIO.read(target).dataSize/WavIO.read(target).frameSize)*1000/44100)
    } finally {DraftWorkspace.remove(root)}
   };speechView.announceForAccessibility("Saved separate 44100 Hz, 32-bit float WAV working copy, channels preserved. Original unchanged. Opening room dereverb.");prepared=result
  } catch(e:CancellationException){throw e}catch(e:Exception){AppLog.error("Room input preparation failed",e);message=e.message ?: "This input could not be decoded; original unchanged"}finally{busy=false}
 }}) {Text("Save working copy and open room dereverb")}},dismissButton={TextButton(onClick={job?.cancel();onDismiss()}) {Text("Cancel / close")}})
}
