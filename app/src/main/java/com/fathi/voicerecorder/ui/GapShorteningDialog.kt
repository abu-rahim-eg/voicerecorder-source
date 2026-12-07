package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*

/** Duration-changing edit: source/result playback is explicit, never subtracted as aligned noise. */
@Composable
internal fun GapShorteningDialog(recording: Recording,onDismiss: ()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var parameters by remember {mutableStateOf(GapShortening.Parameters())}
 var included by remember {mutableStateOf(true)};var bypass by remember {mutableStateOf(false)}
 var busy by remember {mutableStateOf(false)};var result by remember {mutableStateOf<File?>(null)}
 var selectedResult by remember {mutableStateOf(false)};var report by remember {mutableStateOf<String?>(null)}
 var saved by remember {mutableStateOf<String?>(null)};var issue by remember {mutableStateOf<String?>(null)}
 var job by remember {mutableStateOf<Job?>(null)}
 val directory=remember {File(context.cacheDir,"gap_"+UUID.randomUUID()).apply {check(mkdirs())}}
 val latestJob=rememberUpdatedState(job)
 fun invalidate() {selectedResult=false;result=null;report=null;issue=null;saved=null}
 fun update(p: GapShortening.Parameters) {parameters=p;invalidate()}
 DisposableEffect(Unit) {onDispose {
  val pending=latestJob.value;pending?.cancel()
  if(pending==null)DraftWorkspace.remove(directory) else pending.invokeOnCompletion {DraftWorkspace.remove(directory)}
 }}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Shorten quiet gaps")},text={Column(Modifier.heightIn(max=620.dp)) {
  Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
   FileEffectsStrip(recording.file,!busy)
   WorkingAudioReadout(recording.file,saved,issue)
   Text("Peak-threshold quiet-gap editing, not speech recognition. Quiet words or breaths may be shortened. Original is unchanged. Ten-millisecond detection blocks, linked channels. Review before saving a separate copy.")
   BypassControl("Include gap shortening",included,!busy) {included=it;invalidate()}
   BypassControl("Bypass gap shortening",bypass,!busy) {bypass=it;invalidate()}
   EffectValueControl("Quiet gap threshold",parameters.thresholdDb.toInt(),-100..0," dBFS",!busy) {update(parameters.copy(thresholdDb=it.toDouble()))}
   EffectValueControl("Minimum quiet gap",parameters.minimumMs,20..60000," ms",!busy) {update(parameters.copy(minimumMs=it))}
   EffectValueControl("Retained quiet gap",parameters.retainedMs,0..60000," ms (no greater than minimum)",!busy) {update(parameters.copy(retainedMs=it))}
   EffectValueControl("Gap shortening amount",parameters.amount,0..100,"%",!busy) {update(parameters.copy(amount=it))}
   EffectValueControl("Fade at cut edges",parameters.fadeMs,0..1000," ms",!busy) {update(parameters.copy(fadeMs=it))}
   Text(GapShortening.describe(parameters))
   Row {
    TextButton(enabled=!busy,onClick={update(GapShortening.Parameters())}) {Text("Reset gap settings to the default, minus 60 dB")}
    TextButton(enabled=!busy,onClick={update(parameters.copy(thresholdDb=GapShortening.Parameters.GENTLE.thresholdDb))}) {Text("Minus 40 dB preset, also removes room tone")}
   }
   Button(enabled=!busy,onClick={
    val requested=parameters;val active=included && !bypass;invalidate();busy=true
    job=scope.launch {try {
     val rendered=withContext(Dispatchers.IO) {
      val coroutine=kotlin.coroutines.coroutineContext;val cancel={!coroutine.isActive}
      val working=File(directory,"float_"+UUID.randomUUID()+".wav");val output=File(directory,"result_"+UUID.randomUUID()+".wav")
      try {
       EqWavRender.render(recording.file,working,EqSnapshot.capture(EqEngine()),cancel)
       val stats=GapShortening.render(working,output,if(active)requested else requested.copy(amount=0),cancel)
       output to ("Shortened gaps: "+stats.shortenedGaps+", removed "+String.format(java.util.Locale.US,"%.3f",stats.removedFrames.toDouble()/WavIO.read(working).sampleRate)+" seconds. Result has a different timeline when gaps are removed.")
      } finally {working.delete()}
     };result=rendered.first;report=rendered.second;selectedResult=true
    } catch(e: CancellationException) {throw e} catch(e: Exception) {issue=e.message ?: "Gap edit failed";AppLog.error("Gap edit failed",e)} finally {busy=false}}
   }) {Text(if(busy)"Rendering gap edit" else "Render gap preview")}
   Row {
    TextButton(onClick={selectedResult=false}) {Text("Original")}
    TextButton(enabled=result!=null,onClick={selectedResult=true}) {Text("Shortened result")}
   }
   Text("No aligned A/B or removed-noise subtraction: shortening changes time positions. Switching source/result opens that timeline at its start. Seek and repeat are available below.")
   report?.let {Text(it)};saved?.let {Text(it)};issue?.let {Text(it)}
  }
  HorizontalDivider()
  val playback=if(selectedResult)result ?: recording.file else recording.file
  key(playback) {FilePreviewPlayer(playback)}
 }},confirmButton={TextButton(enabled=result!=null && !busy,onClick={
  val source=result ?: return@TextButton;busy=true
  job=scope.launch {try {
   val name=withContext(Dispatchers.IO) {
    val coroutine=kotlin.coroutines.coroutineContext
    val output=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_shortened_"+UUID.randomUUID().toString().take(8)+".wav")
    VerifiedAudioCopy.save(source,DraftJournal.identity(source) {!coroutine.isActive},output,directory) {!coroutine.isActive};output.name
   };saved="Saved separate recording: "+name
  } catch(e: CancellationException) {throw e} catch(e: Exception) {issue=e.message ?: "Gap save failed";AppLog.error("Gap save failed",e)} finally {busy=false}}
 }) {Text("Save separate shortened copy")}},dismissButton={TextButton(enabled=!busy,onClick=onDismiss) {Text("Cancel / close")}})
}
