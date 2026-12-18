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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** The preview is the exact PCM16 file later saved. Capture never starts here. */
@Composable
internal fun Pcm16PreparationDialog(recording:Recording,onDismiss:()->Unit,onPrepared:(Recording)->Unit){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val root=remember{File(context.cacheDir,"pcm16_prepare_"+UUID.randomUUID()).apply{check(mkdirs())}}
 val owner=remember{ProjectOperationOwner({DraftWorkspace.remove(root)},{AppLog.error("PCM16 cleanup failed",it)})}
 val speechView=LocalView.current
 var accepted by remember{mutableStateOf(false)}
 var gain by remember{mutableStateOf(0)};var busy by remember{mutableStateOf(false)}
 var preview by remember{mutableStateOf<File?>(null)};var expected by remember{mutableStateOf<DraftJournal.Identity?>(null)}
 var original by remember{mutableStateOf<DraftJournal.Identity?>(null)};var report by remember{mutableStateOf<Pcm16Preparation.Report?>(null)}
 var issue by remember{mutableStateOf<String?>(null)};var job by remember{mutableStateOf<Job?>(null)}
 LaunchedEffect(issue){issue?.let{speechView.announceForAccessibility(it)}}
 DisposableEffect(Unit){onDispose{owner.dispose()}}
 fun perform(action:suspend ()->Unit){val token=owner.begin() ?: return;busy=true;issue=null
  val task=scope.launch(start=CoroutineStart.LAZY){try{action()}catch(e:CancellationException){throw e}catch(e:Exception){issue=e.message ?: "PCM16 preparation failed";AppLog.error("PCM16 preparation failed",e)}finally{if(owner.current(token))busy=false}}
  job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
 }
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Prepare separate PCM16 WAV")},text={Column(Modifier.heightIn(max=560.dp)){
  Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
   Text("Input: "+recording.name)
   Text("Explicit 16-bit quantization for system-audio continuation and PCM16 exporters. Keeps sample rate, channels and length. No resampling, downmix, automatic normalization, limiter or dither. Reducing bit depth loses precision. Samples outside full scale are refused, not silently clipped. Choose lower gain explicitly if needed. The original stays unchanged.")
   Text("This does not guarantee a codec or capture device supports this sample rate. MP3 export still needs 16, 44.1 or 48 kHz.")
   EffectValueControl("Preparation gain",gain,-120..0," dB",!busy){gain=it;accepted=false;preview=null;expected=null;original=null;report=null}
   BypassControl("I accept 16-bit quantization and the selected gain for this copy",accepted,!busy){accepted=it}
   TextButton(enabled=!busy && accepted,onClick={preview=null;expected=null;report=null;perform{
    val result=withContext(Dispatchers.IO){
     val c=currentCoroutineContext();val cancel={!c.isActive};val source=DraftJournal.identity(recording.file,cancel)
     val wave=if(runCatching{WavIO.read(recording.file);true}.getOrDefault(false))recording.file else File(root,UUID.randomUUID().toString()+".wav").also{RoomDecode.render(recording.file,it,cancel)}
     val output=File(root,UUID.randomUUID().toString()+".wav")
     try{val measured=Pcm16Preparation.render(wave,output,gain.toDouble(),cancel)
      check(DraftJournal.identity(recording.file,cancel)==source){"Original changed during preparation"}
      Triple(output,measured,source)
     }finally{if(wave!=recording.file)wave.delete()}
    };currentCoroutineContext().ensureActive();preview=result.first;report=result.second;original=result.third;expected=withContext(Dispatchers.IO){DraftJournal.identity(result.first)};speechView.announceForAccessibility("PCM16 preview ready. ${result.second.rate} Hz,${result.second.channels} channels retained,16-bit integer, gain ${result.second.gainDb} dB. Original unchanged.")
   }}){Text("Render PCM16 preview")}
   report?.let{Text("Preview: ${String.format(java.util.Locale.US,"%.3f",it.frames.toDouble()/it.rate)} seconds, ${it.rate} Hz, ${it.channels} channels. Applied gain ${it.gainDb} dB.")}
   issue?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
   if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel processing")}
  }
  preview?.let{key(it.absolutePath){FilePreviewPlayer(it)}}
 }},confirmButton={TextButton(enabled=!busy && accepted && preview!=null && expected!=null,onClick={val file=preview ?: return@TextButton;val identity=expected ?: return@TextButton;val source=original ?: return@TextButton;perform{
  val prepared=withContext(Dispatchers.IO){val c=currentCoroutineContext();val cancel={!c.isActive}
   check(DraftJournal.identity(recording.file,cancel)==source){"Original changed since preview; render again"}
   val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_pcm16_"+UUID.randomUUID().toString().take(8)+".wav")
   VerifiedAudioCopy.save(file,identity,target,root,cancel);val info=WavIO.read(target)
   Recording(target,target.name,target.length(),target.lastModified(),"wav",info.dataSize/info.frameSize*1000/info.sampleRate)
  };currentCoroutineContext().ensureActive();speechView.announceForAccessibility("Saved separate PCM16 WAV. ${report?.rate} Hz,${report?.channels} channels retained,16-bit integer. Original unchanged.");onPrepared(prepared)
 }}){Text("Save preview as PCM16 working copy")}},dismissButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close")}})
}
