package com.fathi.voicerecorder.ui

import android.content.Intent
import android.media.AudioManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.os.Handler
import android.os.Looper
import com.fathi.voicerecorder.AppLog
import com.fathi.voicerecorder.CaptureCapabilities
import com.fathi.voicerecorder.captureConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.PcmLevelMeter
import com.fathi.voicerecorder.Format
import com.fathi.voicerecorder.RecorderService
import com.fathi.voicerecorder.Settings
import com.fathi.voicerecorder.SettingsNormalization
import com.fathi.voicerecorder.StudioPro
import com.fathi.voicerecorder.Source
import com.fathi.voicerecorder.RecordingTimer
import kotlinx.coroutines.delay

@Composable
fun RecordScreen(
    onCheckReady: () -> Boolean = { true },
    onNeedCapture: (() -> Unit) -> Unit = {}
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        RecordContent(onCheckReady, onNeedCapture)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordContent(onCheckReady: () -> Boolean, onNeedCapture: (() -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val announceView = LocalView.current
    val settings = remember { Settings(ctx) }
    var isRecording by remember { mutableStateOf(RecorderService.isRecording) }
    var level by remember { mutableStateOf<PcmLevelMeter.Level?>(null) }
    var postEnhancement by remember { mutableStateOf(settings.postRecordingEnhancement) }
    var liveSilenceDialog by remember {mutableStateOf(false)}
    var automaticSettings by remember {mutableStateOf(false)}
    var automaticEnabled by remember {mutableStateOf(settings.automaticCaptureEnabled)}
    var automaticConfig by remember {mutableStateOf(settings.automaticCapture)}
    var automaticWaiting by remember {mutableStateOf(false)}
    var captureRange by remember {mutableStateOf(settings.captureRange)}
    var rangeSettings by remember {mutableStateOf(false)}
    var gateSettings by remember {mutableStateOf(false)}
    var mixSettings by remember {mutableStateOf(false)}
    var gate by remember {mutableStateOf(settings.micGate)}
    var timerDialog by remember { mutableStateOf(false) }
    var previousTimer by remember { mutableStateOf<RecordingTimer?>(null) }
    var encoding by remember { mutableStateOf(false) }
    var captureMessage by remember { mutableStateOf(RecorderService.lastCaptureMessage) }
    var paused by remember { mutableStateOf(RecorderService.isPaused) }
    var discardSession by remember { mutableStateOf(0L) }
    var quickSettings by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableStateOf(0) }
    var format by remember { mutableStateOf(settings.format) }
    var formatMenu by remember { mutableStateOf(false) }
    var formatNote by remember { mutableStateOf<String?>(null) }
    var folderNotice by remember { mutableStateOf("") }
    var qualityMenu by remember { mutableStateOf(false) }
    var qualityVersion by remember { mutableStateOf(0) }
    var qualityChoices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var checkingQuality by remember { mutableStateOf(true) }
    var routeVersion by remember { mutableStateOf(0) }
    var configVersion by remember { mutableStateOf(settings.captureConfig()) }
    DisposableEffect(ctx) {
        val manager=ctx.getSystemService(AudioManager::class.java)
        val callback=object: AudioDeviceCallback() {
            override fun onAudioDevicesAdded(devices: Array<out AudioDeviceInfo>) { routeVersion++ }
            override fun onAudioDevicesRemoved(devices: Array<out AudioDeviceInfo>) { routeVersion++ }
        }
        manager.registerAudioDeviceCallback(callback,Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterAudioDeviceCallback(callback) }
    }
    LaunchedEffect(configVersion,routeVersion,qualityVersion) {
        checkingQuality=true
        try { qualityChoices=withContext(Dispatchers.IO) { CaptureCapabilities.selectableQualities(ctx,settings.captureConfig()) } }
        catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(e: Exception) { qualityChoices=emptyList(); AppLog.error("Could not read the selectable audio quality options for this device",e); announceView.announceForAccessibility("Could not read the audio quality options for this device. " + (e.message ?: "The device did not say why") + ". The quality control will say unavailable until this is read again.") }
        finally { checkingQuality=false }
    }

    LaunchedEffect(Unit) {
        while (true) {
            isRecording = RecorderService.isRecording
            postEnhancement=settings.postRecordingEnhancement
            automaticEnabled=settings.automaticCaptureEnabled;automaticConfig=settings.automaticCapture;automaticWaiting=RecorderService.automaticWaiting
            captureRange=settings.captureRange
            gate=settings.micGate
            configVersion=settings.captureConfig()
            format=settings.format
            folderNotice=StudioPro.notices().joinToString(" ")
            paused = RecorderService.isPaused
            encoding = RecorderService.encodingResult
            captureMessage = RecorderService.lastCaptureMessage
            level=if(isRecording && !paused && !encoding && android.os.SystemClock.elapsedRealtime()-RecorderService.levelAtMs in 0..1000) RecorderService.inputLevel else null
            delay(if (isRecording || encoding) 200L else 500L)
        }
    }
    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsedSec = (RecorderService.elapsedMillis() / 1000).toInt()
            delay(200)
        }
        elapsedSec = 0
    }

    val stopRec: () -> Unit = {
        ctx.startService(Intent(ctx, RecorderService::class.java).setAction(RecorderService.ACTION_STOP))
    }
    val togglePause: () -> Unit = {
        ctx.startService(Intent(ctx, RecorderService::class.java).setAction(RecorderService.ACTION_TOGGLE_PAUSE))
    }
    fun startRec(timer: RecordingTimer? = null) {
        // A delayed consent callback must not replace or interrupt an active session.
        if (RecorderService.isRecording || RecorderService.session.state != com.fathi.voicerecorder.RecordingSession.State.IDLE) return
        if (onCheckReady()) {
            val go: () -> Unit = {
                if (!RecorderService.isRecording && RecorderService.session.state == com.fathi.voicerecorder.RecordingSession.State.IDLE) {
                    val intent=Intent(ctx, RecorderService::class.java).setAction(RecorderService.ACTION_START)
                    timer?.let { intent.putExtra(RecorderService.EXTRA_TIMER_MS,it.durationMs).putExtra(RecorderService.EXTRA_TIMER_BASIS,it.basis.name) }
                    ctx.startForegroundService(intent)
                }
            }
            val src = settings.source
            if (src == Source.SYSTEM_ONLY || src == Source.MIC_AND_SYSTEM) onNeedCapture(go) else go()
        }
    }

    val spokenTime: (Int) -> String = { s -> com.fathi.voicerecorder.SpokenProgress.timeText(s) }
    // Spoken progress every 30 seconds is announced from MainActivity, so it continues on every tab.
    val busy = isRecording || encoding
    val statusText = if(encoding) "Encoding recording locally" else if (isRecording) { if (paused) "Recording paused" else if(automaticWaiting) "Automatic capture waiting for threshold" else "Recording" } else "Ready to record"
    val meter = level
    val levelText = when {
        meter!=null && meter.peak==0.0 -> "Input sample peak: silence"
        meter!=null -> "Input sample peak: "+com.fathi.voicerecorder.SpokenLevel.db(meter.dbfs)
        !isRecording -> "Input level: inactive"
        encoding -> "Input level: encoding"
        paused -> "Input level: paused"
        else -> "Input level: unavailable"
    }
    val compressed = format.bitDepths.isEmpty()
    // With system audio the file is always 16-bit WAV, so the settings line must not claim otherwise.
    val systemAudioNote = if (settings.source == Source.SYSTEM_ONLY || settings.source == Source.MIC_AND_SYSTEM)
        ". " + com.fathi.voicerecorder.SpokenProgress.systemAudioNote() else ""
    val qualityUnit = if (compressed) " kbps" else " bit"
    val currentQuality = qualityVersion.let { if (compressed) settings.bitRate else settings.bitDepth }
    val qualityOptions = if(checkingQuality) emptyList() else qualityChoices
    val qualityUnavailable = !checkingQuality && currentQuality !in qualityChoices

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Capture group first: status, timer, level, then Stop, Record, Discard.
        Text(
            statusText,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; heading() }
        )
        Spacer(Modifier.height(8.dp))
        val m = elapsedSec / 60
        val sec = elapsedSec % 60
        Text(
            "%02d:%02d".format(java.util.Locale.US, m, sec),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { contentDescription = spokenTime(elapsedSec) }
        )
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = levelText + ", display range minus 90 to zero decibels"
                progressBarRangeInfo = ProgressBarRangeInfo(meter?.fraction() ?: 0f, 0f..1f)
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(levelText)
            LinearProgressIndicator(progress={ meter?.fraction() ?: 0f },modifier=Modifier.width(180.dp).clearAndSetSemantics { })
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isRecording && !encoding) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Color.Red)
                        .semantics { contentDescription = "Stop and save recording" }
                        .combinedClickable(role = Role.Button, onClick = stopRec),
                    contentAlignment = Alignment.Center
                ) { Icon(AppIcons.Stop, contentDescription = null, tint = Color.White) }
                Spacer(Modifier.width(24.dp))
            }
            Box(
                Modifier.size(80.dp).clip(CircleShape)
                    .background(if (isRecording) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                    .semantics {
                        contentDescription = if(encoding) "Encoding recording, please wait" else if (isRecording) { if (paused) "Resume recording" else "Pause recording" } else "Start recording. Long press to choose a timer."
                        role = Role.Button
                    }
                    .combinedClickable(enabled = !encoding,role=Role.Button,
                        onClickLabel=if(isRecording) "Pause or resume recording" else "Start without timer",
                        onLongClickLabel=if(!isRecording) "Choose recording timer" else null,
                        onLongClick=if(!isRecording) ({ timerDialog=true }) else null,
                        onClick={ if(!encoding) { if (isRecording) togglePause() else startRec() } }),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if(encoding) Icons.Filled.Check else if (isRecording) { if (paused) Icons.Filled.PlayArrow else AppIcons.Pause } else AppIcons.Mic,
                    contentDescription = null,
                    tint = Color.White
                )
            }
        }
        if (isRecording && !encoding) {
            Spacer(Modifier.height(64.dp))
            OutlinedButton(onClick = { discardSession=RecorderService.startedAt;confirmCancel=true }) {
                Icon(Icons.Filled.Delete, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Discard recording")
            }
        }
        captureMessage?.let { Text(it, modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
        if(folderNotice.isNotEmpty()) Text(folderNotice, modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Spacer(Modifier.height(32.dp))
        Text(com.fathi.voicerecorder.SpokenProgress.rangeNote(captureRange.enabled, captureRange.lowerDb, captureRange.upperDb), modifier = Modifier.padding(bottom = 8.dp))
        Text(
            "Format " + format.label + ", " + SettingsNormalization.rateText(settings.sampleRate) + ", quality " + currentQuality + qualityUnit + (if(qualityUnavailable) " (unavailable)" else "") + ", " + (if (settings.stereo) "stereo" else "mono") + systemAudioNote,
            modifier = Modifier.semantics { contentDescription = "Current settings. Format " + format.label + ", " + SettingsNormalization.rateText(settings.sampleRate) + ", quality " + currentQuality + qualityUnit + (if(qualityUnavailable) ", unavailable" else "") + ", " + (if (settings.stereo) "stereo" else "mono") + systemAudioNote }
        )
        Button(onClick = { quickSettings = true }) { Text("Quick recording settings") }
        Spacer(Modifier.height(16.dp))
        HomeMultitrackOpen(enabled=!busy)
    }

    if (quickSettings) AlertDialog(
        onDismissRequest = { quickSettings = false },
        title = { Text("Quick recording settings") },
        text = { Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())) {
            if (isRecording) Text("Format and quality cannot be changed while recording.")
            Box {
                AssistChip(
                    onClick = { if (!isRecording) formatMenu = true },
                    enabled = !isRecording,
                    label = { Text("Format: " + format.label + (if (isRecording) " (unavailable while recording)" else "")) },
                    modifier = Modifier.semantics { role = Role.DropdownList; contentDescription = "Recording format: " + format.label + (if (isRecording) ", unavailable while recording" else "") }
                )
                DropdownMenu(expanded = formatMenu, onDismissRequest = { formatMenu = false }) {
                    Format.values().forEach { f ->
                        DropdownMenuItem(
                            text = { Text(f.label) },
                            leadingIcon = { if (f == format) Icon(Icons.Filled.Check, contentDescription = "Selected") },
                            onClick = { format = f; settings.format = f; val note = settings.normalize(); formatNote = note; if (note != null) announceView.announceForAccessibility(note); formatMenu = false }
                        )
                    }
                }
            }
            formatNote?.let { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            Box {
                AssistChip(
                    onClick = { if (!isRecording) qualityMenu = true },
                    enabled = !isRecording,
                    label = { Text("Quality: " + currentQuality + qualityUnit + (if(qualityUnavailable) " (unavailable)" else "") + (if (isRecording) " (locked while recording)" else "")) },
                    modifier = Modifier.semantics { role = Role.DropdownList; contentDescription = "Quality: " + currentQuality + qualityUnit + (if(qualityUnavailable) ", unavailable" else "") + (if (isRecording) ", locked while recording" else "") }
                )
                DropdownMenu(expanded = qualityMenu, onDismissRequest = { qualityMenu = false }) {
                    qualityOptions.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt.toString() + qualityUnit) },
                            leadingIcon = { if (opt == currentQuality) Icon(Icons.Filled.Check, contentDescription = "Selected") },
                            onClick = { if (compressed) settings.bitRate = opt else settings.bitDepth = opt; qualityVersion++; qualityMenu = false }
                        )
                    }
                }
            }
            Text(if (settings.stereo) "Channels: stereo. Change it in app Settings." else "Channels: mono. Change it in app Settings.")
            Row(
                Modifier.fillMaxWidth().toggleable(value=postEnhancement,enabled=!isRecording,role=Role.Checkbox,onValueChange={ postEnhancement=it;settings.postRecordingEnhancement=it }),
                verticalAlignment=Alignment.CenterVertically
            ) {
                Checkbox(checked=postEnhancement,enabled=!isRecording,onCheckedChange=null)
                Text("Open partial enhancement after saving a WAV recording")
            }
            if(automaticConfig!=null)CaptureToggle("Enable automatic capture",automaticEnabled,!busy,{quickSettings=false;automaticSettings=true}){settings.automaticCaptureEnabled=it;automaticEnabled=it}
            Text("Automatic capture: "+(if(automaticEnabled) "armed by Record, threshold "+automaticConfig?.thresholdDb+" decibels" else "off"))
            TextButton(enabled=!busy,onClick={quickSettings=false;liveSilenceDialog=true}){Text("Live silence shortening settings")}
            TextButton(enabled=!busy,onClick={quickSettings=false;automaticSettings=true}){Text("Automatic capture settings")}
            CaptureToggle("Enable RMS capture range",captureRange.enabled,!busy,{quickSettings=false;rangeSettings=true}) {value->val next=settings.captureRange.copy(enabled=value);settings.captureRange=next;captureRange=next}
            Text("RMS capture range: "+captureRange.lowerDb+" to "+captureRange.upperDb+" decibels, next recording")
            TextButton(enabled=!busy,onClick={quickSettings=false;rangeSettings=true}) {Text("RMS capture range settings")}
            BypassControl("Enable microphone noise gate",gate.enabled,!busy) {enabled ->val next=settings.micGate.copy(enabled=enabled);settings.micGate=next;gate=next}
            Text("Microphone gate applies to the next recording."+(if(gate.bypass)" Gate bypass is on, so enabling alone will not apply it." else ""))
            TextButton(onClick={quickSettings=false;gateSettings=true}) {Text("Live denoise and microphone noise gate settings")}
            TextButton(enabled=!busy,onClick={quickSettings=false;mixSettings=true}) {Text("Microphone and system audio levels")}
            if(!isRecording) TextButton(onClick={ quickSettings=false;timerDialog=true }) { Text("Recording timer (off until chosen)") }
            Text("Every setting here is also in app Settings. Both use the same saved values.")
            if(format==Format.VORBIS) Text("Vorbis, not Opus: temporary 16-bit WAV, then local lossy Xiph encoding. Extra space needed. Failed encoding retains WAV. Android/listening acceptance pending. System audio remains WAV.")
            if(format==Format.FLAC) Text("Format information, not an error. FLAC: temporary 16-bit WAV, then local lossless encoding and full PCM verification. Extra disk space is needed. System audio remains WAV.")
            if(format==Format.MP3) Text("MP3: temporary 16-bit WAV capture, then local encoding on finish. Needs extra disk space. System audio remains WAV.")
        } },
        confirmButton = { TextButton(onClick = { quickSettings = false }) { Text("Close quick recording settings") } }
    )

    if(liveSilenceDialog)AlertDialog(onDismissRequest={liveSilenceDialog=false},title={Text("Live silence shortening")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())){LiveSilenceControls(settings)}},confirmButton={TextButton(onClick={liveSilenceDialog=false}){Text("Close live silence settings")}})
    if(automaticSettings) AlertDialog(onDismissRequest={automaticSettings=false},title={Text("Automatic capture settings")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())) {AutomaticCaptureControls(settings,!isRecording && !encoding)}},confirmButton={TextButton(onClick={automaticSettings=false}){Text("Close automatic capture settings")}})
    if(rangeSettings) AlertDialog(onDismissRequest={rangeSettings=false},title={Text("RMS capture range settings")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())) {CaptureRangeControls(settings,!isRecording && !encoding)}},confirmButton={TextButton(onClick={rangeSettings=false}) {Text("Close RMS range settings")}})
    if(gateSettings) AlertDialog(onDismissRequest={gateSettings=false;gate=settings.micGate},title={Text("Microphone noise gate settings")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())) {LiveDenoiseControls(settings);MicGateControls(settings)}},confirmButton={TextButton(onClick={gateSettings=false;gate=settings.micGate}) {Text("Close microphone noise gate settings")}})
    if(mixSettings) AlertDialog(onDismissRequest={mixSettings=false},title={Text("Microphone and system audio levels")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())){MixLevelControls(settings)}},confirmButton={TextButton(onClick={mixSettings=false}){Text("Close level settings")}})
    if(timerDialog) RecordingTimerDialog(previousTimer,say={ announceView.announceForAccessibility(it) },onDismiss={ timerDialog=false },onStart={ timer ->
        timerDialog=false
        if(timer!=null) previousTimer=timer
        startRec(timer)
    })

    if (confirmCancel) AlertDialog(
        onDismissRequest = { confirmCancel = false },
        title = { Text("Discard current recording?") },
        text = { Text("Only the current new recording will be discarded. An existing file being continued is preserved. This cannot be undone.") },
        confirmButton = { TextButton(onClick = {
            if(RecorderService.isRecording && !RecorderService.encodingResult && RecorderService.startedAt==discardSession) {
                ctx.startService(Intent(ctx, RecorderService::class.java).setAction(RecorderService.ACTION_CANCEL))
            }
            confirmCancel = false
        }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep recording") } }
    )
}
