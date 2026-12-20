package com.fathi.voicerecorder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

private data class NormalizeBlock(val id: String=UUID.randomUUID().toString(),val position: Int=1,val mode: Normalization.Mode=Normalization.Mode.PEAK,val target: String="",val ceiling: String="",val bypass: Boolean=false)

private data class DynamicsBlock(val parameters: DynamicsAudio.Parameters,val enabled: Boolean=false,val bypass: Boolean=false) {
 val slot: Int get()=when(parameters.kind) {
  DynamicsAudio.Kind.COMPRESSOR -> 2100
  DynamicsAudio.Kind.SATURATION -> 2200
  DynamicsAudio.Kind.DEESSER -> 2300
  DynamicsAudio.Kind.LIMITER -> 4900
 }
}

/** Ordered nondestructive WAV draft, also opened from individual file-effect entries. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun EnhancementDialog(recording: Recording,initialDynamics: DynamicsAudio.Kind?=null,standaloneNormalize: Boolean=false,initialSilero: Boolean=false,initialHum: Boolean=false,initialSpectral: Boolean=false,initialClick: Boolean=false,initialRoom: Boolean=false,repairView:Boolean=false,onDismiss: ()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope();val lifecycle=LocalLifecycleOwner.current
 val player=remember { ExoPlayer.Builder(context).build() }
 var autoPreview by remember { mutableStateOf(false) };var renderRevision by remember { mutableStateOf(0) }
 var bypassAll by remember { mutableStateOf(false) };var bypassDenoise by remember { mutableStateOf(false) };var bypassEq by remember { mutableStateOf(false) };var bypassGain by remember { mutableStateOf(false) };var bypassMatch by remember { mutableStateOf(false) }
 var denoise by remember { mutableStateOf(initialSpectral && DenoiseAvailability.SPECTRAL_PROFILE) };var eqEnabled by remember { mutableStateOf(false) }
 var webPolicy by remember {mutableStateOf(2)}
 var engine by remember { mutableStateOf(if(initialSpectral && DenoiseAvailability.SPECTRAL_PROFILE)"Spectral profile" else "GTCRN") };var denoiseMix by remember { mutableStateOf(100) };var eqMix by remember { mutableStateOf(100) }
 var useGain by remember { mutableStateOf(false) };var gainText by remember { mutableStateOf("0") }
 var usePeakMatch by remember { mutableStateOf(false) };var appliedMatch by remember { mutableStateOf<Double?>(null) }
 var roomEnabled by remember {mutableStateOf(initialRoom)}
 var roomBypass by remember {mutableStateOf(false)}
 var roomAmount by remember {mutableStateOf(100)}
 var roomModelStatus by remember {mutableStateOf("Not checked")}
 var roomModelBusy by remember {mutableStateOf(false)}
 var showRoomDownloadNotice by remember{mutableStateOf(false)}
 var roomDownloadJob by remember {mutableStateOf<Job?>(null)}
 val latestRoomDownload=rememberUpdatedState(roomDownloadJob)
 DisposableEffect(Unit) {onDispose {latestRoomDownload.value?.cancel()}}
 val roomFolderPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {uri ->if(uri!=null)try {RoomModelFolder.choose(context,uri);roomModelStatus="Selected folder: "+uri.toString()}catch(e:Exception){roomModelStatus=e.message ?: "Cannot retain selected folder"}}
 var gapsEnabled by remember {mutableStateOf(false)}
 var gapsBypass by remember {mutableStateOf(false)}
 var gapSettings by remember {mutableStateOf(GapShortening.Parameters())}
 var timelinePair by remember {mutableStateOf<Pair<File,File>?>(null)}
 var repairTool by remember {mutableStateOf(SoundRepairPlan.Tool.CLICK)}
 var repairMenu by remember {mutableStateOf(false)}
 var plosiveEnabled by remember {mutableStateOf(false)}
 var plosiveBypass by remember {mutableStateOf(false)}
 var plosiveSettings by remember {mutableStateOf(IntervalRepair.Parameters(mode=IntervalRepair.Mode.PLOSIVE))}
 var breathEnabled by remember {mutableStateOf(false)}
 var breathBypass by remember {mutableStateOf(false)}
 var breathSettings by remember {mutableStateOf(IntervalRepair.Parameters(mode=IntervalRepair.Mode.BREATH))}
 var clickEnabled by remember {mutableStateOf(initialClick)}
 var clickBypass by remember {mutableStateOf(false)}
 var clickSettings by remember {mutableStateOf(ClickRepair.Parameters())}
 var spectralSettings by remember {mutableStateOf(SpectralNoise.Parameters())}
 var humEnabled by remember {mutableStateOf(initialHum)}
 var humBypass by remember {mutableStateOf(false)}
 var humSettings by remember {mutableStateOf(HumRepair.Parameters())}
 var sileroEnabled by remember {mutableStateOf(initialSilero)}
 var sileroBypass by remember {mutableStateOf(false)}
 var sileroSettings by remember {mutableStateOf(SileroAudio.Parameters())}
 var dynamics by remember { mutableStateOf(DynamicsAudio.Kind.values().map { DynamicsBlock(DynamicsAudio.Parameters(it),it==initialDynamics) }) }
 var dynamicsReport by remember { mutableStateOf(listOf<String>()) }
 var normalizers by remember { mutableStateOf(if(standaloneNormalize) listOf(NormalizeBlock(position=4)) else listOf<NormalizeBlock>()) };var normalizeReport by remember { mutableStateOf(listOf<String>()) }
 var suppression by remember { mutableStateOf(-15) }
 var continuous by remember { mutableStateOf<ContinuousPreview?>(null) };val latestContinuous=rememberUpdatedState(continuous)
 var levelMatch by remember {mutableStateOf(false)}
 var finalMeasurement by remember {mutableStateOf<String?>(null)}
 var measuring by remember {mutableStateOf(false)}
 var matchReport by remember {mutableStateOf<String?>(null)}
 val matchGains=remember {mutableMapOf<Pair<File,File>,Pair<Float,Float>>()}
 var listening by remember { mutableStateOf("Original") }
 var eq by remember { mutableStateOf(EqSnapshot.capture(EqEngine())) };var editingEq by remember { mutableStateOf<EqEngine?>(null) }
 var draft by remember { mutableStateOf<EnhancementDraft?>(null) };var busy by remember { mutableStateOf(false) };var saving by remember { mutableStateOf(false) };var ready by remember { mutableStateOf(false) }
 var job by remember { mutableStateOf<Job?>(null) };var message by remember { mutableStateOf<String?>(null) };var peak by remember { mutableStateOf<Double?>(null) };var overrange by remember { mutableStateOf(false) }
 var playing by remember { mutableStateOf(false) }
 var position by remember { mutableStateOf(0L) };var duration by remember { mutableStateOf(0L) };var loop by remember { mutableStateOf(false) }
 val retiredPreviews=remember { java.util.Collections.synchronizedList(mutableListOf<ContinuousPreview>()) }
 val leases=remember { java.util.Collections.synchronizedMap(mutableMapOf<EnhancementDraft,PreviewLease>()) }
 val latestDraft=rememberUpdatedState(draft);val latestJob=rememberUpdatedState(job)
 fun stopContinuous() {
  continuous?.let { val seek=it.positionMs;val play=it.playing;it.close();retiredPreviews.add(it);continuous=null;player.seekTo(seek);player.playWhenReady=play }
 }
 fun audition(file: File) { timelinePair=null; if(file==recording.file) continuous?.let { it.replacePair(recording.file,recording.file,AlignedPreviewPcm.Side.ORIGINAL);listening="Original";return };stopContinuous();listening="Original or file playback";val seek=player.currentPosition;val play=player.playWhenReady;player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.prepare();player.seekTo(seek);player.playWhenReady=play }
 fun compare(requested: Pair<File,File>,label: String,changedTimeline:Pair<File,File>?=null) {
  val before=WavIO.read(requested.first);val after=WavIO.read(requested.second)
  val unequal=before.dataSize/before.frameSize!=after.dataSize/after.frameSize
  val timeChanged=draft?.let{owner->(requested==owner.wholePair() && owner.stagePair(975)!=null) || requested==owner.stagePair(975)} ?: false
  timelinePair=changedTimeline ?: requested.takeIf {unequal || timeChanged}
  val pair=if(unequal)requested.second to requested.second else requested
  val gains=if(timelinePair!=null)1f to 1f else matchGains[pair] ?: (1f to 1f)
  val owner=draft ?: return
  val lease=leases.getOrPut(owner) { PreviewLease { owner.close();leases.remove(owner) } }
  val release=lease.acquire()
  val existing=continuous
  try {
   if(existing!=null)existing.replacePair(pair.first,pair.second,AlignedPreviewPcm.Side.PROCESSED,release,gains.first,gains.second)
   else {
    val seek=player.currentPosition;val play=player.playWhenReady;player.pause()
    continuous=ContinuousPreview(pair.first,pair.second,released=release,failure={ e ->scope.launch { AppLog.error("Enhancement comparison failed",e);message="Comparison failed. The details are in the log." } },initialOriginalGain=gains.first,initialProcessedGain=gains.second).also {it.seekTo(seek);it.loop=loop;it.playing=play}
   }
  } catch(e:Exception) {release();throw e}
  continuous?.matchLevels=levelMatch && timelinePair==null
  if(timelinePair!=null)continuous?.seekTo(0)
  matchReport="Listening-only RMS attenuation: input "+gains.first+", output "+gains.second+". Removed stays the raw aligned difference. Not loudness matching."
  if(timelinePair!=null)matchReport="Changed timelines: input/result restart at zero; removed subtraction and RMS matching disabled. Later same-timeline stage comparisons remain available."
  listening=label
 }
 fun pendingOriginal() {
  timelinePair=null
  continuous?.let { it.invalidateResult();it.replacePair(recording.file,recording.file,AlignedPreviewPcm.Side.ORIGINAL) }
  listening="Original while updating chain"
 }
 fun invalidate() {finalMeasurement=null;renderRevision++;normalizeReport=emptyList();dynamicsReport=emptyList();appliedMatch=null;ready=false;peak=null;overrange=false;message=null;pendingOriginal() }
 DisposableEffect(Unit) {
  player.setMediaItem(MediaItem.fromUri(Uri.fromFile(recording.file)));player.prepare()
  val observer=LifecycleEventObserver { _,event ->if(event==Lifecycle.Event.ON_STOP) { player.pause();latestContinuous.value?.playing=false } };lifecycle.lifecycle.addObserver(observer)
  val listener=object: androidx.media3.common.Player.Listener {
   override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
    AppLog.error("Enhancement file playback failed",error)
    message="The player stopped on this file. Original unchanged."
   }
  }
  player.addListener(listener)
  onDispose { lifecycle.lifecycle.removeObserver(observer);player.removeListener(listener);val pending=latestJob.value;pending?.cancel();player.release()
   val preview=latestContinuous.value;preview?.close()
   val close={ Thread { runCatching { preview?.awaitClosed();synchronized(retiredPreviews) { retiredPreviews.toList() }.forEach { it.awaitClosed() };synchronized(leases) { leases.values.toList() }.forEach { it.retire() };latestDraft.value?.let { if(!leases.containsKey(it))it.close() } } }.start();Unit };if(pending==null) close() else pending.invokeOnCompletion { close() }
  }
 }
 LaunchedEffect(player) { while(isActive) { position=continuous?.positionMs ?: player.currentPosition.coerceAtLeast(0);duration=continuous?.durationMs ?: player.duration.coerceAtLeast(0);playing=continuous?.playing ?: player.isPlaying;delay(200) } }
 LaunchedEffect(autoPreview,renderRevision) {
  if(!autoPreview)return@LaunchedEffect
  delay(350)
   ready=false;busy=true;message=null;peak=null;overrange=false;pendingOriginal()
   val useDenoise=EffectBypass.applies(denoise,bypassDenoise,bypassAll);val useEq=EffectBypass.applies(eqEnabled,bypassEq,bypassAll);val selected=engine;val selectedWebPolicy=webPolicy;val dm=denoiseMix;val em=eqMix;val suppress=suppression;val snapshot=eq;val gainEnabled=EffectBypass.applies(useGain,bypassGain,bypassAll);val gain=gainText;val matchEnabled=EffectBypass.applies(usePeakMatch,bypassMatch,bypassAll);val blocks=normalizers.toList();val skipAll=bypassAll;val dynamicsBlocks=dynamics.toList();val vadEnabled=EffectBypass.applies(sileroEnabled,sileroBypass,bypassAll);val vadSettings=sileroSettings;val useHum=EffectBypass.applies(humEnabled,humBypass,bypassAll);val humParameters=humSettings;val spectralParameters=spectralSettings;val useClick=EffectBypass.applies(clickEnabled,clickBypass,bypassAll);val clickParameters=clickSettings;val useRoom=EffectBypass.applies(roomEnabled,roomBypass,bypassAll);val roomMix=roomAmount
   val useGaps=EffectBypass.applies(gapsEnabled,gapsBypass,bypassAll);val gapsParameters=gapSettings
   val repairPlan=SoundRepairPlan(clickParameters.takeIf {useClick},humParameters.takeIf {useHum},plosiveSettings.takeIf {EffectBypass.applies(plosiveEnabled,plosiveBypass,bypassAll)},breathSettings.takeIf {EffectBypass.applies(breathEnabled,breathBypass,bypassAll)})
   job=kotlin.coroutines.coroutineContext[Job]
   run {
    var fresh: EnhancementDraft?=null
    try {
     val result=withContext(Dispatchers.IO) {
      val coroutine=kotlin.coroutines.coroutineContext;val cancel={ !coroutine.isActive }
      val next=EnhancementDraft(recording.file,context.cacheDir,cancel);fresh=next
      val reports=mutableListOf<String>()
      fun normalizeAt(position: Int) {
       blocks.filter { it.position==position }.forEachIndexed { index,block ->
        if(!EffectBypass.applies(true,block.bypass,skipAll)) return@forEachIndexed
        val request=Normalization.Request(block.mode,block.target.toDoubleOrNull() ?: error("Enter target for every Normalize block"),if(block.mode!=Normalization.Mode.PEAK) block.ceiling.toDoubleOrNull() ?: error("Enter true-peak ceiling") else null)
        val result=next.renderNormalize(EnhancementSlots.normalize(position,index),request)
        val gain=com.fathi.voicerecorder.SpokenLevel.db(result.plan.appliedGainDb,"dB")
        val achieved=result.achieved?.let { com.fathi.voicerecorder.SpokenLevel.db(it.lufs,"loudness units")+", "+com.fathi.voicerecorder.SpokenLevel.db(it.truePeakDb,"true peak decibels") } ?: "sample-peak target "+(block.target.toDoubleOrNull()?.let { com.fathi.voicerecorder.SpokenLevel.db(it) } ?: block.target)
        reports.add("Normalize "+(blocks.indexOf(block)+1)+": gain "+gain+" dB, "+achieved+(if(result.plan.capped) ". Requested loudness target NOT reached because of ceiling/headroom." else ".")+" Later stages may change these values."+(if(block.mode==Normalization.Mode.LUFS_LIMITER)" Gain is the pre-limiter request, not a constant final gain. Compare achieved loudness to target; limiting can prevent reaching it." else ""))
       }
      }
      normalizeAt(0)
      if(useDenoise && dm>0)DenoiseAvailability.requireAvailable(selected)
      if(useDenoise && dm>0 && selected=="SpeexDSP") next.renderOriginalDenoise(dm,900) { input,output ->
       val info=WavIO.read(input)
       require(info.encoding==1 && info.bits==16 && info.sampleRate in SpeexAudio.rates) { "Speex needs the original PCM16 at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz. Nothing is converted from float to 16-bit for you." }
       val processors=mutableListOf<SpeexRuntime>()
       try { repeat(info.channels) { processors.add(SpeexRuntime(info.sampleRate,suppress)) };SpeexAudio.render(input,output,processors,cancel) }
       finally { processors.forEach { it.close() } }
      }
      else if(useDenoise && dm>0 && selected=="WebRTC NSx") next.renderOriginalDenoise(dm,900) {input,output ->WebrtcAudio.render(input,output,selectedWebPolicy,cancel)}
      else if(useDenoise && dm>0 && selected=="Spectral profile") next.renderDenoise(900) {input,output ->
       val wet=File(input.parentFile,"spectral_"+UUID.randomUUID()+".wav")
       try {SpectralNoise.render(input,wet,spectralParameters,cancel);AlignedPreviewPcm.save(input,wet,output,dm,cancel)} finally {wet.delete()}
      }
      else if(useDenoise && dm>0) next.renderDenoise(900) { input,output ->
       val wet=File(input.parentFile,"neural_"+UUID.randomUUID()+".wav")
       try {
        if(selected=="GTCRN") GtcrnRuntime(context).use { GtcrnAudio.render(input,wet,it,100,cancel) }
        else error("Unknown denoise engine")
        AlignedPreviewPcm.save(input,wet,output,dm,cancel)
       } finally { wet.delete() }
      }
      if(useRoom && roomMix>0) next.renderDenoise(950) {input,output ->RoomRuntime(context,cancel).use {RoomAudio.render(input,output,roomMix,it,cancel)}}
      if(useGaps) {
       val gap=next.renderGaps(gapsParameters)
       val rate=WavIO.read(next.latest()).sampleRate
       reports.add("Gap stage: "+gap.shortenedGaps+" cuts; before "+gap.inputFrames.toDouble()/rate+" seconds, after "+gap.outputFrames.toDouble()/rate+" seconds. Later interval settings use shortened timeline.")
      }
      normalizeAt(1)
      repairPlan.render(next,cancel)
      if(vadEnabled) next.renderDenoise(1500) {input,output ->val rate=WavIO.read(input).sampleRate;SileroRuntime(context,rate).use {SileroAudio.render(input,output,vadSettings,it,cancel)}}
      if(useEq && em>0) next.renderEq(snapshot,em,1900)
      normalizeAt(2)
      val dynamicsReports=mutableListOf<String>()
      fun dynamicsAt(final: Boolean) {
       dynamicsBlocks.filter { (it.parameters.kind==DynamicsAudio.Kind.LIMITER)==final }.forEach { block ->
        if(EffectBypass.applies(block.enabled,block.bypass,skipAll)) {
         val report=next.renderDynamics(block.slot,block.parameters)
         dynamicsReports.add(block.parameters.kind.label+": maximum detector gain reduction "+com.fathi.voicerecorder.SpokenLevel.db(report.maximumGainReductionDb,"dB")+". Later stages can change peaks.")
        }
       }
      }
      dynamicsAt(false)
      if(gainEnabled) next.renderGain(gain.toDoubleOrNull() ?: error("Enter a valid gain in decibels"),2900)
      normalizeAt(3)
      val match=if(matchEnabled) next.renderPeakMatch(3900) else null
      normalizeAt(4)
      dynamicsAt(true)
      val pairs=(listOf(next.wholePair())+(listOf(900,950,975,1350,1400,1410,1420,1500,1900,2100,2200,2300,2900,3900,4900)+blocks.map {EnhancementSlots.normalize(it.position,blocks.filter {b ->b.position==it.position}.indexOf(it))}).mapNotNull {next.stagePair(it)}).distinct()
      val listenGains=pairs.associateWith { pair ->
       ListeningLevelMatch.gains(WavAnalysis.measure(pair.first,cancel),WavAnalysis.measure(pair.second,cancel))
      }
      Triple(Triple(next,match,WavAnalysis.measure(next.latest(),cancel).channels.maxOf { it.samplePeak }),Pair(reports.toList(),dynamicsReports.toList()),listenGains)
     }
     ensureActive()
     matchGains.clear();matchGains.putAll(result.third);val old=draft;draft=result.first.first;fresh=null;old?.let { previous -> leases[previous]?.retire() ?: previous.close() };appliedMatch=result.first.second;peak=result.first.third;normalizeReport=result.second.first;dynamicsReport=result.second.second;ready=true;message="Draft rendered. Review before saving."
     draft?.let { compare(it.wholePair(),"Current whole chain") }
    } catch(e: CancellationException) { throw e }
    catch(e: Exception) { AppLog.error("Enhancement render failed",e);message=e.message ?: "Render failed. Original unchanged." }
    finally { fresh?.close();busy=false }
   }
 }
 fun startRoomDownload(){roomModelBusy=true;roomDownloadJob=scope.launch {try {withContext(Dispatchers.IO) {val c=kotlin.coroutines.coroutineContext;RoomModelFolder.load(context,true) {!c.isActive} };roomModelStatus="Verified exact model; Android inference remains unverified"}catch(e:CancellationException){throw e}catch(e:Exception){roomModelStatus=e.message ?: "Model operation failed; existing files unchanged";AppLog.error("Room model operation failed",e)}finally{roomModelBusy=false}}}
 if(showRoomDownloadNotice)RoomDownloadNoticeDialog(onCancel={showRoomDownloadNotice=false})
 AlertDialog(onDismissRequest=onDismiss,title={ Text(if(repairView)"Sound repair draft" else initialDynamics?.label?.plus(" draft") ?: if(standaloneNormalize) "Normalize draft" else "Enhancement draft") },text={ Column(Modifier.heightIn(max=600.dp)) {
 Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
  FileEffectsStrip(recording.file,!busy && !saving,beforeOpen={pendingOriginal()})
  Text("Ordered chain: denoise, neural room dereverb, gap shortening, repair, speech gate, EQ, compressor, saturation, de-esser, fixed gain, original sample-peak match, final sample-peak limiter. Repeatable constant-gain Normalize at selected boundaries. Stages start off except an explicitly selected file effect. Local float working files preserve original rate/channels. Other requested stages are not implemented here. Original stays unchanged until a separate copy is saved.")
  BypassControl("Bypass whole enhancement chain",bypassAll,!saving) { bypassAll=it;invalidate() }
  Text("Checked Bypass skips processing for preview and the separate saved result, retaining settings. Uncheck to process again. Original / result / difference are listening choices only. Whole-chain bypass skips every stage; stage bypass skips only that stage.")
  if(!repairView) {
  Row {Checkbox(checked=roomEnabled,enabled=!saving,onCheckedChange={roomEnabled=it;invalidate()},modifier=Modifier.semantics {contentDescription="Include neural room dereverb stage"});Text("Include neural room dereverb, after denoise")}
  if(roomEnabled) {
   BypassControl("Bypass neural room dereverb",roomBypass,!saving) {roomBypass=it;invalidate()}
   EffectValueControl("Room dereverb original to processed mix",roomAmount,0..100,"%",!saving) {roomAmount=it;invalidate()}
   TextButton(enabled=!saving,onClick={roomAmount=100;roomBypass=false;invalidate()}) {Text("Reset room amount and bypass")}
   Text("0% is original, 100% is full model result, 50% mixes both. Not a measured percent of room removed. Runs at 44100 hertz: a working copy is converted there and back to the file rate, one resample in each direction, and stereo is kept with a fresh model per channel. Mono or stereo in. Local CPU, fixed 8.71 second windows. Android RAM and speed not accepted; host peak about 1.3 GiB. Cancel is checked between model calls. Voice tone and music may change. Separate output only.")
   Text("Model weights: GPL-3.0, 60,241,089 bytes. Not bundled or redownloaded when exact reusable file is valid. Distribution compliance remains to be reviewed. Default folder, used only when no custom folder is selected: "+java.io.File(LargeModelStore.modelRoot(),"النمازج").absolutePath)
   if(roomModelBusy) TextButton(onClick={roomDownloadJob?.cancel()}) {Text("Cancel room model download")}
   TextButton(enabled=!roomModelBusy && !busy && !saving,onClick={roomFolderPicker.launch(RoomModelFolder.selected(context))}) {Text("Choose room model storage folder")}
   Text("Room model: "+roomModelStatus)
   TextButton(enabled=!roomModelBusy && !busy && !saving,onClick={startRoomDownload()}) {Text("Download or verify reusable room model")}
   TextButton(enabled=!roomModelBusy,onClick={showRoomDownloadNotice=true}){Text("Read room model licence, source and personal-use notice")}
  }
  BypassControl("Include quiet gap shortening stage",gapsEnabled,!saving) {gapsEnabled=it;invalidate()}
  if(gapsEnabled) {
   BypassControl("Bypass quiet gap shortening stage",gapsBypass,!saving) {gapsBypass=it;invalidate()}
   GapStageControls(gapSettings,!saving) {gapSettings=it;invalidate()}
  }
  Row { Checkbox(checked=denoise,enabled=!saving,onCheckedChange={ denoise=it;invalidate() });Text("Include denoise stage") }
  if(denoise) {
   BypassControl(if(engine=="WebRTC NSx")"Bypass WebRTC NSx" else "Bypass denoise stage",bypassDenoise,!saving) { bypassDenoise=it;invalidate() }
   for(name in listOf("Spectral profile","SpeexDSP","WebRTC NSx","GTCRN").filter {DenoiseAvailability.available(it)}) TextButton(enabled=!saving,onClick={ engine=name;invalidate() }) { Text((if(engine==name) "Selected: " else "")+name) }
   if(engine!="WebRTC NSx")Text("Neural stages run at their own rate: GTCRN and FullSubNet at 16 kilohertz, DeepFilterNet at 48 kilohertz, Silero at 8 kilohertz or 16 kilohertz. Studio Pro converts a working copy to that rate and back to the file rate afterwards, one resample in each direction, and keeps stereo: each channel gets a fresh model, never averaged. Your file is not changed. Speex uses the original PCM16 at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz, mono or stereo, with separate state per channel; AGC off.")
   if(engine=="Spectral profile") {
    SpectralNoiseControls(spectralSettings,!saving && !busy,recording.file,{player.pause();continuous?.playing=false}) {spectralSettings=it;invalidate()}
    TextButton(enabled=!saving,onClick={spectralSettings=SpectralNoise.Parameters();invalidate()}) {Text("Reset spectral profile settings")}
   }
   if(engine=="WebRTC NSx") {WebrtcPolicyControls(webPolicy,!saving){webPolicy=it;invalidate()};TextButton(enabled=!saving,onClick={webPolicy=WebrtcControls.DEFAULT_POLICY;denoiseMix=100;bypassDenoise=false;levelMatch=false;continuous?.matchLevels=false;invalidate()}){Text("Reset WebRTC settings")}}
   if(engine=="SpeexDSP") EffectValueControl("Speex noise suppression",suppression,-100..0," dB",!saving) { suppression=it;invalidate() }
   EffectValueControl(if(engine=="WebRTC NSx")"Wet mix percent" else "Denoise app mix",denoiseMix,0..100,"%",!saving) { denoiseMix=it;invalidate() }
  }
  }
  Text("Sound repair order: click, hum, selected plosive, selected breath. Switching the selected tool only changes the controls shown and retains every enabled tool and its settings. Preview and save apply all enabled tools. Interval tools process one selected interval each; they are not automatic recognition.")
  if(repairView) Box {
   TextButton(enabled=!saving,onClick={repairMenu=true}) {Text("Repair tool: "+repairTool.label)}
   DropdownMenu(expanded=repairMenu,onDismissRequest={repairMenu=false}) {
    SoundRepairPlan.Tool.values().forEach {tool ->DropdownMenuItem(text={Text(tool.label)},onClick={repairTool=tool;repairMenu=false})}
   }
  }
  if(!repairView || repairTool==SoundRepairPlan.Tool.CLICK) {
  run {
   val saved=remember{Settings(context)}
   var windowMs by remember{mutableStateOf(saved.clickWindowMs)};var thresholdDb by remember{mutableStateOf(saved.clickThresholdDb)}
   Text("Defaults for the Repair click command in the multitrack editor. They are saved on this phone and used every time.",modifier=Modifier.semantics{heading()})
   EffectValueControl("Repair click window",windowMs,5..500," milliseconds, default 40",!saving) {windowMs=it;saved.clickWindowMs=it}
   EffectValueControl("Repair click threshold",thresholdDb,-80..0," decibels, default minus 40",!saving) {thresholdDb=it;saved.clickThresholdDb=it}
   TextButton(enabled=!saving,onClick={windowMs=ClickFix.DEFAULT_WINDOW_MS.toInt();thresholdDb=ClickFix.SETTINGS.thresholdDb.toInt();saved.clickWindowMs=windowMs;saved.clickThresholdDb=thresholdDb}) {Text("Reset repair click defaults to 40 milliseconds and minus 40 decibels")}
  }
  BypassControl("Include isolated click repair",clickEnabled,!saving) {clickEnabled=it;invalidate()}
  if(clickEnabled) {
   BypassControl("Bypass isolated click repair",clickBypass,!saving) {clickBypass=it;invalidate()}
   Text("Conservative single-sample impulse repair, not all mouth clicks. A local median and contrast test finds isolated spikes. Strong settings can alter consonants/transients. Radius is samples, not milliseconds. Review the difference before saving.")
   EffectValueControl("Click minimum deviation",clickSettings.thresholdDb.toInt(),-80..0," decibels",!saving) {clickSettings=clickSettings.copy(thresholdDb=it.toDouble());invalidate()}
   EffectValueControl("Click contrast ratio",clickSettings.contrast.toInt(),1..30,":1",!saving) {clickSettings=clickSettings.copy(contrast=it.toDouble());invalidate()}
   EffectValueControl("Click neighbor radius",clickSettings.radius,2..32," samples each side",!saving) {clickSettings=clickSettings.copy(radius=it);invalidate()}
   EffectValueControl("Click repair wet mix",clickSettings.amount,0..100,"%",!saving) {clickSettings=clickSettings.copy(amount=it);invalidate()}
   TextButton(enabled=!saving,onClick={clickSettings=ClickRepair.Parameters();invalidate()}) {Text("Reset isolated click repair")}
  }
  }
  if(!repairView || repairTool==SoundRepairPlan.Tool.HUM) {
  BypassControl("Include mains hum repair",humEnabled,!saving) {humEnabled=it;invalidate()}
  if(humEnabled) {
   BypassControl("Bypass mains hum repair",humBypass,!saving) {humBypass=it;invalidate()}
   Text("Dedicated harmonic notch bank, not automatic hum detection. Removes selected fundamental and harmonics, can remove voice energy at those frequencies. Runs after denoise, before Silero and EQ.")
   TextButton(enabled=!saving,onClick={humSettings=humSettings.copy(fundamentalHz=50.0);invalidate()}) {Text("50 Hz mains preset")}
   TextButton(enabled=!saving,onClick={humSettings=humSettings.copy(fundamentalHz=60.0);invalidate()}) {Text("60 Hz mains preset")}
   EffectValueControl("Hum fundamental",humSettings.fundamentalHz.toInt(),20..200," Hz",!saving) {humSettings=humSettings.copy(fundamentalHz=it.toDouble());invalidate()}
   EffectValueControl("Hum harmonics",humSettings.harmonics,1..20," harmonics",!saving) {humSettings=humSettings.copy(harmonics=it);invalidate()}
   EffectValueControl("Hum notch Q",humSettings.q.toInt(),1..100,"",!saving) {humSettings=humSettings.copy(q=it.toDouble());invalidate()}
   EffectValueControl("Hum removal wet mix",humSettings.amount,0..100,"%",!saving) {humSettings=humSettings.copy(amount=it);invalidate()}
   TextButton(enabled=!saving,onClick={humSettings=HumRepair.Parameters();invalidate()}) {Text("Reset hum repair settings")}
  }
  }
  for(tool in listOf(SoundRepairPlan.Tool.PLOSIVE,SoundRepairPlan.Tool.BREATH)) {
   if(!repairView || repairTool==tool) {
    val plosive=tool==SoundRepairPlan.Tool.PLOSIVE
    val included=if(plosive)plosiveEnabled else breathEnabled
    val bypassed=if(plosive)plosiveBypass else breathBypass
    val parameters=if(plosive)plosiveSettings else breathSettings
    BypassControl("Include "+tool.label,included,!saving) {if(plosive)plosiveEnabled=it else breathEnabled=it;invalidate()}
    if(included) {
     BypassControl("Bypass "+tool.label,bypassed,!saving) {if(plosive)plosiveBypass=it else breathBypass=it;invalidate()}
     RepairIntervalControls(parameters,!saving) {if(plosive)plosiveSettings=it else breathSettings=it;invalidate()}
    }
   }
  }
  Text("Enabled repair tools: "+listOfNotNull(if(clickEnabled)"click" else null,if(humEnabled)"hum" else null,if(plosiveEnabled)"plosive" else null,if(breathEnabled)"breath" else null).joinToString().ifEmpty {"none"}+". Bypassed tools retain settings but do not process.")
  if(!repairView) {
  BypassControl("Include Silero speech gate",sileroEnabled,!saving) {sileroEnabled=it;invalidate()}
  if(sileroEnabled) {
   BypassControl("Bypass Silero speech gate",sileroBypass,!saving) {sileroBypass=it;invalidate()}
   SileroControls(sileroSettings,!saving) {sileroSettings=it;invalidate()}
   TextButton(enabled=!saving,onClick={sileroSettings=SileroAudio.Parameters();invalidate()}) {Text("Reset Silero gate settings")}
  }
  Row { Checkbox(checked=eqEnabled,enabled=!saving,onCheckedChange={ eqEnabled=it;invalidate() });Text("Include equalizer stage") }
  if(eqEnabled) {
   BypassControl("Bypass equalizer stage",bypassEq,!saving) { bypassEq=it;invalidate() }
   TextButton(enabled=ready && !busy && !saving,onClick={ editingEq=EqEngine() }) { Text("Edit neutral EQ snapshot with stage preview") }
   key(eq) {
    val savedPresetEngine=remember { EqEngine().also{eq.applyTo(it)} }
    EqPresetControl(savedPresetEngine) { eq=EqSnapshot.capture(savedPresetEngine);invalidate() }
   }
   Text("The preset control above loads or saves this rendered EQ snapshot, including region mutes. Loading changes this draft only. Streaming playback and PCM capture support the same finite-resolution mask; Android acceptance remains pending.")
   Text("Persistent frequency-region mute applies to rendered and streaming EQ paths. Enable/filter gain and region mute are separate. FFT resolution is rate/4096; narrow regions may be refused. Edges leak and ring, not perfect acoustic silence. Full EQ bypass skips the mask.")
   eq.bands.forEach{band->
    BypassControl("Mute saved frequency region of EQ band "+band.id+" at "+band.freqHz.toInt()+" Hz",!band.regionAudible,!saving){muted->eq=eq.copy(bands=eq.bands.map{if(it.id==band.id)it.copy(regionAudible=!muted)else it.copy()});invalidate()}
   }
   Text("Render the chain once before opening temporary EQ stage preview. Opening the neutral editor starts a new neutral snapshot, so use the saved snapshot mute controls separately.")
   EffectValueControl("Equalizer app mix",eqMix,0..100,"%",!saving) { eqMix=it;invalidate() }
  }
  Text("Dynamics order: compressor, saturation, de-esser after EQ, before fixed gain. Limiter runs last, after all Normalize blocks and peak match. Only the explicit loudness-plus-limiter Normalize mode includes its own limiter; otherwise Normalize is constant gain.")
  dynamics.forEach { block ->
   val kind=block.parameters.kind
   fun update(value: DynamicsBlock) { dynamics=dynamics.map { if(it.parameters.kind==kind)value else it };invalidate() }
   Row { Checkbox(checked=block.enabled,enabled=!saving,onCheckedChange={ update(block.copy(enabled=it)) },modifier=Modifier.semantics { contentDescription="Include "+kind.label+" stage" });Text("Include "+kind.label+" stage") }
   if(block.enabled) {
    BypassControl("Bypass "+kind.label+" stage",block.bypass,!saving) { update(block.copy(bypass=it)) }
    DynamicsControls(block.parameters,!saving) { update(block.copy(parameters=it)) }
    TextButton(enabled=!saving,onClick={ update(block.copy(parameters=DynamicsAudio.Parameters(kind))) }) { Text("Reset "+kind.label+" parameters to defaults") }
   }
  }
  Row { Checkbox(checked=useGain,enabled=!saving,onCheckedChange={ useGain=it;invalidate() });Text("Include fixed gain stage (dB)") }
  if(useGain) {
   BypassControl("Bypass fixed gain stage",bypassGain,!saving) { bypassGain=it;invalidate() }
   OutlinedTextField(value=gainText,onValueChange={ gainText=it;invalidate() },enabled=!saving,label={ Text("Constant gain in dB, starts at 0") },singleLine=true)
   Text("Positive raises every sample, negative lowers every sample. No limiter. Large gain can exceed full scale. Only finite representable gain is accepted; invalid gain cannot render.")
  }
  Row { Checkbox(checked=usePeakMatch,enabled=!saving,onCheckedChange={ usePeakMatch=it;invalidate() });Text("Include original peak match stage") }
  if(usePeakMatch) BypassControl("Bypass original peak match stage",bypassMatch,!saving) { bypassMatch=it;invalidate() }
  Text("Sample-peak match applies one constant gain to both channels so the result maximum sample magnitude matches the original WAV. Not perceived loudness, not loudness units, not true peak. Runs after fixed gain and can cancel its intended level. Off until you choose it. No original is changed.")
  Text("Repeatable Normalize. Up to 64 blocks per draft. Blocks at the same boundary run in creation order. Targets start blank. Peak uses sample decibels, not a true-peak ceiling. The loudness mode uses linked constant gain with a measured true-peak ceiling and explicit 0.5 dB technical headroom. No limiter. Measurements are estimates, not an absolute analog guarantee. Later effects can change peaks again.")
  Text("Analysis: libebur128 1.2.6 histogram with SpeexDSP 1.2.1 quality 10 analysis-only conversion below 48 kilohertz. Output rate and duration unchanged. Native Android execution still awaiting device acceptance.")
  TextButton(enabled=!saving && normalizers.size<64,onClick={ normalizers=normalizers+NormalizeBlock();invalidate() }) { Text("Add Normalize block") }
  normalizers.forEachIndexed { index,block ->
   fun update(value: NormalizeBlock) { normalizers=normalizers.map { if(it.id==block.id)value else it };invalidate() }
   Text("Normalize block "+(index+1))
   BypassControl("Bypass Normalize block "+(index+1),block.bypass,!saving) { update(block.copy(bypass=it)) }
   listOf("Before denoise","After denoise / before EQ","After EQ / before gain","After gain / before original peak match","After original peak match").forEachIndexed { pos,label ->
    TextButton(enabled=!saving,onClick={ update(block.copy(position=pos)) }) { Text((if(block.position==pos) "Selected: " else "")+label) }
   }
   Row {
    TextButton(enabled=!saving,onClick={ update(block.copy(mode=Normalization.Mode.PEAK)) }) { Text(if(block.mode==Normalization.Mode.PEAK) "Selected: Peak" else "Peak") }
    TextButton(enabled=!saving,onClick={ update(block.copy(mode=Normalization.Mode.LUFS)) }) { Text(if(block.mode==Normalization.Mode.LUFS) "Selected: LUFS" else "LUFS") }
   }
   TextButton(enabled=!saving,onClick={update(block.copy(mode=Normalization.Mode.LUFS_LIMITER))}){Text(if(block.mode==Normalization.Mode.LUFS_LIMITER)"Selected: LUFS plus limiter" else "LUFS plus limiter")}
   if(block.mode==Normalization.Mode.LUFS_LIMITER)Text("One linked-channel sample limiter after target gain: 5 ms lookahead, immediate attack, 150 ms release, full wet. Measured true-peak guard may add constant attenuation with 0.5 dB headroom. Achieved LUFS is reported, not guaranteed. No separate limiter is enabled automatically. If you enabled another limiter stage yourself, both will run; bypass it to avoid double limiting.")
   OutlinedTextField(value=block.target,onValueChange={ update(block.copy(target=it)) },enabled=!saving,label={ Text(if(block.mode==Normalization.Mode.PEAK) "Required target decibels" else "Required target LUFS") },singleLine=true)
   if(block.mode!=Normalization.Mode.PEAK) OutlinedTextField(value=block.ceiling,onValueChange={ update(block.copy(ceiling=it)) },enabled=!saving,label={ Text("Required true peak ceiling, true peak decibels") },singleLine=true)
   TextButton(enabled=!saving,onClick={ normalizers=normalizers.filterNot { it.id==block.id };invalidate() }) { Text("Remove Normalize block "+(index+1)) }
  }
  }
  Button(enabled=!saving,onClick={ if(autoPreview)renderRevision++ else autoPreview=true }) { Text(if(busy) "Updating preview" else if(autoPreview) "Retry current chain" else "Start automatic chain preview") }
  Text("After Start, settings schedule automatic full-chain recompute after 350 ms. Original remains audible while updating, never an old result labeled current. New aligned results replace pairs in the same player at block boundaries. Queued audio and computation cause latency, not instantaneous live inference.")
  Row {
   TextButton(onClick={ audition(recording.file) }) { Text("Original") }
   TextButton(enabled=ready && !busy,onClick={ draft?.let { compare(it.wholePair(),"Current whole chain") } }) { Text("Chain result") }
  }
  if(ready && !busy) {
   Text("Stage-aware comparison. Removed is input minus aligned output and may contain speech. Start at low volume.")
   Row {
    TextButton(onClick={ draft?.let { compare(it.wholePair(),"Whole chain") } }) { Text("Whole chain A/B") }
    TextButton(enabled=draft?.stagePair(900)!=null,onClick={ draft?.stagePair(900)?.let { compare(it,"Denoise stage") } }) { Text("Denoise A/B") }
    TextButton(enabled=draft?.stagePair(1900)!=null,onClick={ draft?.stagePair(1900)?.let { compare(it,"EQ stage, after denoise") } }) { Text("EQ A/B") }
   }
   Row {
    TextButton(enabled=draft?.stagePair(2900)!=null,onClick={ draft?.stagePair(2900)?.let { compare(it,"Fixed gain stage") } }) { Text("Gain A/B") }
    TextButton(enabled=draft?.stagePair(3900)!=null,onClick={ draft?.stagePair(3900)?.let { compare(it,"Original sample-peak match stage") } }) { Text("Peak match A/B") }
   }
   TextButton(enabled=draft?.stagePair(950)!=null,onClick={draft?.stagePair(950)?.let {compare(it,"Neural room dereverb stage, not pure room residual")}}) {Text("Room dereverb A/B")}
   TextButton(enabled=draft?.stagePair(1350)!=null,onClick={draft?.stagePair(1350)?.let {compare(it,"Isolated click repair stage")}}) {Text("Click repair A/B")}
   TextButton(enabled=draft?.stagePair(1400)!=null,onClick={draft?.stagePair(1400)?.let {compare(it,"Mains hum repair stage")}}) {Text("Hum repair A/B")}
   TextButton(enabled=draft?.stagePair(1500)!=null,onClick={draft?.stagePair(1500)?.let {compare(it,"Silero speech gate stage")}}) {Text("Silero gate A/B")}
   TextButton(enabled=draft?.stagePair(1410)!=null,onClick={draft?.stagePair(1410)?.let {compare(it,"Selected plosive repair stage")}}) {Text("Plosive repair A/B")}
   TextButton(enabled=draft?.stagePair(1420)!=null,onClick={draft?.stagePair(1420)?.let {compare(it,"Selected breath repair stage")}}) {Text("Breath repair A/B")}
   TextButton(enabled=draft?.stagePair(975)!=null,onClick={draft?.stagePair(975)?.let {compare(it,"Quiet gaps, changed timeline")}}) {Text("Gap stage input / result")}
   if(continuous!=null) Row {
    TextButton(onClick={ val pair=timelinePair;if(pair!=null)compare(pair.first to pair.first,"Input timeline from start",pair) else continuous?.side=AlignedPreviewPcm.Side.ORIGINAL }) { Text(if(engine=="WebRTC NSx")"Listen to Original" else "Stage input") }
    TextButton(onClick={val pair=timelinePair;if(pair!=null)compare(pair.second to pair.second,"Result timeline from start",pair) else continuous?.side=AlignedPreviewPcm.Side.PROCESSED }) { Text(if(engine=="WebRTC NSx")"Listen to Processed" else "Stage output") }
    TextButton(enabled=timelinePair==null,onClick={ continuous?.side=AlignedPreviewPcm.Side.REMOVED }) { Text(if(engine=="WebRTC NSx")"Listen to Removed" else "Removed") }
   }
  }
  Row {Checkbox(checked=levelMatch,enabled=timelinePair==null,onCheckedChange={levelMatch=it;continuous?.matchLevels=it && timelinePair==null},modifier=Modifier.semantics {contentDescription="Match listening level"});Text("Match listening level")}
  SpokenNotice(matchReport)
  Text("Listening: "+listening)
  appliedMatch?.let { Text("Applied sample-peak match gain: "+com.fathi.voicerecorder.SpokenLevel.db(20*kotlin.math.log10(it),"decibels")+" (one gain, linked channels)") }

  peak?.let { p -> Text("Sample peak: "+if(p==0.0) "silence" else com.fathi.voicerecorder.SpokenLevel.db(20*kotlin.math.log10(p)))
   if(p>=1) { Text("Float result reaches full scale. Playback/conversion can clip. The final selected settings did not keep samples below full scale.");Row { Checkbox(checked=overrange,onCheckedChange={ overrange=it });Text("Keep overrange float result") } }
  }
  normalizeReport.forEach { Text(it) }
  dynamicsReport.forEach { Text(it) }
  if(ready && !busy) TextButton(enabled=!measuring,onClick={
   val owner=draft ?: return@TextButton
   val lease=leases.getOrPut(owner) {PreviewLease {owner.close();leases.remove(owner)}}.acquire()
   measuring=true
   scope.launch {try {
    val measured=withContext(Dispatchers.IO) {val coroutine=kotlin.coroutines.coroutineContext;LoudnessWavAnalysis.measure(owner.latest()) {!coroutine.isActive}}
    if(draft===owner && ready)finalMeasurement="Final measured result: "+com.fathi.voicerecorder.SpokenLevel.db(measured.lufs,"loudness units")+", "+com.fathi.voicerecorder.SpokenLevel.db(measured.truePeakDb,"true peak decibels")+" (estimate). Maximum stage gain reductions are listed above."
   } catch(e: CancellationException) {throw e} catch(e: Exception) {message="Final measurement failed. The details are in the log.";AppLog.error("Final enhancement measurement failed",e)} finally {lease();measuring=false}}
  }) {Text(if(measuring) "Measuring final loudness and true peak" else "Measure final loudness and true peak")}
  SpokenNotice(finalMeasurement)
  if(ready && !busy) dynamics.forEach { block ->
   TextButton(enabled=draft?.stagePair(block.slot)!=null,onClick={ draft?.stagePair(block.slot)?.let { compare(it,block.parameters.kind.label+" stage") } }) { Text(block.parameters.kind.label+" A/B") }
  }
  if(ready && !busy) normalizers.forEachIndexed { index,block ->
   val slot=EnhancementSlots.normalize(block.position,normalizers.filter { it.position==block.position }.indexOf(block))
   TextButton(onClick={ draft?.stagePair(slot)?.let { compare(it,"Normalize block "+(index+1)) } }) { Text("Normalize "+(index+1)+" A/B") }
  }
  WorkingAudioReadout(recording.file,message?.takeIf{it.startsWith("Saved separate recording:")})
  SpokenNotice(message)
 }
 HorizontalDivider()
  PreviewControls(recording.name,position,duration,playing,loop,
   onSeek={ continuous?.seekTo(it) ?: player.seekTo(it) },
   onToggle={ continuous?.let { it.togglePlaying() } ?: run { if(player.isPlaying) player.pause() else { if(player.playbackState==androidx.media3.common.Player.STATE_ENDED) player.seekTo(0);player.play() } } },
   onLoop={ loop=it;continuous?.loop=it;player.repeatMode=if(it) androidx.media3.common.Player.REPEAT_MODE_ONE else androidx.media3.common.Player.REPEAT_MODE_OFF },sourcePath=recording.file.absolutePath)
 } },confirmButton={ TextButton(enabled=ready && !busy && (peak?.let { it<1 || overrange }==true),onClick={
  val accepted=draft ?: return@TextButton;busy=true;saving=true
  job=scope.launch { try {
   val name=withContext(Dispatchers.IO) { val coroutine=kotlin.coroutines.coroutineContext;val output=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_enhanced_"+UUID.randomUUID().toString().take(8)+".wav");accepted.saveAs(output) { !coroutine.isActive };output.name };message="Saved separate recording: "+name
  } catch(e: CancellationException) { throw e } catch(e: Exception) { AppLog.error("Enhancement save failed",e);message="Save failed. Original unchanged." } finally { busy=false;saving=false } }
 }) { Text(if(engine=="WebRTC NSx")"Save processed copy" else "Save separate final copy") } },dismissButton={ TextButton(onClick=onDismiss) { Text("Cancel / close") } })
 editingEq?.let { temporary ->
  val owner=draft
  if(owner!=null) {
   val input=remember(temporary) {owner.inputBefore(1900)}
   val start=remember(temporary) {continuous?.positionMs ?: player.currentPosition}
   val wasPlaying=remember(temporary) {continuous?.playing ?: player.playWhenReady}
   val release=remember(temporary) {leases.getOrPut(owner) {PreviewLease {owner.close();leases.remove(owner)}}.acquire()}
   DisposableEffect(temporary) {continuous?.playing=false;player.pause();onDispose {continuous?.playing=wasPlaying}}
   androidx.compose.ui.window.Dialog(onDismissRequest={editingEq=null}) {
    TemporaryEqPreview(input,temporary,start,wasPlaying,release,onUse={eq=EqSnapshot.capture(temporary);editingEq=null;invalidate()},onCancel={editingEq=null})
   }
  }
 }
}
