package com.fathi.voicerecorder.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Only source-connected approved engines are shown. Device acceptance is separate. */
@OptIn(ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun DenoiseDialog(recording: Recording, onDismiss: () -> Unit) {
    val context=LocalContext.current
    val lifecycleOwner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val directory=remember { File(context.cacheDir,"preview_"+UUID.randomUUID()).apply { mkdirs() } }
    val player=remember { ExoPlayer.Builder(context).build() }
    var engine by remember { mutableStateOf("GTCRN") }
    var matchListening by remember { mutableStateOf(false) }
    var matchBusy by remember { mutableStateOf(false) }
    var webPolicy by remember { mutableStateOf(2) }
    var suppression by remember { mutableStateOf(-15f) }
    var autoPreview by remember { mutableStateOf(false) }
    var renderRequest by remember { mutableStateOf(0) }
    var desiredSide by remember { mutableStateOf("Processed") }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<File?>(null) }
    var continuous by remember { mutableStateOf<ContinuousPreview?>(null) }
    val currentContinuous=rememberUpdatedState(continuous)
    var job by remember { mutableStateOf<Job?>(null) }
    val currentJob=rememberUpdatedState(job)
    var bypass by remember { mutableStateOf(false) }
    var mix by remember { mutableStateOf(100f) }
    var side by remember { mutableStateOf("Original") }
    var issue by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    var savedStopsAtEnd by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var loop by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while(isActive) {
            position=continuous?.positionMs ?: player.currentPosition.coerceAtLeast(0)
            duration=continuous?.durationMs ?: player.duration.coerceAtLeast(0)
            playing=continuous?.playing ?: player.isPlaying
            delay(200)
        }
    }
    fun audition(file: File, label: String) {
        desiredSide=label
        continuous?.let { preview ->
            preview.side=when(label) { "Processed" -> AlignedPreviewPcm.Side.PROCESSED; "Removed difference" -> AlignedPreviewPcm.Side.REMOVED; else -> AlignedPreviewPcm.Side.ORIGINAL };side=label;return
        }
        val position=player.currentPosition.coerceAtLeast(0);val play=player.playWhenReady
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.prepare();player.seekTo(position);player.playWhenReady=play;side=label
    }
    DisposableEffect(lifecycleOwner,player) {
        val observer=LifecycleEventObserver { _,event -> if (event==Lifecycle.Event.ON_STOP) { player.pause();currentContinuous.value?.playing=false } }
        val listener=object: Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                AppLog.error("Preview playback failed",error)
                issue="Playback failed. Preview file is kept for retry; the details are in the log."
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer);player.addListener(listener)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer);player.removeListener(listener) }
    }
    DisposableEffect(Unit) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(recording.file)));player.prepare()
        onDispose {
            val pending=currentJob.value;pending?.cancel();player.release();val preview=currentContinuous.value;preview?.close()
            val cleanup={ Thread { runCatching { preview?.awaitClosed();DraftWorkspace.remove(directory) } }.start();Unit }
            if (pending==null) cleanup() else pending.invokeOnCompletion { cleanup() }
        }
    }
    LaunchedEffect(autoPreview,engine,suppression,renderRequest,bypass,webPolicy) {
        if(!autoPreview)return@LaunchedEffect
        result=null;saved=null;savedStopsAtEnd=false;issue=null
        continuous?.invalidateResult()
        side="Original while updating preview"
        busy=true
        job=kotlin.coroutines.coroutineContext[Job]
        try {
            delay(350)
            var produced: File?=null
            var handedOff=false
            val selectedWebPolicy=webPolicy;val skipDenoise=bypass;val selectedEngine=engine;val selectedSuppression=suppression.toInt()
                    try {
                        val files=withContext(Dispatchers.IO) {
                            val coroutine=kotlin.coroutines.coroutineContext
                            val output=File(directory,"processed_"+UUID.randomUUID()+".wav");produced=output
                            DenoiseAvailability.requireAvailable(selectedEngine)
                            if(skipDenoise) EqWavRender.render(recording.file,output,EqSnapshot.capture(EqEngine()),cancelled={ !coroutine.isActive })
                            else if(selectedEngine=="SpeexDSP") {
                                val info=WavIO.read(recording.file)
                                require(info.sampleRate in SpeexAudio.rates && info.bits==16 && info.encoding==1) { "Speex needs a 16-bit PCM WAV at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz. Prepared float copies are for the neural engines, not for Speex." }
                                val processors=mutableListOf<SpeexRuntime>()
                                try {
                                    repeat(info.channels) { processors.add(SpeexRuntime(info.sampleRate,selectedSuppression)) }
                                    SpeexAudio.render(recording.file,output,processors) { !coroutine.isActive }
                                } finally { processors.forEach { it.close() } }
                            }
                            else if(selectedEngine=="WebRTC NSx") WebrtcAudio.render(recording.file,output,selectedWebPolicy) { !coroutine.isActive }
                            else if(selectedEngine=="GTCRN") GtcrnRuntime(context).use { runtime -> GtcrnAudio.render(recording.file,output,runtime,100) { !coroutine.isActive } }
                            else error("Unknown denoise engine")
                            output
                        }
                        ensureActive()
                        val selectedSide=when(desiredSide) { "Original" -> AlignedPreviewPcm.Side.ORIGINAL; "Removed difference" -> AlignedPreviewPcm.Side.REMOVED;else -> AlignedPreviewPcm.Side.PROCESSED }
                        val existing=continuous
                        if(existing!=null) { existing.replacePair(recording.file,files,selectedSide);existing.mix=EffectBypass.mix(mix.toInt(),bypass) }
                        else {
                            val seek=player.currentPosition.coerceAtLeast(0);val play=player.playWhenReady;player.pause()
                            continuous=ContinuousPreview(recording.file,files,failure={ e -> scope.launch { AppLog.error("Continuous preview failed",e);issue="Preview failed. The details are in the log." } },retired={ file -> if(file.parentFile==directory)file.delete() }).also { preview ->
                                preview.seekTo(seek);preview.mix=EffectBypass.mix(mix.toInt(),bypass);preview.loop=loop;preview.side=selectedSide;preview.playing=play
                            }
                        }
                        handedOff=true;result=files;side=desiredSide
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { AppLog.error("Denoise preview failed",e);issue=e.message ?: "Preview failed. The details are in the log." }
                    finally { if(!handedOff)produced?.delete();busy=false }

        } finally { busy=false }
    }
    LaunchedEffect(result,mix,matchListening,bypass) {
        val output=result
        val preview=continuous
        preview?.matchLevels=false
        if(output==null || preview==null || !matchListening)return@LaunchedEffect
        matchBusy=true
        try {
            val gains=withContext(Dispatchers.IO){val coroutine=kotlin.coroutines.coroutineContext;ListeningMixMatch.gains(recording.file,output,EffectBypass.mix(mix.toInt(),bypass)){!coroutine.isActive}}
            ensureActive();preview.setListeningGains(gains.first,gains.second);preview.matchLevels=true
        }catch(e:CancellationException){throw e}catch(e:Exception){issue="Listening match failed. Saved audio unchanged."}finally{matchBusy=false}
    }
    fun dismiss() { job?.cancel();onDismiss() }
    AlertDialog(onDismissRequest={ dismiss() },title={ Text("Speech denoise") },text={
        Column(Modifier.fillMaxWidth().heightIn(max=600.dp)) {
        Column(modifier=Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        FileEffectsStrip(recording.file,!busy && !saving,beforeOpen={player.pause()})

            if(engine!="WebRTC NSx")Text("Choose an implemented engine. Match its WAV requirements below. Original stays unchanged.")
            BypassControl(if(engine=="WebRTC NSx")"Bypass WebRTC NSx" else "Bypass denoise",bypass,!saving) { bypass=it;continuous?.invalidateResult();result=null;side="Original while updating preview";saved=null }
            if(engine!="WebRTC NSx")Text("Bypass checked skips denoise for processed preview and saved result, keeping engine settings and mix. Original / Processed / Removed only choose what you hear. Removed is silent while bypassed.")
            Text("Engine")
            FlowRow {
                for(label in listOf("SpeexDSP","WebRTC NSx","GTCRN").filter {DenoiseAvailability.available(it)}) TextButton(enabled=!saving,onClick={
                    continuous?.invalidateResult();engine=label;result=null;saved=null;side="Original while updating preview"
                }) { Text(if(engine==label) "Selected: "+label else label) }
            }
            if(engine!="WebRTC NSx")Text(if(engine=="SpeexDSP") "Needs a 16-bit PCM WAV at 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz, mono or stereo. Independent channel states. No model file. AGC off." else "Runs at 16 kilohertz. A working copy is converted there and back to the file rate, and stereo is kept: each channel gets a fresh model, never averaged.")
            if(engine=="WebRTC NSx") {WebrtcPolicyControls(webPolicy,!saving){webPolicy=it;continuous?.invalidateResult();result=null;saved=null;side="Original while updating preview"};BypassControl("Match listening level",matchListening,result!=null && !saving){matchListening=it};if(matchBusy)Text("Matching listening level");TextButton(enabled=!saving,onClick={webPolicy=WebrtcControls.DEFAULT_POLICY;mix=100f;bypass=false;matchListening=false;continuous?.matchLevels=false;continuous?.invalidateResult();result=null;saved=null;renderRequest++}){Text("Reset WebRTC settings")}}
            if(engine=="SpeexDSP") {
                Text("Maximum noise suppression: "+suppression.toInt()+" dB. More negative can remove speech. Native spectral noise control, not voice isolation.")
                EffectValueControl("Speex noise suppression",suppression.toInt(),-100..0," dB",!saving) {
                    continuous?.invalidateResult();suppression=it.toFloat();result=null;saved=null;side="Original while updating preview"
                }
            }
            if(engine!="WebRTC NSx")Text("App dry/wet mix: "+mix.toInt()+"%. This is not a native model strength control.")
            EffectValueControl(if(engine=="WebRTC NSx")"Wet mix percent" else "App dry/wet mix",mix.toInt(),0..100,"%",!saving) {
                mix=it.toFloat();continuous?.matchLevels=false;continuous?.mix=EffectBypass.mix(it,bypass);saved=null
            }
            Button(enabled=!saving,onClick={ autoPreview=true;renderRequest++ }) { Text(if(busy) "Restart preview render" else if(autoPreview) "Retry preview" else "Start automatic preview") }
            FlowRow {
                TextButton(onClick={ audition(recording.file,"Original") }) { Text(if(engine=="WebRTC NSx")"Listen to Original" else "Original") }
                TextButton(enabled=result!=null && !busy,onClick={ result?.let { audition(it,"Processed") } }) { Text(if(engine=="WebRTC NSx")"Listen to Processed" else "Processed") }
                TextButton(enabled=result!=null && !busy,onClick={ result?.let { audition(it,"Removed difference") } }) { Text(if(engine=="WebRTC NSx")"Listen to Removed" else "Removed") }
            }
            Text("Listening: "+side)
            if(engine!="WebRTC NSx")Text("After rendering, Original / Processed / Removed and app mix change within the current aligned player without model re-inference. After Start, engine and native parameter changes automatically rerender after a 350 ms quiet period. Original plays while pending; save stays disabled. New aligned result replaces the pair in the same player, with queued audio latency. No instant-processing promise.")
            if(engine!="WebRTC NSx")Text("Removed is aligned original minus result and may contain speech. Float masters can exceed full scale; hardware playback clamps. Start at low volume.")

            if(engine!="WebRTC NSx")Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked=side!="Original",enabled=result!=null && !busy,onCheckedChange={ checked ->
                    if(checked) result?.let { audition(it,"Processed") } else audition(recording.file,"Original")
                },modifier=Modifier.semantics { contentDescription="Enable processed preview" })
                Text("Enable processed preview")
            }
            issue?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error) }
            WorkingAudioReadout(recording.file,saved,issue)
            saved?.let { Text("Saved separate recording: "+it+(if(savedStopsAtEnd) ". It stops at the end box." else "")) }
        }
        HorizontalDivider()
            PreviewControls(recording.name,position,duration,playing,loop,
                onSeek={ continuous?.seekTo(it) ?: player.seekTo(it) },
                onToggle={ continuous?.let { it.togglePlaying() } ?: run { if(player.isPlaying) player.pause() else { if(player.playbackState==androidx.media3.common.Player.STATE_ENDED) player.seekTo(0);player.play() } } },
                onLoop={ loop=it;continuous?.loop=it;player.repeatMode=if(it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF },sourcePath=recording.file.absolutePath)
        }
    },confirmButton={
        TextButton(enabled=result!=null && !busy,onClick={
            val source=result ?: return@TextButton;val selectedMix=EffectBypass.mix(mix.toInt(),bypass);busy=true;saving=true
            job=scope.launch {
                try {
                    val destination=withContext(Dispatchers.IO) {
                        val coroutine=kotlin.coroutines.coroutineContext
                        val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_"+engine.replace(" ","_")+"_"+UUID.randomUUID().toString().take(8)+".wav")
                        val mixed=File(directory,"mixed_"+UUID.randomUUID()+".wav")
                        val bounded=File(directory,"bounded_"+UUID.randomUUID()+".wav")
                        var cut:File?=null
                        try {
                            AlignedPreviewPcm.save(recording.file,source,mixed,selectedMix) { !coroutine.isActive }
                            // The end box of this window stops the saved copy, the same way it stops playback.
                            // The preview itself stays full length so the two sides line up while listening.
                            val info=WavIO.read(mixed)
                            val frames=RenderEnd.framesFor(recording.file,info.sampleRate,info.dataSize/info.frameSize)
                            val kept=if(frames<info.dataSize/info.frameSize) {
                                TrimAudio.render(mixed,bounded,0L,frames) { !coroutine.isActive };cut=bounded;bounded
                            } else mixed
                            VerifiedAudioCopy.save(kept,DraftJournal.identity(kept) { !coroutine.isActive },target,directory) { !coroutine.isActive }
                            target to (kept!==mixed)
                        } finally { mixed.delete();cut?.delete() }
                    }
                    saved=destination.first.name
                    savedStopsAtEnd=destination.second
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { AppLog.error("Could not save denoise result",e);issue="Could not save result. Original unchanged. The details are in the log." }
                finally { busy=false;saving=false }
            }
        }) { Text(if(engine=="WebRTC NSx")"Save processed copy" else "Save separate result") }
    },dismissButton={ TextButton(onClick={ dismiss() }) { Text("Cancel / close") } })
}
