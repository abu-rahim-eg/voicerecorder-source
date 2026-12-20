package com.fathi.voicerecorder.ui
import com.fathi.voicerecorder.FilterMenuCoverage
import com.fathi.voicerecorder.DenoiseAvailability
import com.fathi.voicerecorder.OrderedAudioEffects
import com.fathi.voicerecorder.IntervalRepair

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import com.fathi.voicerecorder.RecordingSort
import com.fathi.voicerecorder.Settings
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fathi.voicerecorder.WavAnalysis
import com.fathi.voicerecorder.AppLog
import com.fathi.voicerecorder.DynamicsAudio
import com.fathi.voicerecorder.LinkedAudioLibrary
import com.fathi.voicerecorder.Recording
import com.fathi.voicerecorder.RecordingsRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun fmtTime(ms: Long): String {
    val total = if (ms > 0) ms / 1000 else 0L
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, s) else "%02d:%02d".format(java.util.Locale.US, m, s)
}

/** A recording as one line in the list: how long it lasts and when it was recorded, said in words. The name of a
 * recording is a timestamp, so the length and the date are what let him tell two of them apart by ear. */
/** How many recordings the search leaves, said in words: a search that filters in silence is a search he cannot use. */
internal fun searchResultLine(count: Int): String = when {
    count == 0 -> "No recording matches"
    count == 1 -> "1 recording matches"
    else -> count.toString() + " recordings match"
}

internal fun recordingDetail(durationMs: Long, date: String): String =
    (if (durationMs > 0L) "Lasts " + com.fathi.voicerecorder.SpokenTime.length(durationMs) else "Length not known") + ", recorded " + date

internal fun fmtSize(b: Long): String =
    if (b >= 1024L * 1024L) "%.1f MB".format(java.util.Locale.US, b / 1024.0 / 1024.0)
    else (b / 1024).toString() + " KB"

private fun shareRecording(ctx: Context, rec: Recording) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", rec.file)
    val mime = when (rec.ext) {
        "flac" -> "audio/flac"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a" -> "audio/mp4"
        "amr" -> "audio/amr"
        else -> "audio/ogg"
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share"))
}

@Composable
fun FilesScreen(sharedUris: List<Uri> = emptyList(), onSharedConsumed: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var multitrackLinked by remember { mutableStateOf<LinkedAudioLibrary.Entry?>(null) }
    var batchOpen by remember{mutableStateOf(false)}
    var multitrack by remember { mutableStateOf(false) }
    var addChoice by remember { mutableStateOf(false) }
    var pendingFile by remember { mutableStateOf<Uri?>(null) }
    var pendingFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var linkedRevision by remember { mutableStateOf(0) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var shareMessage by remember { mutableStateOf<String?>(null) }
    val linkedLibrary=remember { LinkedAudioLibrary(ctx) }
    val importPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingFile=uri }
    val multiPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if(uris.isNotEmpty())pendingFiles=uris }
    val folderPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if(uri!=null) scope.launch { try { withContext(Dispatchers.IO) {linkedLibrary.add(uri,true)};linkedRevision++;linkError=null } catch(e: kotlinx.coroutines.CancellationException) {throw e} catch(e: Exception) {AppLog.error("Folder link failed",e);linkError="Could not link selected folder: "+(e.message ?: "permission unavailable")} }
    }
    var recordings by remember { mutableStateOf<List<Recording>>(emptyList()) }
    var primaryRecoveryPaths by remember{mutableStateOf<Set<String>>(emptySet())}
    var loading by remember { mutableStateOf(true) }
    var dynamicsTarget by remember { mutableStateOf<Pair<Recording,DynamicsAudio.Kind>?>(null) }
    var clickTarget by remember {mutableStateOf<Recording?>(null)}
    var repairTarget by remember {mutableStateOf<Recording?>(null)}
    var spectralTarget by remember {mutableStateOf<Recording?>(null)}
    var roomTarget by remember {mutableStateOf<Recording?>(null)}
    var humTarget by remember {mutableStateOf<Recording?>(null)}
    var sileroTarget by remember {mutableStateOf<Recording?>(null)}
    var intervalRepairTarget by remember {mutableStateOf<Pair<Recording,IntervalRepair.Mode>?>(null)}
    var timeEditTarget by remember {mutableStateOf<Recording?>(null)}
    var gapTarget by remember { mutableStateOf<Recording?>(null) }
    var normalizeTarget by remember { mutableStateOf<Recording?>(null) }
    var pcm16Target by remember{mutableStateOf<Recording?>(null)}
    var continuationTarget by remember{mutableStateOf<Recording?>(null)}
    var orderedInitial by remember {mutableStateOf<List<OrderedAudioEffects.Kind>>(emptyList())}
    var orderedTarget by remember { mutableStateOf<Recording?>(null) }
    var enhancementTarget by remember { mutableStateOf<Recording?>(null) }
    var flacTarget by remember { mutableStateOf<Recording?>(null) }
    var mp3Target by remember { mutableStateOf<Recording?>(null) }
    var prepareTarget by remember { mutableStateOf<Recording?>(null) }
    var denoiseTarget by remember { mutableStateOf<Recording?>(null) }
    var tempoTarget by remember { mutableStateOf<Recording?>(null) }
    var fadeTarget by remember { mutableStateOf<Recording?>(null) }
    var trimTarget by remember { mutableStateOf<Recording?>(null) }
    var xfadeTarget by remember { mutableStateOf<Recording?>(null) }
    var selected by remember { mutableStateOf<Recording?>(null) }
    var menuFor by remember { mutableStateOf<Recording?>(null) }
    var renameTarget by remember { mutableStateOf<Recording?>(null) }
    var deleteTarget by remember { mutableStateOf<Recording?>(null) }
    var infoTarget by remember { mutableStateOf<Recording?>(null) }
    var measurementTarget by remember { mutableStateOf<Recording?>(null) }
    var measurementJob by remember { mutableStateOf<Job?>(null) }
    var measurementResult by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var operationError by remember { mutableStateOf<String?>(null) }
    val filesView = androidx.compose.ui.platform.LocalView.current
    val fmt = remember { SimpleDateFormat("EEEE yyyy-MM-dd HH:mm", Locale.ENGLISH) }

    fun reload() {
        scope.launch {
            try {
                recordings=withContext(Dispatchers.IO){RecordingsRepo.list()}
                try{val primary=withContext(Dispatchers.IO){com.fathi.voicerecorder.PrimaryCaptureLibrary.registry(ctx).list()};primaryRecoveryPaths=primary.entries.map{it.recoveryPath}.toSet();if(primary.unreadable>0)operationError="Some primary registry entries cannot be read. Local files remain available; inspect primary records before editing."}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){operationError="Local recordings loaded, but primary recovery labels are unavailable. Inspect primary records before editing.";AppLog.error("Primary recovery labels unavailable",e)}
            }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                AppLog.error("Could not load recordings", e)
                operationError = "Could not load recordings. Check storage access. The details are in the log."
            } finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { reload() }

    // Files another app shared are copied into the recordings folder straight away, because a shared file's read
    // permission does not survive the app being closed. One message carries the count and every name.
    LaunchedEffect(sharedUris) {
        if (sharedUris.isEmpty()) return@LaunchedEffect
        val imported = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        var stopped: String? = null
        // A share can arrive before storage access is granted, so a failure here must be said, never thrown at the app.
        try {
        val dir = com.fathi.voicerecorder.RecorderService.recordingsDir()
        withContext(Dispatchers.IO) {
            for (uri in sharedUris) {
                val name = runCatching {
                    ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment ?: "Shared audio"
                if (!com.fathi.voicerecorder.AudioImport.accepts(name)) { skipped += name; continue }
                try {
                    com.fathi.voicerecorder.AudioImport.copy(dir, name, com.fathi.voicerecorder.AudioImport.Choice.NUMBERED, open = {
                        ctx.contentResolver.openInputStream(uri) ?: error("That shared file cannot be read")
                    })
                    imported += name
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { AppLog.error("Shared file import failed", e); skipped += name }
            }
        }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { AppLog.error("Shared files could not be imported", e); stopped = e.message ?: "No reason was given." }
        val done = if (imported.size == 1) "Imported one shared file: " else "Imported " + imported.size + " shared files: "
        val left = if (skipped.size == 1) "one was skipped: " else skipped.size.toString() + " were skipped: "
        shareMessage = when {
            stopped != null && imported.isEmpty() -> "Nothing was imported: " + stopped + "."
            stopped != null -> done + imported.joinToString(", ") + ". Then it stopped: " + stopped + "."
            imported.isEmpty() && skipped.isEmpty() -> null
            skipped.isEmpty() -> done + imported.joinToString(", ") + "."
            imported.isEmpty() -> "Nothing was imported. " + (if (skipped.size == 1) "One shared file was skipped: " else skipped.size.toString() + " shared files were skipped: ") + skipped.joinToString(", ") + "."
            else -> done + imported.joinToString(", ") + ". " + left + skipped.joinToString(", ") + "."
        }
        reload()
        onSharedConsumed()
    }

    if(addChoice) AlertDialog(onDismissRequest={addChoice=false},title={Text("Add to My Recordings")},text={Text("Choose File or Folder. A file can be linked read-only or explicitly copied. A folder is linked for browsing without copying its contents. Originals are never moved or deleted.")},confirmButton={Column {
        TextButton(onClick={addChoice=false;importPicker.launch(arrayOf("audio/*"))}) {Text("File: choose an audio file")}
        TextButton(onClick={addChoice=false;multiPicker.launch(arrayOf("audio/*"))}) {Text("Several files at once: choose more than one")}
        TextButton(onClick={addChoice=false;folderPicker.launch(null)}) {Text("Folder: choose a folder to link")}
    }},dismissButton={TextButton(onClick={addChoice=false}) {Text("Cancel")}})
    pendingFile?.let { uri ->AlertDialog(onDismissRequest={pendingFile=null},title={Text("Add selected audio file")},text={Text("Link opens the source read-only without copying. Copy opens an explicit import dialog for editing a separate copy. The source is never moved or deleted.")},confirmButton={Column {
        TextButton(onClick={scope.launch { try {withContext(Dispatchers.IO) {linkedLibrary.add(uri,false)};linkedRevision++;pendingFile=null;linkError=null} catch(e: kotlinx.coroutines.CancellationException) {throw e} catch(e: Exception) {AppLog.error("Audio file link failed",e);linkError="Could not link selected file: "+(e.message ?: "permission unavailable")} }}) {Text("Link read-only, no copy")}
        TextButton(onClick={pendingFile=null;importUri=uri}) {Text("Copy to recordings for editing")}
    }},dismissButton={TextButton(onClick={pendingFile=null}) {Text("Cancel")}}) }
    importUri?.let { uri -> AudioImportDialog(uri,onDismiss={ importUri=null },onImported={ reload() }) }
    if(pendingFiles.isNotEmpty())MultiImportDialog(pendingFiles,onDismiss={pendingFiles=emptyList()},onImported={pendingFiles=emptyList();reload()})
    if(batchOpen)AudioBatchDialog(recordings){batchOpen=false;reload()}
    if(multitrack) MultitrackDialog(recordings,initialLinked=multitrackLinked,onDismiss={multitrack=false;multitrackLinked=null;reload()})
    val folderName = remember { com.fathi.voicerecorder.RecorderService.recordingsDir().name }
    val folderNote = remember { com.fathi.voicerecorder.StudioPro.recordings().reason }
    Column(Modifier.fillMaxSize()) {
        Text("My recordings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() })
        Text("Recordings are saved in the folder " + folderName + " in internal storage.", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        folderNote?.let { note -> Text(note, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { contentDescription = note }) }
        TextButton(onClick={multitrackLinked=null;multitrack=true}) { Text("Multitrack project") }
        TextButton(enabled=recordings.isNotEmpty(),onClick={batchOpen=true}){Text("Batch process files")}
        TextButton(onClick={ addChoice=true }) { Text("Add file or folder") }
        PrimaryCaptureControl()
        LinkedAudioControl(linkedRevision,onImport={ importUri=it },onEditInPlace={multitrackLinked=it;multitrack=true})
        linkError?.let { Text(it, modifier = Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
        shareMessage?.let { message -> Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search recordings") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        var sortChoice by remember { mutableStateOf(RecordingSort.fromName(Settings(ctx).recordingSort)) }
        var sortMenu by remember { mutableStateOf(false) }
        val sortView = androidx.compose.ui.platform.LocalView.current
        Box {
            TextButton(onClick = { sortMenu = true }, modifier = Modifier.semantics { contentDescription = "Sort recordings. Now: " + sortChoice.label }) { Text("Sort: " + sortChoice.label) }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                for (choice in RecordingSort.values()) DropdownMenuItem(
                    text = { Text((if (choice == sortChoice) "Selected: " else "") + choice.label) },
                    onClick = { sortMenu = false; sortChoice = choice; Settings(ctx).recordingSort = choice.name; sortView.announceForAccessibility("Sorted: " + choice.label) }
                )
            }
        }
        val visible = sortChoice.sort(recordings.filter { it.name.contains(query.trim(), ignoreCase = true) })
        // The search filters by ear too: the count is said once he stops typing, not on every keystroke.
        LaunchedEffect(query) {
            if (query.isBlank() || loading) return@LaunchedEffect
            delay(600)
            sortView.announceForAccessibility(searchResultLine(visible.size))
        }
        if (!loading && visible.isEmpty()) {
            Text(if (recordings.isEmpty()) "No recordings yet. Start a recording from the Record tab."
                 else "No matching recordings.", Modifier.padding(24.dp))
        } else {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(visible, key = { it.file.absolutePath }) { rec ->
                ListItem(
                    headlineContent = { Text(rec.name) },
                    supportingContent={
                        val detail = recordingDetail(rec.durationMs, fmt.format(Date(rec.lastModified)))
                        Text(if(rec.file.absolutePath in primaryRecoveryPaths)"Retained local recovery. Edits/rename/delete here do not change the registered primary document. "+detail else detail)
                    },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { menuFor = rec }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Options for " + rec.name)
                            }
                            DropdownMenu(expanded = menuFor == rec, onDismissRequest = { menuFor = null }) {
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = { menuFor = null; shareRecording(ctx, rec) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = { menuFor = null; renameTarget = rec }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = { menuFor = null; deleteTarget = rec }
                                )
                                if (rec.ext.equals("wav", ignoreCase = true)) DropdownMenuItem(
                                    text = { Text("Measure WAV sample levels") },
                                    onClick = {
                                        menuFor = null; measurementTarget = rec; measurementResult = null
                                        measurementJob = scope.launch {
                                            try {
                                                val result = withContext(Dispatchers.IO) {
                                                    val context = kotlin.coroutines.coroutineContext
                                                    WavAnalysis.measure(rec.file) { !context.isActive }
                                                }
                                                fun db(value: Double): String = if (value == Double.NEGATIVE_INFINITY)
                                                    "Silence" else com.fathi.voicerecorder.SpokenLevel.db(value)
                                                measurementResult = buildString {
                                                    append("Sample-domain measurement only, not loudness units or true peak. Full-scale samples do not by themselves prove audible clipping.\n")
                                                    result.channels.forEachIndexed { index, channel ->
                                                        append("\nChannel " + (index + 1) + ":\nSample peak: " + db(channel.peakDbfs))
                                                        append("\nRMS: " + db(channel.rmsDbfs))
                                                        append("\nFull-scale samples: " + channel.fullScaleSamples + "\n")
                                                    }
                                                }
                                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                            catch (e: Exception) {
                                                AppLog.error("Could not measure WAV sample levels", e)
                                                measurementResult = "Could not measure this WAV file. The details are in the log. The recording was not changed."
                                            }
                                        }
                                    }
                                )
                                if (rec.ext.equals("wav", ignoreCase = true)) DropdownMenuItem(
                                    text = { Text("Export FLAC copy") },
                                    onClick = { menuFor=null;flacTarget=rec }
                                )
                                if (rec.ext.equals("wav", ignoreCase = true)) DropdownMenuItem(
                                    text = { Text("Export MP3 copy") },
                                    onClick = { menuFor=null;mp3Target=rec }
                                )
                                if (rec.ext.equals("wav", ignoreCase = true)) DropdownMenuItem(
                                    text = { Text("Convert to mono, optional") },
                                    onClick = { menuFor=null;prepareTarget=rec }
                                )
                                val isWav = rec.ext.equals("wav", ignoreCase = true)
                                DropdownMenuItem(text={Text("Normalize / EQ / all filter settings")},onClick={menuFor=null;orderedInitial=emptyList();orderedTarget=rec})
                                if (isWav) DropdownMenuItem(text = { Text("Enhancement draft") },onClick = { menuFor=null;enhancementTarget=rec })
                                DropdownMenuItem(text={Text("Prepare PCM16 WAV / preview")},onClick={menuFor=null;pcm16Target=rec})
                                if(!isWav)DropdownMenuItem(text={Text("Prepare WAV to continue recording")},onClick={menuFor=null;continuationTarget=rec})
                                // Same six groups as the Add filters window of the all-filters list.
                                MenuHeading(OrderedAudioEffects.Category.NEURAL.label)
                                FilterMenuCoverage.forCategory(OrderedAudioEffects.Category.NEURAL).forEach {kind->DropdownMenuItem(text={Text(kind.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(kind);orderedTarget=rec})}
                                if (isWav) DropdownMenuItem(text = { Text("Speech denoise") },onClick = { menuFor=null;denoiseTarget=rec })
                                DropdownMenuItem(text={Text("Neural room dereverb")},onClick={menuFor=null;roomTarget=rec})
                                if (isWav) DropdownMenuItem(text={Text("Silero speech gate")},onClick={menuFor=null;sileroTarget=rec})
                                MenuHeading(OrderedAudioEffects.Category.REPAIR.label)
                                if (isWav) {
                                    DropdownMenuItem(text={Text("Sound repair draft")},onClick={menuFor=null;repairTarget=rec})
                                    DropdownMenuItem(text={Text("Selected breath interval repair")},onClick={menuFor=null;intervalRepairTarget=rec to IntervalRepair.Mode.BREATH})
                                    DropdownMenuItem(text={Text("Selected plosive interval repair")},onClick={menuFor=null;intervalRepairTarget=rec to IntervalRepair.Mode.PLOSIVE})
                                    DropdownMenuItem(text={Text("Isolated click repair")},onClick={menuFor=null;clickTarget=rec})
                                    if(DenoiseAvailability.SPECTRAL_PROFILE) DropdownMenuItem(text={Text("Spectral noise profile")},onClick={menuFor=null;spectralTarget=rec})
                                    DropdownMenuItem(text={Text("Mains hum repair")},onClick={menuFor=null;humTarget=rec})
                                }
                                MenuHeading(OrderedAudioEffects.Category.TONE.label)
                                DropdownMenuItem(text={Text(OrderedAudioEffects.Kind.EQ.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(OrderedAudioEffects.Kind.EQ);orderedTarget=rec})
                                MenuHeading(OrderedAudioEffects.Category.DYNAMICS.label)
                                FilterMenuCoverage.forCategory(OrderedAudioEffects.Category.DYNAMICS).forEach {kind->DropdownMenuItem(text={Text(kind.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(kind);orderedTarget=rec})}
                                if (isWav) DynamicsAudio.Kind.values().forEach { kind -> DropdownMenuItem(
                                    text={ Text(kind.label+" draft") },
                                    onClick={ menuFor=null;dynamicsTarget=rec to kind }
                                ) }
                                listOf(OrderedAudioEffects.Kind.SATURATION,OrderedAudioEffects.Kind.LIMITER).forEach {kind->DropdownMenuItem(text={Text(kind.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(kind);orderedTarget=rec})}
                                MenuHeading(OrderedAudioEffects.Category.LEVEL.label)
                                FilterMenuCoverage.forCategory(OrderedAudioEffects.Category.LEVEL).forEach {kind->DropdownMenuItem(text={Text(kind.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(kind);orderedTarget=rec})}
                                if (isWav) DropdownMenuItem(text={ Text("Normalize draft") },onClick={ menuFor=null;normalizeTarget=rec })
                                DropdownMenuItem(text={Text(OrderedAudioEffects.Kind.NORMALIZE.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(OrderedAudioEffects.Kind.NORMALIZE);orderedTarget=rec})
                                MenuHeading(OrderedAudioEffects.Category.TIME.label)
                                FilterMenuCoverage.forCategory(OrderedAudioEffects.Category.TIME).forEach {kind->DropdownMenuItem(text={Text(kind.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(kind);orderedTarget=rec})}
                                if (isWav) {
                                    DropdownMenuItem(text={ Text("Shorten quiet gaps") },onClick={ menuFor=null;gapTarget=rec })
                                    DropdownMenuItem(text={Text("Silence or delete selected time interval")},onClick={menuFor=null;timeEditTarget=rec})
                                }
                                DropdownMenuItem(text={Text(OrderedAudioEffects.Kind.GAPS.label+" / settings and preview")},onClick={menuFor=null;orderedInitial=listOf(OrderedAudioEffects.Kind.GAPS);orderedTarget=rec})
                                DropdownMenuItem(text={Text("Tempo and pitch (new copy)")},onClick={menuFor=null;tempoTarget=rec})
                                DropdownMenuItem(text={Text("Fade in and fade out (new copy)")},onClick={menuFor=null;fadeTarget=rec})
                                DropdownMenuItem(text={Text("Trim start and end (new copy)")},onClick={menuFor=null;trimTarget=rec})
                                DropdownMenuItem(text={Text("Crossfade at a point (new copy)")},onClick={menuFor=null;xfadeTarget=rec})
                                DropdownMenuItem(
                                    text = { Text("File information") },
                                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                    onClick = { menuFor = null; infoTarget = rec }
                                )
                            }
                        }
                    },
                    modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Play " + rec.name) { selected = rec }.semantics { customActions = listOf(CustomAccessibilityAction("More actions for " + rec.name) { menuFor = rec; true }, CustomAccessibilityAction("File information") { infoTarget = rec; true }, CustomAccessibilityAction("Rename") { renameTarget = rec; true }, CustomAccessibilityAction("Delete") { deleteTarget = rec; true }) }
                )
                HorizontalDivider()
            }
        }
    }
    }

    measurementTarget?.let { rec ->
        val closeMeasurement: () -> Unit = {
            measurementJob?.cancel(); measurementJob = null; measurementTarget = null; measurementResult = null
        }
        AlertDialog(
            onDismissRequest = closeMeasurement,
            title = { Text("WAV sample levels: " + rec.name) },
            text = { Text(measurementResult ?: "Measuring sample peak and RMS locally. The recording is read-only. Close to cancel.") },
            confirmButton = { TextButton(onClick = closeMeasurement) { Text("Close") } }
        )
    }

    operationError?.let { error ->
        AlertDialog(
            onDismissRequest = { operationError = null },
            title = { Text("That did not work") },
            text = { Text(error) },
            confirmButton = { TextButton(onClick = { operationError = null }) { Text("Close") } }
        )
    }

    dynamicsTarget?.let { target -> EnhancementDialog(target.first,initialDynamics=target.second) { dynamicsTarget=null;reload() } }
    clickTarget?.let {rec ->EnhancementDialog(rec,initialClick=true) {clickTarget=null;reload()}}
    repairTarget?.let {rec ->EnhancementDialog(rec,repairView=true) {repairTarget=null;reload()}}
    spectralTarget?.let {rec ->EnhancementDialog(rec,initialSpectral=true) {spectralTarget=null;reload()}}
    roomTarget?.let {rec ->RoomEntryDialog(rec) {roomTarget=null;reload()}}
    humTarget?.let {rec ->EnhancementDialog(rec,initialHum=true) {humTarget=null;reload()}}
    sileroTarget?.let {rec ->EnhancementDialog(rec,initialSilero=true) {sileroTarget=null;reload()}}
    intervalRepairTarget?.let {(rec,mode) ->SelectionEditDialog(rec.file,repairMode=mode) {intervalRepairTarget=null;reload()}}
    timeEditTarget?.let {rec ->SelectionEditDialog(rec.file) {timeEditTarget=null;reload()}}
    gapTarget?.let { rec -> GapShorteningDialog(rec) {gapTarget=null;reload()} }
    normalizeTarget?.let { rec -> EnhancementDialog(rec,standaloneNormalize=true) { normalizeTarget=null;reload() } }
    pcm16Target?.let{rec->Pcm16PreparationDialog(rec,onDismiss={pcm16Target=null;reload()},onPrepared={pcm16Target=null;selected=it;reload()})}
    continuationTarget?.let{rec->ContinueRecordingEntryDialog(rec){continuationTarget=null;reload()}}
    orderedTarget?.let {rec->OrderedFileEntryDialog(rec,orderedInitial){orderedTarget=null;reload()}}
    enhancementTarget?.let { rec -> EnhancementDialog(rec) { enhancementTarget=null;reload() } }
    flacTarget?.let { rec -> FlacExportDialog(rec) { flacTarget=null;reload() } }
    mp3Target?.let { rec -> Mp3ExportDialog(rec) { mp3Target=null;reload() } }
    prepareTarget?.let { rec -> MonoPreparationDialog(rec) { prepareTarget=null;reload() } }
    denoiseTarget?.let { rec -> DenoiseDialog(rec) { denoiseTarget=null;reload() } }
    tempoTarget?.let { rec -> AlertDialog(onDismissRequest={tempoTarget=null;reload()},title={Text("Tempo and pitch")},text={Column(Modifier.verticalScroll(rememberScrollState())){TempoPitchPanel(rec.file)}},confirmButton={TextButton(onClick={tempoTarget=null;reload()}){Text("Close")}}) }
    xfadeTarget?.let { rec -> AlertDialog(onDismissRequest={xfadeTarget=null;reload()},title={Text("Crossfade")},text={Column(Modifier.verticalScroll(rememberScrollState())){FileCrossfadePanel(rec.file)}},confirmButton={TextButton(onClick={xfadeTarget=null;reload()}){Text("Close")}}) }
    trimTarget?.let { rec -> AlertDialog(onDismissRequest={trimTarget=null;reload()},title={Text("Trim start and end")},text={Column(Modifier.verticalScroll(rememberScrollState())){FileTrimPanel(rec.file)}},confirmButton={TextButton(onClick={trimTarget=null;reload()}){Text("Close")}}) }
    fadeTarget?.let { rec -> AlertDialog(onDismissRequest={fadeTarget=null;reload()},title={Text("Fade in and fade out")},text={Column(Modifier.verticalScroll(rememberScrollState())){FileFadePanel(rec.file)}},confirmButton={TextButton(onClick={fadeTarget=null;reload()}){Text("Close")}}) }

    selected?.let { rec ->
        LaunchedEffect(rec) { com.fathi.voicerecorder.ProjectSession.offer(rec) }
        PlayerDialog(recording = rec, onDismiss = { selected = null })
    }

    renameTarget?.let { rec ->
        RenameDialog(rec) { renameTarget = null; reload() }
    }

    deleteTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete recording") },
            text = { Text("Permanently delete " + rec.name + "? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (!RecordingsRepo.delete(rec)) {
                        operationError = "Could not delete this recording. The file may be in use or unavailable."
                    } else filesView.announceForAccessibility("Deleted " + rec.name)
                    deleteTarget = null
                    reload()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }

    infoTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text("File information") },
            text = {
                Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState())) {
                    Text("Name: " + rec.name)
                    Text("Type: " + rec.ext.uppercase())
                    Text("Size: " + fmtSize(rec.sizeBytes))
                    Text("Duration: " + fmtTime(rec.durationMs))
                    Text("Date: " + fmt.format(Date(rec.lastModified)))
                    Text("Path: " + rec.file.absolutePath)
                    LoudnessSummaryControl(rec.file)
                }
            },
            confirmButton = { TextButton(onClick = { infoTarget = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun RenameDialog(rec: Recording, onDone: () -> Unit) {
    var name by remember { mutableStateOf(rec.file.nameWithoutExtension) }
    var error by remember { mutableStateOf<String?>(null) }
    val renameView = androidx.compose.ui.platform.LocalView.current
    fun refuse(sentence: String) { error = sentence; renameView.announceForAccessibility(sentence) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Rename") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("New name") },
                    singleLine = true,
                    isError = error != null
                )
                error?.let { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = com.fathi.voicerecorder.RecordingNames.renameProblem(rec.file, name)
                when {
                    problem != null -> refuse(problem)
                    RecordingsRepo.rename(rec, name) -> { renameView.announceForAccessibility("Renamed to " + name.trim()); onDone() }
                    else -> refuse("Could not rename this recording. The file may be in use or unavailable.")
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}
