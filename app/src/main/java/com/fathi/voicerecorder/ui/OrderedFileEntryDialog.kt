package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Generic format preparation. No resampling or downmixing is hidden here. */
@Composable
internal fun OrderedFileEntryDialog(recording:Recording,initialKinds:List<OrderedAudioEffects.Kind> = emptyList(),onDismiss:()->Unit){
 val direct=remember(recording.file){runCatching{WavIO.read(recording.file);true}.getOrDefault(false)}
 if(direct)OrderedFileEffectsDialog(recording,initialKinds,onDismiss)
 else PrivateCompressedEffectsDialog(recording,initialKinds,onDismiss)
}

@Composable
internal fun ContinueRecordingEntryDialog(recording:Recording,onDismiss:()->Unit){
 AudioWorkingCopyEntry(recording,"Prepare separate WAV for continuation",true,onDismiss){input->PlayerDialog(input,onDismiss)}
}

/** Explicit preparation does not start capture. The prepared file opens for review first. */
@Composable
private fun AudioWorkingCopyEntry(recording:Recording,title:String,continuation:Boolean,onDismiss:()->Unit,content:@Composable (Recording)->Unit){
 val context=LocalContext.current;val scope=rememberCoroutineScope();val speechView=LocalView.current
 var accepted by remember{mutableStateOf(false)}
 val direct=remember(recording.file){runCatching{WavIO.read(recording.file);!continuation || recording.ext.equals("wav",true)}.getOrDefault(false)}
 var prepared by remember{mutableStateOf<Recording?>(null)}
 var busy by remember{mutableStateOf(false)};var issue by remember{mutableStateOf<String?>(null)}
 var job by remember{mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 DisposableEffect(Unit){onDispose{latest.value?.cancel()}}
 if(direct){content(recording);return}
 prepared?.let{content(it);return}
 AlertDialog(onDismissRequest={job?.cancel();onDismiss()},title={Text(title)},text={Column{
  Text("Input: "+recording.name)
  Text("Decode locally to a separate float WAV at the decoded sample rate, preserving mono/stereo channels. Requires a codec installed on this Android device. Unsupported, encrypted or multichannel input is refused. The original stays unchanged. Extra disk space is needed. This does not restore detail lost to compression. Filter results are separate WAV files, not automatic matching-format exports.")
  if(continuation)Text("After preparation, review the working copy and choose Record before or Record after in its player to continue it. No recording starts automatically. The original compressed file is not replaced or re-encoded. Device capture must support the decoded rate/channels. System-audio continuation requires PCM16 and is not supported by this float preparation.")
  Text("Filters with fixed model rates still need explicit rate preparation. This step does not resample or downmix for them.")
  BypassControl("I accept a separate decoded 32-bit float working copy, channels and decoded rate retained",accepted,!busy){accepted=it}
  if(busy)Text("Decoding locally. Close requests cancellation. A working copy already saved remains in the library.")
  issue?.let{Text(it)}
 }},confirmButton={TextButton(enabled=!busy && accepted,onClick={require(accepted);busy=true;issue=null;job=scope.launch{
  try{
   val result=withContext(Dispatchers.IO){
    val c=currentCoroutineContext();val cancel={!c.isActive}
    val root=File(context.cacheDir,"tools_decode_"+UUID.randomUUID()).apply{check(mkdirs())}
    try{
     AudioToolsPreparation.render(recording.file,root,cancel)
    }finally{DraftWorkspace.remove(root)}
   };ensureActive();speechView.announceForAccessibility("Separate working copy saved. "+WorkingAudioNotice.decoded(WavIO.read(result.file)));prepared=result
  }catch(e:CancellationException){throw e}catch(e:Exception){issue=e.message ?: "Input preparation failed; original unchanged";speechView.announceForAccessibility(issue);AppLog.error("Audio tools preparation failed",e)}finally{busy=false}
 }}){Text("Save WAV working copy and review")}},dismissButton={TextButton(onClick={job?.cancel();onDismiss()}){Text("Cancel / close")}})
}
