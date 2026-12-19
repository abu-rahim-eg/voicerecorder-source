package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import android.net.Uri
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import com.fathi.voicerecorder.SpectralNoise

@Composable
internal fun SpectralNoiseControls(p: SpectralNoise.Parameters,enabled: Boolean,file: File,stopOtherPlayback:()->Unit,onChange: (SpectralNoise.Parameters)->Unit) {
 var soloIndex by remember(file) {mutableStateOf<Int?>(null)}
 val view=LocalView.current
 Column {
  NoiseProfileControls(file,p,enabled,soloIndex,{soloIndex=null;stopOtherPlayback()},onChange)
  Text("Noise profile: choose manually or search for an automatic quiet-interval suggestion. The initial half-second is an editable starting value, not detected noise. Speech in the profile can damage speech. Preview and tune before saving. FFT resolution and musical-noise artifacts limit quality.")
  HundredthsField("Noise profile start",p.profileStartMs,{v->if(v<0L)"A profile start cannot be negative." else null},{onChange(p.copy(profileStartMs=it))},{view.announceForAccessibility(it)})
  HundredthsField("Noise profile duration",p.profileDurationMs.toLong(),{v->when{v<20L->"The shortest noise profile is two hundredths.";v>10000L->"The longest noise profile is ten seconds.";else->null}},{onChange(p.copy(profileDurationMs=it.toInt()))},{view.announceForAccessibility(it)})
  EffectValueControl("Spectral subtraction strength",(p.subtraction*100).toInt(),0..800,"%",enabled) {onChange(p.copy(subtraction=it/100.0))}
  EffectValueControl("Spectral residual floor",p.floorDb.toInt(),-100..0," dB",enabled) {onChange(p.copy(floorDb=it.toDouble()))}
  EffectValueControl("Spectral wet mix",p.mix,0..100,"%",enabled) {onChange(p.copy(mix=it))}
  Text("With no regions, processing covers the full spectrum. Adding regions restricts processing to enabled ranges, each starting at zero strength. Overlap uses the strongest range, not summed removal. Disabled range means no removal there.")
  TextButton(enabled=enabled && p.regions.size<20,onClick={onChange(p.copy(regions=p.regions+SpectralNoise.Region()))}) {Text("Add noise frequency region")}
  p.regions.forEachIndexed {index,region ->
   fun update(r: SpectralNoise.Region) {onChange(p.copy(regions=p.regions.mapIndexed {i,value ->if(i==index)r else value}))}
   Text("Noise region "+(index+1))
   BypassControl("Enable noise region "+(index+1),region.enabled,enabled) {update(region.copy(enabled=it))}
   BypassControl("Mute noise region "+(index+1),region.muted,enabled) {update(region.copy(muted=it))}
   TextButton(enabled=enabled,onClick={soloIndex=if(soloIndex==index)null else index}) {Text(if(soloIndex==index)"Stop solo noise region "+(index+1) else "Solo noise region "+(index+1)+" for listening only")}
   EffectValueControl("Region "+(index+1)+" lower frequency",region.fromHz,0..96000," Hz (must fit file rate)",enabled) {update(region.copy(fromHz=it))}
   EffectValueControl("Region "+(index+1)+" upper frequency",region.toHz,1..96000," Hz (must fit file rate)",enabled) {update(region.copy(toHz=it))}
   EffectValueControl("Region "+(index+1)+" removal amount",region.amount,0..100,"%",enabled) {update(region.copy(amount=it))}
   TextButton(enabled=enabled,onClick={onChange(p.copy(regions=p.regions.filterIndexed {i,_ ->i!=index}))}) {Text("Remove noise region "+(index+1))}
  }
  Text("Enabled region mute zeros its FFT bins in the processed result, independently of removal amount. Disabled region does not mute. Global wet mix and bypass still apply. Overlapping enabled mute takes precedence. Finite FFT resolution causes leakage and ringing, not perfect acoustic silence.")
  Text("Solo plays only the selected original frequency range, even if disabled or muted, without denoise. It does not change processing, save, or export settings. Start at low volume. Stop solo before listening to the chain. Changing a region stops solo; press Solo again to hear updated settings.")
  NoiseRegionSolo(file,p.regions,soloIndex,enabled,stopOtherPlayback) {soloIndex=null}
 }
}


@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun NoiseProfileControls(file:File,p:SpectralNoise.Parameters,enabled:Boolean,soloIndex:Int?,stopOtherPlayback:()->Unit,onChange:(SpectralNoise.Parameters)->Unit) {
 val context=LocalContext.current;val view=LocalView.current;val lifecycle=LocalLifecycleOwner.current;val scope=rememberCoroutineScope()
 val player=remember(file) {ExoPlayer.Builder(context).build()}
 var automatic by remember(file) {mutableStateOf(false)}
 var durationBlocks by remember(file) {mutableStateOf(25)}
 var threshold by remember(file) {mutableStateOf(-35)}
 var ranked by remember(file) {mutableStateOf(emptyList<RankedNoiseSearch.Candidate>())}
 var candidate by remember(file) {mutableStateOf<NoiseProfileSearch.Candidate?>(null)}
 var busy by remember(file) {mutableStateOf(false)};var issue by remember(file) {mutableStateOf<String?>(null)}
 var job by remember(file) {mutableStateOf<Job?>(null)};var repeat by remember(file) {mutableStateOf(false)}
 var status by remember(file) {mutableStateOf("Noise interval playback stopped")}
 var totalMs by remember(file) {mutableStateOf(0L)};var playhead by remember(file) {mutableStateOf(0L)}
 var clippedStart by remember(file) {mutableStateOf(0L)};var intervalPlayback by remember(file) {mutableStateOf(false)};var appliedIntervalPlayback by remember(file) {mutableStateOf(false)}
 var stepMs by remember(file) {mutableStateOf(10)}
 LaunchedEffect(file) {try {totalMs=withContext(Dispatchers.IO) {val info=WavIO.read(file);info.dataSize/info.frameSize*1000/info.sampleRate}} catch(e:Exception) {issue=e.message ?: "Cannot read profile file"}}
 LaunchedEffect(player) {while(isActive) {playhead=player.currentPosition.coerceAtLeast(0)+(if(intervalPlayback)clippedStart else 0);delay(100)}}
 val latestSearchJob=rememberUpdatedState(job)
 DisposableEffect(file){onDispose{latestSearchJob.value?.cancel()}}
 LaunchedEffect(soloIndex) {if(soloIndex!=null)player.stop()}
 val editable=enabled && !busy
 fun editInterval(block:()->NoiseInterval.Selection) {try {val next=block();onChange(p.copy(profileStartMs=next.startMs,profileDurationMs=next.durationMs))} catch(e:Exception) {issue="Select an interval within a file at least 20 ms long"}}
 fun selection()=NoiseInterval.Selection(p.profileStartMs,p.profileDurationMs)
 fun play(start:Long,length:Int,applied:Boolean=false) {
  try {
   require(start>=0 && length>=20 && start+length<=totalMs) {"Noise interval must fit inside file"}
   stopOtherPlayback();player.stop();intervalPlayback=true;appliedIntervalPlayback=applied;clippedStart=start;player.setMediaItem(MediaItem.Builder().setUri(Uri.fromFile(file)).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(start+length).build()).build())
   player.repeatMode=if(repeat)androidx.media3.common.Player.REPEAT_MODE_ONE else androidx.media3.common.Player.REPEAT_MODE_OFF
   player.prepare();player.play();status="Playing noise interval from "+SpokenTime.positionFromMilliseconds(start)+" for "+SpokenTime.length(length.toLong())
  } catch(e:Exception) {issue=e.message ?: "Noise interval playback failed"}
 }
 DisposableEffect(player,lifecycle) {
  val observer=LifecycleEventObserver {_,event ->if(event==Lifecycle.Event.ON_STOP)player.pause()}
  val listener=object:androidx.media3.common.Player.Listener {override fun onPlayerError(error:androidx.media3.common.PlaybackException) {issue="Noise interval playback failed: "+com.fathi.voicerecorder.PlaybackError.spoken(error.errorCodeName)+"."}}
  player.addListener(listener);lifecycle.lifecycle.addObserver(observer)
  onDispose {lifecycle.lifecycle.removeObserver(observer);player.removeListener(listener);player.release()}
 }
 LaunchedEffect(p.profileStartMs,p.profileDurationMs) {
  candidate=null;ranked=emptyList()
  if(intervalPlayback && appliedIntervalPlayback && repeat && player.playWhenReady)play(p.profileStartMs,p.profileDurationMs,true)
  else if(intervalPlayback && appliedIntervalPlayback) {player.stop();status="Noise interval changed. Press play to hear new selection."}
 }
 Column {
  Text("Noise profile selection mode: "+if(automatic)"Automatic quiet-interval search" else "Manual interval")
  TextButton(enabled=editable,onClick={automatic=false;candidate=null;ranked=emptyList();player.stop()}) {Text("Switch to manual noise profile selection")}
  TextButton(enabled=editable,onClick={automatic=true;player.stop()}) {Text("Switch to automatic noise profile search")}
  Text("Current applied profile: start "+SpokenTime.positionFromMilliseconds(p.profileStartMs)+", duration "+SpokenTime.length(p.profileDurationMs.toLong())+". Start and duration controls below always allow manual adjustment. Manual changes override any accepted automatic suggestion.")
  if(automatic) {
   Text("Automatic search finds the quietest interval below your level limit. It cannot prove the interval contains no speech, breath or music. Listen before accepting. Search scans the original file, not an already processed draft.")
   EffectValueControl("Automatic noise search interval length",durationBlocks,1..500," times 20 ms",editable) {durationBlocks=it;candidate=null;ranked=emptyList()}
   EffectValueControl("Automatic noise search maximum level",threshold,-120..0," dBFS",editable) {threshold=it;candidate=null;ranked=emptyList()}
   TextButton(enabled=editable,onClick={
    val settings=NoiseProfileSearch.Settings(durationBlocks*20,threshold.toDouble());busy=true;candidate=null;ranked=emptyList();issue=null;player.stop()
    job=scope.launch {try {
     candidate=withContext(Dispatchers.IO) {val coroutine=kotlin.coroutines.coroutineContext;NoiseProfileSearch.search(file,settings) {!coroutine.isActive}}
     if(candidate==null)issue="No interval meets the selected length and level limit. Select manually or adjust search controls. No profile changed."
    } catch(e:CancellationException) {throw e} catch(e:Exception) {AppLog.error("Noise interval search failed",e);issue=e.message ?: "Noise interval search failed"} finally {busy=false}}
   }) {Text(if(busy)"Searching for quiet noise candidate" else "Search original file for noise profile candidate")}
   TextButton(enabled=editable,onClick={
    val searchSettings=NoiseProfileSearch.Settings(durationBlocks*20,threshold.toDouble());busy=true;candidate=null;ranked=emptyList();issue=null;player.stop()
    job=scope.launch {try {
     ranked=withContext(Dispatchers.IO){val coroutine=kotlin.coroutines.coroutineContext;RankedNoiseSearch.search(file,searchSettings){!coroutine.isActive}}
     if(ranked.isEmpty())issue="No stationary broadband candidate met these heuristic limits. No profile changed. Use manual selection or the separate quietest-interval search."
    }catch(e:CancellationException){throw e}catch(e:Exception){AppLog.error("Ranked noise search failed",e);issue=e.message ?: "Ranked search failed"}finally{busy=false}}
   }){Text("Search ranked stationary broadband candidates")}
   Text("Ranked search also checks spectral flatness, spectral change and level stability on both channels. It rejects digital silence and strong tones. These heuristics can still select speech, breaths or music; listen before accepting. At most five nonoverlapping candidates are kept. No blind fallback is applied.")
   for((index,c) in ranked.withIndex()) {
    Text("Ranked candidate "+(index+1)+": start "+SpokenTime.positionFromMilliseconds(c.startMs)+", duration "+SpokenTime.length(c.durationMs.toLong())+", RMS "+String.format(java.util.Locale.US,"%.1f",c.rmsDb)+" dBFS; flatness "+String.format(java.util.Locale.US,"%.2f",c.flatness)+", spectral change "+String.format(java.util.Locale.US,"%.2f",c.spectralChange)+". Not a confidence percentage.")
    TextButton(enabled=editable,onClick={play(c.startMs,c.durationMs)}){Text("Play ranked candidate "+(index+1))}
    TextButton(enabled=editable,onClick={onChange(p.copy(profileStartMs=c.startMs,profileDurationMs=c.durationMs));ranked=emptyList();candidate=null}){Text("Accept ranked candidate "+(index+1)+" as noise profile")}
   }
   if(ranked.isNotEmpty())TextButton(enabled=editable,onClick={ranked=emptyList();player.stop()}){Text("Discard ranked candidates")}
   TextButton(enabled=busy,onClick={job?.cancel()}) {Text("Cancel automatic noise profile search")}
   candidate?.let {c ->
    Text("Suggested candidate: start "+SpokenTime.positionFromMilliseconds(c.startMs)+", duration "+SpokenTime.length(c.durationMs.toLong())+", level "+(if(c.rmsDb.isFinite())String.format(java.util.Locale.US,"%.1f",c.rmsDb) else "silence")+" dBFS. Not yet applied. Quiet does not guarantee speech-free.")
    TextButton(enabled=editable,onClick={play(c.startMs,c.durationMs)}) {Text("Play automatic noise candidate only")}
    TextButton(enabled=editable,onClick={onChange(p.copy(profileStartMs=c.startMs,profileDurationMs=c.durationMs));candidate=null}) {Text("Accept automatic candidate as noise profile")}
    TextButton(enabled=editable,onClick={candidate=null;player.stop()}) {Text("Discard automatic noise candidate")}
   }
  }
  Text("File duration: "+SpokenTime.length(totalMs)+". Current playback position: "+SpokenTime.positionFromMilliseconds(playhead)+". Current interval end: "+SpokenTime.positionFromMilliseconds(p.profileStartMs+p.profileDurationMs)+".")
  TextButton(enabled=editable,onClick={
   stopOtherPlayback();val position=playhead;player.stop();intervalPlayback=false
   player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.repeatMode=androidx.media3.common.Player.REPEAT_MODE_OFF;player.prepare();player.seekTo(position);player.play();status="Playing full original file for interval positioning"
  }) {Text("Play full original file for noise interval positioning")}
  HundredthsField("Playback position",playhead,{v->when{v<0L->"A position cannot be negative.";v>totalMs->"The file is only "+SpokenTime.length(totalMs)+" long.";else->null}},{
   stopOtherPlayback();if(intervalPlayback || player.mediaItemCount==0) {player.stop();intervalPlayback=false;player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.prepare()};player.seekTo(it);playhead=it
  },{view.announceForAccessibility(it)})
  HundredthsField("Noise interval shift step",stepMs.toLong(),{v->when{v<1L->"The shortest step is one millisecond.";v>10000L->"The longest step is ten seconds.";else->null}},{stepMs=it.toInt()},{view.announceForAccessibility(it)})
  TextButton(enabled=editable,onClick={editInterval {NoiseInterval.shift(selection(),-stepMs.toLong(),totalMs)}}) {Text("Move entire noise interval earlier by step")}
  TextButton(enabled=editable,onClick={editInterval {NoiseInterval.shift(selection(),stepMs.toLong(),totalMs)}}) {Text("Move entire noise interval later by step")}
  TextButton(enabled=editable,onClick={editInterval {NoiseInterval.startHere(selection(),playhead,totalMs)}}) {Text("Set noise interval start here, keep duration")}
  TextButton(enabled=editable,onClick={editInterval {NoiseInterval.endHere(selection(),playhead,totalMs)}}) {Text("Set noise interval end here, keep start")}
  HundredthsField("Noise profile end",p.profileStartMs+p.profileDurationMs,{v->when{v<=p.profileStartMs->"The end must come after the profile start.";v>totalMs->"The file is only "+SpokenTime.length(totalMs)+" long.";else->null}},{value->editInterval {NoiseInterval.endHere(selection(),value,totalMs)}},{view.announceForAccessibility(it)})
  Text("Selection length is 20 to 10000 ms. Move earlier or later keeps length and stops at file boundaries. Set end here clamps to this length range. Exact start, duration and end can be typed. Position slider moves the playhead; interval shift buttons move the selection while the full file continues playing.")
  TextButton(enabled=editable,onClick={play(p.profileStartMs,p.profileDurationMs,true)}) {Text("Play current noise profile interval only")}
  TextButton(enabled=enabled,onClick={player.pause();status="Noise interval playback paused"}) {Text("Pause noise profile interval playback")}
  TextButton(enabled=enabled,onClick={player.stop();status="Noise interval playback stopped"}) {Text("Stop noise profile interval playback")}
  BypassControl("Loop selected noise interval",repeat,enabled) {
   repeat=it
   if(it)play(p.profileStartMs,p.profileDurationMs,true) else player.repeatMode=androidx.media3.common.Player.REPEAT_MODE_OFF
  }
  Text("When checked, the selected profile interval repeats continuously. Moving its start, end or duration restarts the updated interval without turning the checkbox off. Pause and stop remain available. Playback seek is limited to the selected interval until full-file play is chosen.")
  Text(status);SpokenNotice(issue)
 }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun NoiseRegionSolo(file:File,regions:List<SpectralNoise.Region>,index:Int?,enabled:Boolean,stopOtherPlayback:()->Unit,onStop:()->Unit) {
 val context=LocalContext.current;val lifecycle=LocalLifecycleOwner.current
 val player=remember(file) {ExoPlayer.Builder(context).build()}
 val directory=remember(file) {File(context.cacheDir,"noise_solo_"+java.util.UUID.randomUUID()).apply {mkdirs()}}
 var status by remember(file) {mutableStateOf("Region solo stopped")}
 var renderJob by remember(file) {mutableStateOf<Job?>(null)}
 val disposed=remember(file) {java.util.concurrent.atomic.AtomicBoolean(false)}
 val latestJob=rememberUpdatedState(renderJob)
 DisposableEffect(player,lifecycle) {
  val observer=LifecycleEventObserver {_,event ->if(event==Lifecycle.Event.ON_STOP) {player.pause();onStop()}}
  val listener=object:androidx.media3.common.Player.Listener {override fun onPlayerError(error:androidx.media3.common.PlaybackException) {status="Region solo playback failed: "+com.fathi.voicerecorder.PlaybackError.spoken(error.errorCodeName)+"."}}
  lifecycle.lifecycle.addObserver(observer);player.addListener(listener)
  onDispose {disposed.set(true);lifecycle.lifecycle.removeObserver(observer);player.removeListener(listener);player.release();val job=latestJob.value;job?.cancel();if(job==null)com.fathi.voicerecorder.DraftWorkspace.remove(directory) else job.invokeOnCompletion {com.fathi.voicerecorder.DraftWorkspace.remove(directory)}}
 }
 // Stop on every processing edit. Solo selection itself is never part of the saved parameters.
 LaunchedEffect(regions) {onStop()}
 LaunchedEffect(index,enabled) {
  player.stop()
  val region=index?.let {regions.getOrNull(it)}
  if(region==null || !enabled) {status="Region solo stopped";return@LaunchedEffect}
  stopOtherPlayback();status="Preparing original region solo, not a saved effect"
  val current=kotlin.coroutines.coroutineContext[Job];renderJob=current
  val working=File(directory,java.util.UUID.randomUUID().toString()+"_float.wav")
  val output=File(directory,java.util.UUID.randomUUID().toString()+"_solo.wav")
  try {
   withContext(Dispatchers.IO) {
    val coroutine=kotlin.coroutines.coroutineContext
    com.fathi.voicerecorder.EqWavRender.render(file,working,com.fathi.voicerecorder.EqSnapshot.capture(com.fathi.voicerecorder.EqEngine()),cancelled={!coroutine.isActive})
    SpectralNoise.renderRegionAudition(working,output,region) {!coroutine.isActive}
   }
   ensureActive();player.setMediaItem(MediaItem.fromUri(Uri.fromFile(output)));player.repeatMode=androidx.media3.common.Player.REPEAT_MODE_ONE;player.prepare();player.play()
   status="Looping original frequency region "+(index+1)+", listening only"
   awaitCancellation()
  } catch(e:CancellationException) {throw e} catch(e:Exception) {status=e.message ?: "Cannot prepare region solo"}
  finally {if(!disposed.get())player.stop();working.delete();output.delete();if(renderJob===current)renderJob=null}
 }
 Column {
  Text(status)
  TextButton(enabled=index!=null,onClick={player.stop();onStop()}) {Text("Stop temporary frequency solo")}
 }
}
