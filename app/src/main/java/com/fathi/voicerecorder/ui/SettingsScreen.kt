package com.fathi.voicerecorder.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fathi.voicerecorder.CaptureEvidence
import com.fathi.voicerecorder.AppLog
import com.fathi.voicerecorder.CaptureCapabilities
import com.fathi.voicerecorder.captureConfig
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.fathi.voicerecorder.EqEngine
import com.fathi.voicerecorder.EqStore
import com.fathi.voicerecorder.Format
import com.fathi.voicerecorder.RecorderService
import com.fathi.voicerecorder.Settings
import com.fathi.voicerecorder.Source
import com.fathi.voicerecorder.checkSourceAvailable
import com.fathi.voicerecorder.dualMicStatus

@Composable
fun SettingsScreen() {
    var category by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(category) { AppLog.log("Settings category: " + (category ?: "Index")) }
    androidx.activity.compose.BackHandler(enabled = category != null) { category = null }
    val ctx = LocalContext.current
    val settings = remember { Settings(ctx) }
    var destinationError by remember{mutableStateOf<String?>(null)}
    var primaryDestination by remember{mutableStateOf(com.fathi.voicerecorder.RecordingDestination.primary(ctx))}
    var destination by remember{mutableStateOf(com.fathi.voicerecorder.RecordingDestination.selected(ctx))}
    val destinationPicker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()){tree->if(tree!=null)try{com.fathi.voicerecorder.RecordingDestination.choose(ctx,tree);destination=tree;destinationError=null}catch(e:Exception){destinationError=e.message ?: "Could not select recording destination";AppLog.error("Could not select recording destination",e)}}
    var format by remember { mutableStateOf(settings.format) }
    var normalizeNote by remember { mutableStateOf<String?>(null) }
    var sampleRate by remember { mutableStateOf(settings.sampleRate) }
    var bitDepth by remember { mutableStateOf(settings.bitDepth) }
    var bitRate by remember { mutableStateOf(settings.bitRate) }
    var source by remember { mutableStateOf(settings.source) }
    var quickShortcut by remember { mutableStateOf(settings.quickRecordShortcut) }
    var confirmExit by remember { mutableStateOf(settings.confirmExit) }
    var postEnhancement by remember { mutableStateOf(settings.postRecordingEnhancement) }
    var stereo by remember { mutableStateOf(settings.stereo) }
    val scope = rememberCoroutineScope()
    var inspecting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showPlaybackApps by remember { mutableStateOf(false) }
    var playbackPackage by remember { mutableStateOf(settings.playbackPackage) }
    var showRecovery by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    val recEngine = remember { EqEngine().also { EqStore.load(ctx, EqStore.RECORDING_KEY, it) } }

    var qualityChoices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var rateChoices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var checkingRates by remember { mutableStateOf(true) }
    var rateReadError by remember { mutableStateOf<String?>(null) }
    var confirmClearLog by remember { mutableStateOf(false) }
    var routeVersion by remember { mutableStateOf(0) }
    LaunchedEffect(format,sampleRate,bitDepth,bitRate,source,stereo,routeVersion) {
        checkingRates=true
        try { val choices=withContext(Dispatchers.IO) { val c=settings.captureConfig();CaptureCapabilities.selectableRates(ctx,c) to CaptureCapabilities.selectableQualities(ctx,c) };rateChoices=choices.first;qualityChoices=choices.second;rateReadError=null }
        catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(e: Exception) { rateChoices=emptyList();qualityChoices=emptyList();rateReadError=SettingsCopy.declarationsUnreadable(e.message);AppLog.error("Cannot filter sample-rate declarations",e) }
        finally { checkingRates=false }
    }
    var inputDeviceCount by remember { mutableIntStateOf(0) }
    val selectedSource by rememberUpdatedState(source)
    DisposableEffect(ctx) {
        val manager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val callback = object : AudioDeviceCallback() {
            private fun refresh() {
                routeVersion++
                inputDeviceCount = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).size
                val status = checkSourceAvailable(ctx, selectedSource)
                if (!status.first) message = status.second
            }
            override fun onAudioDevicesAdded(devices: Array<out AudioDeviceInfo>) { refresh() }
            override fun onAudioDevicesRemoved(devices: Array<out AudioDeviceInfo>) { refresh() }
        }
        inputDeviceCount = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).size
        manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterAudioDeviceCallback(callback) }
    }

    val onStereo: (Boolean) -> Unit = { v ->
        if (v && format == Format.AMR) {
            message = "AMR supports mono only"
        } else if (v) {
            val r = dualMicStatus(ctx)
            if (r.first) {
                stereo = true
                settings.stereo = true
            }
            message = r.second
        } else {
            stereo = false
            settings.stereo = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        Text("Settings", modifier = Modifier.semantics { heading() })
        if (category == null) {
            for (name in listOf("Recording behavior", "Format and quality", "Input and channels", "Equalizer and models", "Live mixer", "App limits", "Render", "Projects", "Quick bar", "Diagnostics and storage")) {
                ListItem(headlineContent = { Text(name) }, modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open " + name) { category = name })
            }
        } else {
            TextButton(onClick = { category = null }) { Text("Back to settings categories") }
            Text(category!!, modifier = Modifier.semantics { heading() })
        }
        if (category == "Recording behavior") {
        Text("Discarding a recording always asks first. This cannot be turned off.")
        Row(Modifier.fillMaxWidth().toggleable(value=confirmExit,role=Role.Checkbox,onValueChange={ confirmExit=it;settings.confirmExit=it })) {
            Checkbox(checked=confirmExit,onCheckedChange=null);Text("Ask before exiting the app")
        }
        Text("When off, Exit closes the app at once. A running recording is still stopped and saved first.")
        Row(Modifier.fillMaxWidth().toggleable(value=quickShortcut,role=Role.Checkbox,onValueChange={ enabled ->
            try { com.fathi.voicerecorder.QuickRecordShortcut.update(ctx,enabled);settings.quickRecordShortcut=enabled;quickShortcut=enabled }
            catch(e: Exception) { AppLog.error("Could not change quick recording shortcut",e);message=e.message ?: "Shortcut update failed" }
        })) { Checkbox(checked=quickShortcut,onCheckedChange=null);Text("Quick recording launcher shortcut") }
        Text("During capture and local final encoding, a partial CPU wake lock is requested with a two-minute renewable timeout and released when work ends. This can use battery; it does not keep the screen on or bypass Android/OEM restrictions. Background recording still needs device testing.")
        Text("Off by default. Launcher support varies. Opens this app before capture; existing permissions and system-audio consent still apply. Long-press the app icon to find the shortcut.")
        Row(Modifier.fillMaxWidth().toggleable(value=postEnhancement,role=Role.Checkbox,onValueChange={ postEnhancement=it;settings.postRecordingEnhancement=it })) {
            Checkbox(checked=postEnhancement,onCheckedChange=null);Text("Enhance after recording (WAV only)")
        }
        LiveSilenceControls(settings)
        AutomaticCaptureControls(settings)
        CaptureRangeControls(settings)
        LiveDenoiseControls(settings)
        MicGateControls(settings)
        MixLevelControls(settings)
        Text("Off by default. Saves capture first, then opens the partial denoise/EQ draft while this app is foreground. Closing keeps the saved recording. Other formats stay saved without opening this WAV-only editor.")

        }
        if (category == "Format and quality") {
        PickerRow("Recording format", format.label, Format.values().toList(), { it.label }) { f ->
            settings.format = f
            val note = settings.normalize()
            normalizeNote = note
            format = settings.format
            sampleRate = settings.sampleRate
            bitDepth = settings.bitDepth
            bitRate = settings.bitRate
            stereo = settings.stereo
        }
        normalizeNote?.let { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }

        if(format==Format.VORBIS) Text("Vorbis, not Opus: temporary 16-bit WAV then local lossy Xiph encoding. Failure retains WAV. Extra space needed. Android/listening acceptance pending. System audio remains WAV.")
        if(format==Format.FLAC) Text("FLAC uses temporary 16-bit WAV and device lossless encoding after finish. Full decoded PCM is checked before saving; failure retains WAV. Device compatibility is unverified. System audio remains WAV.")
        if(format==Format.MP3) Text("MP3 uses temporary 16-bit PCM WAV and local LAME encoding after finish. Extra disk space is needed; failed encoding keeps a recovered WAV. System audio capture still uses WAV.")
        rateReadError?.let { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Text(if(checkingRates) "Checking sample-rate declarations" else "Only declared sample-rate candidates are selectable here. Not trial verified; active settings are not changed automatically.")
        if(!checkingRates && rateReadError==null && sampleRate !in rateChoices) Text("Current sample rate is not a declared candidate for this combination. Choose another rate or change source/format/channels. No automatic fallback was applied.")
        if(!checkingRates && rateReadError==null && rateChoices.isEmpty()) Text("No sample-rate candidates declared for this combination. Required format support remains unresolved, not hidden as successful.")
        PickerRow("Sample rate", sampleRate.toString() + " Hz", if(checkingRates) emptyList() else rateChoices, { it.toString() + " Hz" }) { r ->
            settings.sampleRate = r
            sampleRate = r
        }

        if(!checkingRates && rateReadError==null && (if(format.bitDepths.isNotEmpty()) bitDepth else bitRate) !in qualityChoices) Text("Current quality is unavailable or not applicable for this combination. System audio always uses 16-bit WAV; other choices are not silently applied.")
        if (format.bitDepths.isNotEmpty()) {
            PickerRow("Bit depth", bitDepth.toString() + " bit", if(checkingRates) emptyList() else qualityChoices, { it.toString() + " bit" }) { d ->
                settings.bitDepth = d
                bitDepth = d
            }
        } else {
            val unit = " kbps"
            PickerRow("Bit rate", bitRate.toString() + unit, if(checkingRates) emptyList() else qualityChoices, { it.toString() + unit }) { r ->
                settings.bitRate = r
                bitRate = r
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        }
        if (category == "Input and channels") {
        PickerRow("Recording source", source.label, Source.values().toList(), { it.label }) { src ->
            val r = checkSourceAvailable(ctx, src)
            if (r.first) {
                source = src
                settings.source = src
                if (src == Source.BOTH_MICS) {
                    stereo = true
                    settings.stereo = true
                }
            }
            message = r.second
        }

        Text("Reported input devices: " + inputDeviceCount + ". Device declarations are not recording-test results.",
            Modifier.padding(horizontal = 16.dp))

        ListItem(
            headlineContent = { Text("Stereo recording") },
            supportingContent = { Text(if (stereo) "On" else "Mono (default)") },
            trailingContent = { Switch(checked = stereo, onCheckedChange = null) },
            modifier = Modifier.toggleable(value = stereo, role = Role.Switch, onValueChange = onStereo)
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        ListItem(
            headlineContent = { Text(if (inspecting) "Inspecting declarations" else "Inspect selected configuration") },
            supportingContent = { Text("Input and encoder declarations only. Does not record audio or verify a working file.") },
            modifier = Modifier.clickable(enabled = !inspecting, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Inspect selected configuration declarations") {
                val selected = settings.captureConfig()
                inspecting = true
                scope.launch {
                    try {
                        val report = withContext(Dispatchers.Default) { CaptureCapabilities.inspect(ctx, selected) }
                        message = buildString {
                            append("Declared input candidates: ")
                            append(report.inputCandidates.joinToString().ifEmpty { "None or not applicable" })
                            append("\nDeclared encoder candidates: ")
                            append(report.encoderCandidates.joinToString().ifEmpty { "None or not applicable" })
                            append("\nPCM minimum buffer bytes: ")
                            append(report.minimumBufferBytes?.toString() ?: "Not applicable")
                            if (report.issues.isNotEmpty()) append("\n" + report.issues.joinToString("\n"))
                            append("\nNot trial-verified. A short recording, saved-file validation and playback on this device are still required.")
                        }
                        val summary=message ?: "Declaration inspection completed"
                        try{withContext(Dispatchers.IO){CaptureEvidence.declaration(ctx,selected,summary)}}catch(e:Exception){AppLog.error("Could not save declaration evidence",e);message=summary+"\nHistory save failed; no evidence entry was stored."}
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) {
                        AppLog.error("Could not inspect capture declarations", e)
                        message = "Could not inspect capture declarations. The details are in the log."
                    } finally { inspecting = false }
                }
            }
        )

        ListItem(
            headlineContent = { Text("System playback capture: "+playbackPackage.ifEmpty { "All eligible apps" }) },
            supportingContent = { Text("Select an app or all eligible playback; Android consent still required") },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel="Choose playback capture app") { showPlaybackApps=true }
        )
        }
        if (category == "Equalizer and models") {
        ListItem(
            headlineContent = { Text("Recording equalizer") },
            supportingContent = { Text("30 bands, minus 30 to plus 30 decibels each, for 16-bit WAV recording") },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open recording equalizer") { AppLog.log("Recording EQ opened by user");showEq = true }
        )

        ListItem(
            headlineContent = { Text("Recover enhancement audio") },
            supportingContent = { Text("Inspect retained accepted draft audio without changing originals") },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Inspect recoverable enhancement audio") { showRecovery = true }
        )
        ListItem(
            headlineContent = { Text("Models and licenses") },
            supportingContent = { Text("Installed neural models, integrity checks and bundled licenses") },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open models and licenses") { AppLog.log("Models opened by user");showModels = true }
        )
        }
        if (category == "Live mixer") { LiveMixerSettingsSection() }
        if (category == "App limits") { AppLimitsSection() }
        if (category == "Render") { RenderSettingsSection() }
        if (category == "Projects") { ProjectSettingsSection() }
        if (category == "Quick bar") { QuickBarSettingsSection() }
        if (category == "Diagnostics and storage") {
        CaptureHistoryControls()
        ListItem(headlineContent={Text("Capture evidence history")},supportingContent={Text("Private dated declarations and observations, not blanket capability approval")},modifier=Modifier.clickable{scope.launch{try{message=withContext(Dispatchers.IO){CaptureEvidence.display(ctx)}}catch(e:Exception){message=e.message ?: "Could not read capture history"}}})

        ListItem(
            headlineContent = { Text("Diagnostics and errors") },
            supportingContent = { Text("View app activity and errors") },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open diagnostics") { AppLog.log("Diagnostics opened by user"); showLog = true }
        )

        SpokenNotice(destinationError)
        Text("Selected recording destination: "+com.fathi.voicerecorder.RecordingDestination.spokenName(destination)+". New finished recordings are verified here; local audio remains. Primary designation is opt-in below. Existing recordings are not moved. Continuations are excluded to avoid overwriting a prior remote copy. Provider failures keep the local file.")
        BypassControl("Make selected folder primary for future new recordings",primaryDestination,destination!=null){value->try{com.fathi.voicerecorder.RecordingDestination.setPrimary(ctx,value);primaryDestination=value}catch(e:Exception){destinationError=e.message}}
        Text("Primary mode designates verified new documents in that folder as primary and lists them separately. Local recovery audio is retained visibly, never automatically deleted. Local edits do not update the primary document. Primary documents currently support open/share only. Automatic post-recording enhancement handoff is skipped in primary mode; manually editing local recovery does not update the primary. Existing recordings are never moved/copied, and continuation stays local. Turn off to keep additional-copy semantics.")
        TextButton(onClick={destinationPicker.launch(destination)}){Text("Choose writable recording destination")}
        TextButton(onClick={com.fathi.voicerecorder.RecordingDestination.clear(ctx);destination=null;primaryDestination=false}){Text("Use local recording folder only")}
        ListItem(
            headlineContent = { Text("Recordings folder") },
            supportingContent = { Text(RecorderService.recordingsDir().absolutePath) }
        )
        }
    }

    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Message") },
            text = { Text(m) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }
        )
    }

    if(showPlaybackApps) PlaybackAppDialog(onSelect={ playbackPackage=it;settings.playbackPackage=it;showPlaybackApps=false },onDismiss={ showPlaybackApps=false })
    if(showRecovery) DraftRecoveryDialog { showRecovery=false }
    if(showModels) ModelsDialog { showModels=false }

    if (showEq) EqDialog(recEngine, EqStore.RECORDING_KEY) { showEq = false }

    if (showLog) {
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("Diagnostics and errors") },
            text = {
                Column {
                    Text(
                        AppLog.allNewestFirst().ifEmpty { "Log is empty" },
                        modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())
                    )
                    TextButton(onClick = { message = AppLog.lastErrors() }) { Text("Read the last errors") }
                    TextButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("log", AppLog.all()))
                        message = "Log copied"
                    }) { Text("Copy log") }
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, AppLog.all())
                        }
                        ctx.startActivity(Intent.createChooser(send, "Share log"))
                    }) { Text("Share log") }
                    TextButton(onClick = {
                        try {
                            val f = AppLog.exportToFile(RecorderService.recordingsDir())
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                            val view = Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, "text/plain")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            ctx.startActivity(view)
                        } catch (e: ActivityNotFoundException) {
                            message = "Log saved in the recordings folder. No app is available to open text files."
                        } catch (e: Exception) {
                            message = "Could not save the log file"
                        }
                    }) { Text("Save and open text file") }
                    TextButton(onClick = { confirmClearLog = true }) { Text("Clear log") }
                }
            },
            confirmButton = { TextButton(onClick = { showLog = false }) { Text("Close") } }
        )
    }

    if (confirmClearLog) AlertDialog(
        onDismissRequest = { confirmClearLog = false },
        title = { Text("Clear log") },
        text = { Text(SettingsCopy.CLEAR_LOG_QUESTION) },
        confirmButton = { TextButton(onClick = { AppLog.clear(); confirmClearLog = false; showLog = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClearLog = false }) { Text("Cancel") } }
    )
}

@Composable
private fun <T> PickerRow(
    title: String,
    current: String,
    options: List<T>,
    label: (T) -> String,
    onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = { Text(current) },
            modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Choose " + title) { open = true }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(label(o)) }, onClick = { AppLog.log("Setting changed: " + title + " = " + label(o));onPick(o); open = false })
            }
        }
    }
}
