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
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import kotlin.math.*

@Composable
internal fun SelectionEditDialog(file:File,band:EqBand?=null,availableBands:List<EqBand> = emptyList(),repairMode:IntervalRepair.Mode?=null,onDismiss:()->Unit) {
 val context=LocalContext.current;val view=androidx.compose.ui.platform.LocalView.current;val scope=rememberCoroutineScope()
 val directory=remember {File(context.cacheDir,"selection_"+UUID.randomUUID()).apply {check(mkdirs())}}
 var low by remember {mutableStateOf(if(band==null)500 else max(0,(band.freqHz-band.freqHz/(2*band.q)).toInt()))}
 var high by remember {mutableStateOf(if(band==null)1500 else (band.freqHz+band.freqHz/(2*band.q)).toInt())}
 data class MuteRegion(val id:Int,val low:Int,val high:Int,val enabled:Boolean=true,val sourceBandId:Int?=null,val mode:SpectralRegion.Mode=SpectralRegion.Mode.MUTE,val amount:Int=100,val lowerDb:Int=-12,val thresholdDb:Int=-30,val ratio:Int=4,val attackMs:Int=10,val releaseMs:Int=100)
 var nextRegion by remember {mutableStateOf(1)}
 var regions by remember {mutableStateOf(listOf(MuteRegion(1,low,high,true,band?.id)))}
 var start by remember {mutableStateOf(0)};var end by remember {mutableStateOf(500)}
 var mode by remember {mutableStateOf(TimeSelectionEdit.Mode.SILENCE)}
 var burstReport by remember {mutableStateOf<PlosiveCandidates.Report?>(null)}
 var repairAmount by remember {mutableStateOf(100)};var repairReduction by remember {mutableStateOf(-12)};var repairCutoff by remember {mutableStateOf(120)};var repairFade by remember {mutableStateOf(10)}
 var busy by remember {mutableStateOf(false)};var result by remember {mutableStateOf<File?>(null)}
 var difference by remember {mutableStateOf<File?>(null)}
 var hearDifference by remember {mutableStateOf(false)}
 var selectedResult by remember {mutableStateOf(false)};var issue by remember {mutableStateOf<String?>(null)}
 var saved by remember {mutableStateOf<String?>(null)};var job by remember {mutableStateOf<Job?>(null)}
 val latestJob=rememberUpdatedState(job)
 fun invalidate() {result=null;difference=null;hearDifference=false;selectedResult=false;issue=null;saved=null}
 DisposableEffect(Unit) {onDispose {val pending=latestJob.value;pending?.cancel();if(pending==null)DraftWorkspace.remove(directory) else pending.invokeOnCompletion {DraftWorkspace.remove(directory)}}}
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text(if(repairMode!=null)"Selected interval "+repairMode.name.lowercase()+" repair" else if(band!=null)"Process frequency regions, starting with band "+band.id else "Silence or delete time interval")},text={Column(Modifier.heightIn(max=620.dp)) {
  Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
   FileEffectsStrip(file,!busy)
   WorkingAudioReadout(file,saved,issue)
   Text("Original unchanged. Render a preview, review, then save a separate WAV copy. Does not change EQ band settings.")
   if(band!=null) {
    Text("This processes FFT bins inside selected frequency ranges across the whole file. Mute at full amount sets bins to zero; Lower volume applies a fixed reduction; Compress reduces only when the region exceeds its threshold. This edits the sound region, not the band's EQ effect. Finite FFT resolution and window overlap mean edge leakage remains; it is not perfect brick-wall acoustic silence. Resolution is sample rate divided by 1024. Suggested edges use band frequency/Q, but are independently editable.")
    Text("All enabled regions are processed together in one preview and one saved copy. Choose mute, fixed volume reduction or compression for each. Overlap uses the strongest attenuation, not repeated processing. Compression uses region RMS per channel with a 1024-sample analysis window and 512-sample update step; short attacks are limited by this timing. No makeup gain or lookahead. Not commercial multiband parity. Amount zero leaves the region unchanged; 100 percent applies the full selected action.")
    TextButton(enabled=!busy && regions.size<64,onClick={regions=regions+MuteRegion(nextRegion++,500,1500);invalidate()}) {Text("Add frequency mute region")}
    regions.forEach {region ->
     fun update(next:MuteRegion) {regions=regions.map {if(it.id==region.id)next else it};invalidate()}
     Text("Frequency mute region "+region.id)
     BypassControl("Enable frequency mute region "+region.id,region.enabled,!busy) {update(region.copy(enabled=it))}
     EffectValueControl("Frequency mute region "+region.id+" lower edge",region.low,0..96000," Hz",!busy) {update(region.copy(low=it))}
     EffectValueControl("Frequency mute region "+region.id+" upper edge",region.high,1..96000," Hz, must fit file sample rate",!busy) {update(region.copy(high=it))}
     SpectralRegion.Mode.values().forEach {mode ->TextButton(enabled=!busy,onClick={update(region.copy(mode=mode))}) {Text((if(region.mode==mode)"Selected: " else "")+"Region "+region.id+" mode "+when(mode) {SpectralRegion.Mode.MUTE ->"Mute";SpectralRegion.Mode.LOWER ->"Lower volume";SpectralRegion.Mode.COMPRESS ->"Compress"})}}
     EffectValueControl("Frequency region "+region.id+" amount",region.amount,0..100,"%",!busy) {update(region.copy(amount=it))}
     if(region.mode==SpectralRegion.Mode.LOWER)EffectValueControl("Frequency region "+region.id+" volume reduction",region.lowerDb,-120..0," dB",!busy) {update(region.copy(lowerDb=it))}
     if(region.mode==SpectralRegion.Mode.COMPRESS) {
      EffectValueControl("Frequency region "+region.id+" compressor threshold",region.thresholdDb,-120..0," decibels",!busy) {update(region.copy(thresholdDb=it))}
      EffectValueControl("Frequency region "+region.id+" compressor ratio",region.ratio,1..40,":1",!busy) {update(region.copy(ratio=it))}
      EffectValueControl("Frequency region "+region.id+" compressor attack",region.attackMs,0..2000," ms",!busy) {update(region.copy(attackMs=it))}
      EffectValueControl("Frequency region "+region.id+" compressor release",region.releaseMs,1..5000," ms",!busy) {update(region.copy(releaseMs=it))}
     }
     TextButton(enabled=!busy,onClick={regions=regions.filter {it.id!=region.id};invalidate()}) {Text("Remove frequency mute region "+region.id)}
    }
    if(availableBands.isNotEmpty())Text("Add regions from existing EQ bands, then edit edges independently. Band enable/solo settings are not changed. Each checked band adds an independently enabled region. Unchecking removes regions linked to that band; manual regions remain.")
    availableBands.forEach {sourceBand ->
     val checked=regions.any {it.sourceBandId==sourceBand.id}
     BypassControl("Select EQ band "+sourceBand.id+" for combined frequency mute",checked,!busy && (checked || regions.size<64)) {select ->
      if(select) {
       val from=max(0,(sourceBand.freqHz-sourceBand.freqHz/(2*sourceBand.q)).toInt());val to=(sourceBand.freqHz+sourceBand.freqHz/(2*sourceBand.q)).toInt()
       regions=regions+MuteRegion(nextRegion++,from,to,true,sourceBand.id)
      } else regions=regions.filter {it.sourceBandId!=sourceBand.id}
      invalidate()
     }
    }

   } else {
    if(repairMode==null)Text("Silence keeps the file length and replaces selected samples with zeros. Delete removes samples and closes the time gap. This is unrelated to frequency bands. Edits use exact millisecond selection rounded down to a sample boundary. Hard edges may click; no automatic fade is applied.")
    HundredthsField("Time interval start",start.toLong(),{v->when{v<0L->"A start cannot be negative.";v>=end.toLong()->"The start must come before the end, "+SpokenTime.positionFromMilliseconds(end.toLong())+".";else->null}},{start=it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();invalidate()},{view.announceForAccessibility(it)})
    HundredthsField("Time interval end",end.toLong(),{v->when{v<=start.toLong()->"The end must come after the start, "+SpokenTime.positionFromMilliseconds(start.toLong())+".";else->null}},{end=it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();invalidate()},{view.announceForAccessibility(it)})
    LandmarkPanel(file,null,onSelect={from,to->start=from.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();end=to.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();invalidate()})
    if(repairMode!=null) {
     Text("User-guided repair, not automatic breath or plosive recognition. Select the unwanted event by listening and entering start/end. Breath repair lowers all sound in this interval, including speech. Plosive repair high-passes only this interval and can thin voice. Original duration remains unchanged.")
     if(repairMode==IntervalRepair.Mode.PLOSIVE) {
      Text("Optional LF-burst search proposes short strong low-frequency events using local context. Not plosive or speech recognition. Bass notes and voiced sounds can be false positives; subtle events can be missed. Search does not change audio. Selecting a proposal only sets the interval. Listen to the original and edited preview before saving.")
      TextButton(enabled=!busy,onClick={busy=true;burstReport=null;issue=null
       job=scope.launch {try{burstReport=withContext(Dispatchers.IO){val coroutine=kotlin.coroutines.coroutineContext;PlosiveCandidates.search(file){!coroutine.isActive}}}catch(e:CancellationException){throw e}catch(e:Exception){issue=e.message ?: "LF-burst search failed"}finally{busy=false}}
      }){Text("Search original for short LF-burst proposals")}
      burstReport?.let{report->
       Text("Found "+report.totalCandidates+" proposals. Showing up to 50. No repair applied.")
       if(report.totalCandidates==0L)Text("No candidate met the conservative heuristic limits. Manual selection remains available.")
       for((index,c) in report.candidates.withIndex())TextButton(enabled=!busy,onClick={start=c.startMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();end=c.endMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();invalidate()}){Text("Select proposal "+(index+1)+": from "+com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(c.startMs)+" to "+com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(c.endMs)+", low-frequency level "+com.fathi.voicerecorder.SpokenLevel.db(c.lowRmsDb))}
      }
     }
     EffectValueControl("Interval repair amount",repairAmount,0..100,"%",!busy) {repairAmount=it;invalidate()}
     HundredthsField("Interval repair edge crossfade",repairFade.toLong(),{v->when{v<0L->"A fade cannot be negative.";v>1000L->"The longest fade is one second.";else->null}},{repairFade=it.toInt();invalidate()},{view.announceForAccessibility(it)})
     if(repairMode==IntervalRepair.Mode.BREATH)EffectValueControl("Selected breath volume reduction",repairReduction,-120..0," dB",!busy) {repairReduction=it;invalidate()}
     else EffectValueControl("Selected plosive high pass cutoff",repairCutoff,20..1000," Hz",!busy) {repairCutoff=it;invalidate()}
    } else {
    TextButton(enabled=!busy,onClick={mode=TimeSelectionEdit.Mode.SILENCE;invalidate()}) {Text((if(mode==TimeSelectionEdit.Mode.SILENCE)"Selected: " else "")+"Silence selected time interval, keep length")}
    TextButton(enabled=!busy,onClick={mode=TimeSelectionEdit.Mode.DELETE;invalidate()}) {Text((if(mode==TimeSelectionEdit.Mode.DELETE)"Selected: " else "")+"Delete selected time interval, close gap")}
    }
   }
   Button(enabled=!busy,onClick={
    val from=start.toLong();val to=end.toLong();val ranges=regions.filter {it.enabled}.map {SpectralRegion.Settings(it.low,it.high,true,it.mode,it.amount,it.lowerDb.toDouble(),it.thresholdDb.toDouble(),it.ratio.toDouble(),it.attackMs.toDouble(),it.releaseMs.toDouble())};val selectedMode=mode;val rp=IntervalRepair.Parameters(from,to,repairMode ?: IntervalRepair.Mode.BREATH,repairReduction,repairCutoff,repairFade,repairAmount);invalidate();busy=true
    job=scope.launch {try {
     result=withContext(Dispatchers.IO) {
      val coroutine=kotlin.coroutines.coroutineContext;val cancel={!coroutine.isActive}
      val working=File(directory,"float_"+UUID.randomUUID()+".wav");val out=File(directory,"result_"+UUID.randomUUID()+".wav")
      try {EqWavRender.render(file,working,EqSnapshot.capture(EqEngine()),cancel)
       if(band!=null) {require(ranges.isNotEmpty()) {"Enable at least one frequency mute region"};SpectralNoise.render(working,out,SpectralNoise.Parameters(profileDurationMs=20,subtraction=0.0,processingRegions=ranges),cancel)}
       else if(repairMode!=null)IntervalRepair.render(working,out,rp,cancel)
       else TimeSelectionEdit.render(working,out,from,to,selectedMode,cancel)
       out
      } finally {working.delete()}
     };selectedResult=true
    } catch(e:CancellationException) {throw e} catch(e:Exception) {AppLog.error("Selection edit failed",e);issue=e.message ?: "Selection edit failed"} finally {busy=false}}
   }) {Text(if(busy)"Rendering selection edit" else "Render selection edit preview")}
   TextButton(enabled=busy,onClick={job?.cancel()}) {Text("Cancel selection edit render")}
   TextButton(onClick={selectedResult=false;hearDifference=false}) {Text("Play original timeline")}
   TextButton(enabled=result!=null,onClick={selectedResult=true;hearDifference=false}) {Text("Play edited timeline")}
   val aligned=band!=null || repairMode!=null || mode==TimeSelectionEdit.Mode.SILENCE
   TextButton(enabled=!busy && result!=null && aligned,onClick={
    val processed=result ?: return@TextButton;busy=true
    job=scope.launch{try{val out=withContext(Dispatchers.IO){val c=currentCoroutineContext();val info=WavIO.read(file);File(directory,"removed_"+UUID.randomUUID()+".wav").also{ResidualPreview.render(file,processed,it,ResidualPreview.Alignment(info.sampleRate,info.channels,info.dataSize/info.frameSize)){!c.isActive}}};ensureActive();difference=out;hearDifference=true}
    catch(e:CancellationException){throw e}catch(e:Exception){issue=e.message}finally{busy=false}}
   }){Text("Listen to removed / difference")}
   if(!aligned)Text("Deletion changes time. Removed subtraction is unavailable; compare the separate timelines.")
   Text("Source and edited timelines open at their start. No aligned residual comparison for deletion. Player has seek and repeat controls.")
   SpokenNotice(issue);saved?.let {Text(it)}
  }
  val playback=if(hearDifference)difference ?: file else if(selectedResult)result ?: file else file
  key(playback) {FilePreviewPlayer(playback)}
 }},confirmButton={TextButton(enabled=!busy && result!=null,onClick={
  val source=result ?: return@TextButton;busy=true
  job=scope.launch {try {val name=withContext(Dispatchers.IO) {val coroutine=kotlin.coroutines.coroutineContext;val output=File(file.parentFile,file.nameWithoutExtension+(if(band!=null)"_frequency_muted_" else "_time_edited_")+UUID.randomUUID().toString().take(8)+".wav");VerifiedAudioCopy.save(source,DraftJournal.identity(source) {!coroutine.isActive},output,directory) {!coroutine.isActive};output.name};saved="Saved separate recording: "+name} catch(e:CancellationException) {throw e} catch(e:Exception) {issue=e.message ?: "Selection save failed"} finally {busy=false}}
 }) {Text("Save separate edited copy")}},dismissButton={TextButton(enabled=!busy,onClick=onDismiss) {Text("Close selection editor")}})
}
