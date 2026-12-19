package com.fathi.voicerecorder.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.fathi.voicerecorder.EqAudioProcessor
import com.fathi.voicerecorder.EqEngine
import com.fathi.voicerecorder.EqStore
import com.fathi.voicerecorder.Recording
import com.fathi.voicerecorder.RecorderService
import com.fathi.voicerecorder.MainActivity
import com.fathi.voicerecorder.Settings
import com.fathi.voicerecorder.Source
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerDialog(recording: Recording, onDismiss: () -> Unit) {
    var preparePcm16 by remember(recording.file){mutableStateOf(false)}
    var preparedPcm16 by remember(recording.file){mutableStateOf<Recording?>(null)}
    if(preparePcm16)Pcm16PreparationDialog(recording,onDismiss={preparePcm16=false},onPrepared={preparedPcm16=it;preparePcm16=false})
    preparedPcm16?.let{rec->PlayerDialog(rec){preparedPcm16=null}}
    var prepareContinuation by remember(recording.file){mutableStateOf(false)}
    if(prepareContinuation)ContinueRecordingEntryDialog(recording){prepareContinuation=false}
    val ctx = LocalContext.current
    // A new file-player session starts neutral. Reopening its EQ dialog keeps this live draft.
    // Existing stored settings are preserved, but never silently reapplied to a new session.
    val engine = remember(recording) { EqEngine() }
    val eqProcessor = remember(engine) { EqAudioProcessor(engine) }
    val player = remember(recording) {
        val factory = object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf<AudioProcessor>(eqProcessor))
                .build()
        }
        ExoPlayer.Builder(ctx, factory).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
        }
    }

    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var position by remember(player) { mutableStateOf(0L) }
    var duration by remember(player) { mutableStateOf(recording.durationMs) }
    var skipSeconds by remember { mutableStateOf(5) }
    var goToTime by remember{mutableStateOf(false)}
    var showEq by remember(player) { mutableStateOf(false) }
    var exportEq by remember(player) { mutableStateOf<com.fathi.voicerecorder.EqSnapshot?>(null) }
    var loop by remember(player) { mutableStateOf(false) }
    var playbackError by remember(player) { mutableStateOf<String?>(null) }
    var continuationRefusal by remember(player) { mutableStateOf<String?>(null) }

    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(player,lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)player.pause()}
        lifecycle.lifecycle.addObserver(observer)
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) { com.fathi.voicerecorder.AppLog.log("Player state=" + playbackState) }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playbackError = "Playback failed: " + com.fathi.voicerecorder.PlaybackError.spoken(error.errorCodeName) + "."
                com.fathi.voicerecorder.AppLog.error("Playback failed", error)
            }
        }
        player.addListener(listener)
        onDispose {
            try {com.fathi.voicerecorder.ResourceCleanup.all(
                {lifecycle.lifecycle.removeObserver(observer)},
                {player.removeListener(listener)},
                {player.release()},
                {com.fathi.voicerecorder.AppLog.log("Internal player closed")}
            )}catch(e:Exception){com.fathi.voicerecorder.AppLog.error("Internal player cleanup failed",e)}
        }
    }

    LaunchedEffect(player) {
        try {
            com.fathi.voicerecorder.AppLog.log("Internal player opened; format=" + recording.file.extension)
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(recording.file)))
            player.prepare()
            player.play()
        } catch(e: Exception) {
            playbackError="Playback could not start. "+(e.message ?: "No reason was given.")
            com.fathi.voicerecorder.AppLog.error("Internal player initialization failed",e)
        }
    }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            position = player.currentPosition
            duration = if (player.duration > 0) player.duration else recording.durationMs
            delay(200)
        }
    }

    fun seekBy(deltaMs: Long) {
        val max = if (duration > 0) duration else Long.MAX_VALUE
        player.seekTo(com.fathi.voicerecorder.PlaybackPosition.shift(player.currentPosition,deltaMs,max))
    }

    val togglePlay: () -> Unit = {
        if (player.isPlaying) {
            com.fathi.voicerecorder.AppLog.log("Playback pause requested");player.pause()
        } else {
            if (player.playerError != null) { playbackError = null; player.prepare() }
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            com.fathi.voicerecorder.AppLog.log("Playback play requested");player.play()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(recording.name) },
        text = {
            Column(Modifier.heightIn(max = 600.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                FileEffectsStrip(recording.file,beforeOpen={player.pause()})
                WaveformNavigation(recording.file,position){player.seekTo(it.coerceIn(0L,duration))}
                Button(
                    onClick = { showEq = true },
                    modifier = Modifier.semantics { contentDescription = "Open equalizer for this file" }
                ) { Text("Equalizer") }
                if (recording.file.extension.equals("wav", true)) TextButton(onClick={ exportEq=com.fathi.voicerecorder.EqSnapshot.capture(engine) }) { Text("Export current EQ to separate WAV") }
                if (!recording.file.extension.equals("wav", true)) Text("Live EQ works during playback. Offline tools and continuation can explicitly prepare a separate WAV working copy; the original compressed file stays unchanged. Matching compressed export is not automatic.")
                TextButton(onClick={player.pause();preparePcm16=true}){Text("Prepare PCM16 WAV for system continuation / export")}
                Spacer(Modifier.height(8.dp))
                Text(
                    "Continue recording",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                if (!recording.file.extension.equals("wav", true))TextButton(onClick={player.pause();prepareContinuation=true}){Text("Prepare separate WAV for Record before / after")}
                if (recording.file.extension.equals("wav", true)) Row {
                    TextButton(
                        onClick = { player.pause(); continuationRefusal = continueRecording(ctx, recording, "before"); if (continuationRefusal == null) onDismiss() },
                        modifier = Modifier.semantics { contentDescription = "Record before this file" }
                    ) { Text("Record before") }
                    TextButton(
                        onClick = { player.pause(); continuationRefusal = continueRecording(ctx, recording, "after"); if (continuationRefusal == null) onDismiss() },
                        modifier = Modifier.semantics { contentDescription = "Record after this file" }
                    ) { Text("Record after") }
                }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(position) + " of " + com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(duration))
                if(duration>0)TextButton(onClick={goToTime=true}){Icon(AppIcons.AccessTime,contentDescription=null);Text("Go to time")}
                if(goToTime && duration>0)GoToTimeDialog(position,duration,{player.seekTo(it)}){goToTime=false}
                playbackError?.let { Text(it, modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color = MaterialTheme.colorScheme.error) }
                continuationRefusal?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = loop,
                        onCheckedChange = {
                            loop = it
                            player.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        },
                        modifier = Modifier.semantics { contentDescription = "Loop playback" }
                    )
                    Text("Loop")
                    TextButton(onClick = { player.seekTo(0) }) { Text("Restart") }
                }
                Slider(
                    value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { v ->
                        if (duration > 0) {
                            player.seekTo((v * duration).toLong())
                            position = player.currentPosition
                        }
                    },
                    modifier = Modifier.sliderA11y("Playback position", com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(position) + " of " + com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(duration)).valueActions("Playback position", position.toDouble(), com.fathi.voicerecorder.ValueSpec(0.0, maxOf(1L, duration).toDouble(), 100.0, 1000.0, 0.0, false) { com.fathi.voicerecorder.SpokenTime.milliseconds(it.toLong()) }, duration > 0) { s -> if (duration > 0) { player.seekTo(s.toLong().coerceIn(0L, duration)); position = player.currentPosition } }
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    SkipButton(
                        forward = false, seconds = skipSeconds,
                        onSkip = { seekBy(-skipSeconds * 1000L) },
                        onPick = { skipSeconds = it }
                    )
                    Box(
                        modifier = Modifier.minimumInteractiveComponentSize()
                            .combinedClickable(
                                role = Role.Button,
                                onClickLabel = if (isPlaying) "Pause" else "Play",
                                onLongClickLabel = "Restart playback",
                                onClick = togglePlay,
                                onLongClick = { player.seekTo(0) }
                            ).semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(if (isPlaying) AppIcons.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                    }
                    SkipButton(
                        forward = true, seconds = skipSeconds,
                        onSkip = { seekBy(skipSeconds * 1000L) },
                        onPick = { skipSeconds = it }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    val fixedTransport: @Composable () -> Unit = {
        PreviewControls(recording.name,position,duration,isPlaying,loop,
            onSeek={ player.seekTo(it.coerceIn(0L,duration.coerceAtLeast(0))) },
            onToggle=togglePlay,
            onLoop={ loop=it;player.repeatMode=if(it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF },sourcePath=recording.file.absolutePath)
    }
    exportEq?.let { snapshot -> EqExportDialog(recording,snapshot,transport=fixedTransport) { exportEq=null } }
    if (showEq) EqDialog(engine, recording.name, audition = { eqProcessor.audition = it }, transport = fixedTransport,analysisFile=recording.file,onOpenFileEdit={player.pause()}) {
        eqProcessor.audition = com.fathi.voicerecorder.EqAudition.RESULT;showEq=false
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SkipButton(forward: Boolean, seconds: Int, onSkip: () -> Unit, onPick: (Int) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var repeating by remember { mutableStateOf(false) }
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var resumed by remember { mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
 DisposableEffect(lifecycle) {
  val observer=androidx.lifecycle.LifecycleEventObserver { _,_ -> resumed=lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
  lifecycle.lifecycle.addObserver(observer)
  onDispose { lifecycle.lifecycle.removeObserver(observer) }
 }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val currentSkip by rememberUpdatedState(onSkip)
    LaunchedEffect(pressed, repeating, resumed) {
        if (!pressed || !resumed) repeating = false
        while (pressed && repeating && resumed) {
            currentSkip()
            delay(200)
        }
    }
    val label = if (forward) "Forward " + seconds + " seconds" else "Back " + seconds + " seconds"
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .combinedClickable(
                    onClickLabel = label,
                    interactionSource = interactions,
                    indication = LocalIndication.current,
                    onLongClickLabel = "Repeat seek until released",
                    role = Role.Button,
                    onClick = onSkip,
                    onLongClick = { repeating = true }
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (forward) AppIcons.FastForward else AppIcons.FastRewind,
                contentDescription = null
            )
        }
        TextButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = "Choose the skip interval. Now " + seconds + " seconds" }) {
            Text(seconds.toString() + "s")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            (5..60 step 5).forEach { sec ->
                DropdownMenuItem(
                    text = { Text(sec.toString() + " seconds") },
                    onClick = { onPick(sec); menu = false }
                )
            }
        }
    }
}

/** Why recording before or after this file cannot start, or null when it can. A refusal is always said. */
internal fun continueRecordingRefusal(alreadyRecording: Boolean): String? =
    if (alreadyRecording) "A recording is already running. Stop it before recording before or after this file." else null

private fun continueRecording(ctx: Context, rec: Recording, mode: String): String? {
    val activity = ctx as? MainActivity ?: return "Recording can only start from the main window."
    if (!activity.ensureReady()) return null
    continueRecordingRefusal(RecorderService.isRecording)?.let { return it }
    val start: () -> Unit = {
        val intent = Intent(ctx, RecorderService::class.java)
            .setAction(RecorderService.ACTION_CONTINUE)
            .putExtra(RecorderService.EXTRA_PATH, rec.file.absolutePath)
            .putExtra(RecorderService.EXTRA_MODE, mode)
        ctx.startForegroundService(intent)
    }
    val source = Settings(ctx).source
    if (source == Source.SYSTEM_ONLY || source == Source.MIC_AND_SYSTEM) activity.askCapture(start)
    else start()
    return null
}
