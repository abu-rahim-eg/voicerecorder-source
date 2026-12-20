package com.fathi.voicerecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.fathi.voicerecorder.ui.AppIcons
import com.fathi.voicerecorder.ui.EnhancementDialog
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.fathi.voicerecorder.ui.FilesScreen
import com.fathi.voicerecorder.ui.RecordScreen
import com.fathi.voicerecorder.ui.SettingsScreen

private val BlackScheme = darkColorScheme(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF1A1A1A),
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424)
)

class MainActivity : ComponentActivity() {

    private var quickRequest by mutableStateOf(false)

    /** One settings reader for the whole screen, instead of a new one on every poll. */
    private val appSettings by lazy { Settings(this) }

    private companion object { const val SHARED_FILES = "shared_files" }

    /** Audio another app shared with Studio Pro. Copied into the recordings folder as soon as it arrives. */
    private var sharedFiles by mutableStateOf<List<Uri>>(emptyList())

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent);setIntent(intent);quickRequest=QuickRecordShortcut.accepts(this,intent)
        // A second share adds to the files still waiting; it never replaces them.
        sharedFiles=mergeShared(sharedFiles.map{it.toString()},sharedFilesOf(intent).map{it.toString()})
    }

    private fun mergeShared(existing:List<String>,incoming:List<String>):List<Uri> =
        SharedAudio.merge(existing,incoming).map{Uri.parse(it)}

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(SHARED_FILES,ArrayList(sharedFiles.map{it.toString()}))
    }

    /** A share carries one stream, a list of streams, clip data, or more than one of those. */
    private fun sharedFilesOf(intent: Intent?): List<Uri> {
        if (intent == null || !SharedAudio.accepts(intent.action)) return emptyList()
        val raw = intent.extras?.get(Intent.EXTRA_STREAM)
        val single = (raw as? Uri)?.toString()
        val multiple = when (raw) {
            is ArrayList<*> -> raw.filterIsInstance<Uri>().map { it.toString() }
            is Array<*> -> raw.filterIsInstance<Uri>().map { it.toString() }
            else -> emptyList()
        }
        val clip = intent.clipData?.let { data -> (0 until data.itemCount).mapNotNull { data.getItemAt(it).uri?.toString() } } ?: emptyList()
        val files = SharedAudio.order(single, multiple, clip).map { Uri.parse(it) }
        intent.removeExtra(Intent.EXTRA_STREAM);intent.clipData = null
        return files
    }

    private var afterCapture: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        AppLog.log("Permission results: " + result.entries.joinToString { it.key.substringAfterLast('.') + "=" + it.value })
        askAllFilesAccess()
    }

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        if (r.resultCode == RESULT_OK && r.data != null) {
            RecorderService.projectionData = r.data
            RecorderService.projectionResultCode = r.resultCode
            AppLog.log("System audio consent received")
            afterCapture?.invoke()
        } else {
            AppLog.log("System audio consent declined")
        }
        afterCapture = null
    }

    private fun granted(p: String) =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)

    private fun missingPermissions(): List<String> {
        val need = mutableListOf<String>()
        if (!granted(Manifest.permission.RECORD_AUDIO)) need.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT < 30 && !granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        return need
    }

    private fun askAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + packageName)
                )
            )
        }
    }

    /** A toast is not reliably spoken, so every short refusal is said aloud as well as shown. */
    fun sayShort(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        window?.decorView?.announceForAccessibility(text)
    }

    fun ensureReady(): Boolean {
        if (granted(Manifest.permission.RECORD_AUDIO) && hasStorageAccess()) return true
        sayShort("Grant the required permissions, then try recording again")
        val need = missingPermissions()
        if (need.isNotEmpty()) permissionLauncher.launch(need.toTypedArray()) else askAllFilesAccess()
        return false
    }

    fun askCapture(then: () -> Unit) {
        afterCapture = then
        val mpm = getSystemService(MediaProjectionManager::class.java)
        captureLauncher.launch(mpm.createScreenCaptureIntent())
    }

    override fun onResume() {
        super.onResume(); AppLog.log("Activity resumed")
        // A folder that was fixed while the app was away is tried again, so a fallback does not outlive its cause.
        if (!RecorderService.isRecording) StudioPro.recheck()
    }
    override fun onPause() { AppLog.log("Activity paused"); super.onPause() }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        AppLimits.init(this)
        KeepAliveService.start(this)
        KeepAliveService.closeScreen={runOnUiThread{finishAndRemoveTask()}}
        AppLog.log("Activity created")
        ModelMaintenance.schedule(this)
        quickRequest=QuickRecordShortcut.accepts(this,intent)
        // Files shared before the screen was rebuilt are kept instead of disappearing.
        val restoredShared=savedInstanceState?.getStringArrayList(SHARED_FILES).orEmpty()
        sharedFiles=mergeShared(restoredShared,sharedFilesOf(intent).map{it.toString()})

        val need = missingPermissions()
        if (need.isNotEmpty()) permissionLauncher.launch(need.toTypedArray()) else askAllFilesAccess()

        setContent {
            MaterialTheme(colorScheme = BlackScheme) {
                var exportJobsOpen by remember{mutableStateOf(false)}
                var modelPrompt by remember{mutableStateOf<List<com.fathi.voicerecorder.ModelReadiness.Item>?>(null)}
                var exitConfirmOpen by remember{mutableStateOf(false)}
                var exitDontAsk by remember{mutableStateOf(false)}
                val progressView = androidx.compose.ui.platform.LocalView.current
                LaunchedEffect(Unit) {
                    // Spoken progress every 30 seconds while recording, on every tab.
                    var lastBucket = -1L
                    var lastCapture = RecorderService.lastCaptureMessage
                    fun captureState(): String = when {
                        RecorderService.encodingResult -> "encoding"
                        RecorderService.isRecording && RecorderService.isPaused -> "paused"
                        RecorderService.isRecording && RecorderService.automaticWaiting -> "waiting"
                        RecorderService.isRecording -> "recording"
                        else -> "idle"
                    }
                    var lastState = captureState()
                    while(true) {
                        delay(1000)
                        // A saved recording, a kept WAV file or a capture failure is said wherever he is in the app.
                        SpokenProgress.captureNoticeDue(lastCapture, RecorderService.lastCaptureMessage)?.let { line ->
                            lastCapture = line
                            progressView.announceForAccessibility(line)
                        }
                        // Pressing record, pausing and stopping are answered at once, not thirty seconds later.
                        val state = captureState()
                        SpokenProgress.stateNotice(lastState, state)?.let { progressView.announceForAccessibility(it) }
                        lastState = state
                        if(RecorderService.isRecording && !RecorderService.isPaused && !RecorderService.encodingResult) {
                            val sec = RecorderService.elapsedMillis() / 1000
                            if(lastBucket < 0) lastBucket = SpokenProgress.startBucket(sec)
                            else SpokenProgress.dueBucket(lastBucket, sec)?.let { lastBucket = it; progressView.announceForAccessibility(SpokenProgress.timeText(sec.toInt())) }
                        } else if(!RecorderService.isRecording) lastBucket = -1L
                    }
                }
                if(exitConfirmOpen) androidx.compose.material3.AlertDialog(
                    onDismissRequest={exitConfirmOpen=false},
                    title={Text("Exit Studio Pro?")},
                    text={androidx.compose.foundation.layout.Column{
                        Text(if(RecorderService.isRecording) "A recording is running. Exiting stops it and saves it first, then closes the app." else "This closes the app.")
                        Row(Modifier.fillMaxWidth().toggleable(value=exitDontAsk,role=androidx.compose.ui.semantics.Role.Checkbox,onValueChange={exitDontAsk=it})){
                            androidx.compose.material3.Checkbox(checked=exitDontAsk,onCheckedChange=null)
                            Text("Do not ask before exiting again. You can turn this back on in Settings, Recording behavior.")
                        }
                    }},
                    dismissButton={androidx.compose.material3.TextButton(onClick={exitConfirmOpen=false}){Text("Stay in the app")}},
                    confirmButton={androidx.compose.material3.TextButton(onClick={exitConfirmOpen=false;if(exitDontAsk)Settings(this@MainActivity).confirmExit=false;KeepAliveService.exit(this@MainActivity)}){Text("Exit now")}}
                )
                if(exportJobsOpen)com.fathi.voicerecorder.ui.AudioExportJobsDialog{exportJobsOpen=false}
                LaunchedEffect(Unit) {
                    modelPrompt = withContext(Dispatchers.IO) { runCatching { com.fathi.voicerecorder.ModelReadiness.missing(this@MainActivity) }.getOrDefault(emptyList()) }
                }
                modelPrompt?.let{ missing -> if(missing.isNotEmpty()) com.fathi.voicerecorder.ui.ModelFolderPrompt(missing){ modelPrompt=null } }
                var pendingEnhancement by remember { mutableStateOf<Recording?>(null) }
                val lifecycle=LocalLifecycleOwner.current
                LaunchedEffect(lifecycle) {
                    lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        withContext(Dispatchers.IO) {
                            val job=kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
                            try { ModelMaintenance.run(this@MainActivity) { job?.isActive == false || RecorderService.isRecording } }
                            catch(e:kotlinx.coroutines.CancellationException) {throw e}
                            catch(e:Exception) {AppLog.error("Cannot check persistent models on open",e)}
                        }
                        kotlinx.coroutines.awaitCancellation()
                    }
                }
                LaunchedEffect(quickRequest) {
                    if(quickRequest) {
                        while(!lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) delay(100)
                        quickRequest=false
                        if(!Settings(this@MainActivity).quickRecordShortcut) {
                            sayShort("Quick recording is disabled in Settings")
                        } else if(RecorderService.isRecording || RecorderService.session.state!=RecordingSession.State.IDLE) {
                            sayShort("A recording is already active. Use its controls.")
                        } else if(ensureReady()) {
                            val selected=Settings(this@MainActivity).source
                            val start={
                                try { startForegroundService(Intent(this@MainActivity,RecorderService::class.java).setAction(RecorderService.ACTION_START));Unit }
                                catch(e: Exception) { AppLog.error("Quick recording could not start",e);sayShort("Recording could not start. The microphone may be in use by another app. The details are in the log.");Unit }
                            }
                            if(selected==Source.SYSTEM_ONLY || selected==Source.MIC_AND_SYSTEM) askCapture(start) else start()
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    while(true) {
                        if(pendingEnhancement==null && !RecorderService.isRecording && appSettings.postRecordingEnhancement && lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            try {
                                val file=withContext(Dispatchers.IO) { PostRecordingQueue(this@MainActivity).take() }
                                if(file!=null) pendingEnhancement=Recording(file,file.name,file.length(),file.lastModified(),file.extension,0)
                            } catch(e: kotlinx.coroutines.CancellationException) { throw e }
                            catch(e: Exception) { AppLog.error("Could not open saved recording enhancement",e) }
                        }
                        delay(500)
                    }
                }
                pendingEnhancement?.let { saved -> EnhancementDialog(saved) { pendingEnhancement=null } }
                val pager = rememberPagerState(pageCount = { 4 })
                // A shared file lands in the recordings tab, where it was copied.
                LaunchedEffect(sharedFiles) { if (sharedFiles.isNotEmpty()) pager.scrollToPage(1) }
                val scope = rememberCoroutineScope()
                LaunchedEffect(pager.currentPage) { AppLog.log("Main page=" + pager.currentPage) }
                Scaffold(
                    containerColor = Color.Black,
                    topBar={Row{
                        androidx.compose.material3.TextButton(onClick={exportJobsOpen=true}){Text("Export jobs / recovery")}
                        androidx.compose.material3.TextButton(onClick={if(Settings(this@MainActivity).confirmExit){exitDontAsk=false;exitConfirmOpen=true}else KeepAliveService.exit(this@MainActivity)},modifier=Modifier.semantics{contentDescription="Exit. Finishes and saves any recording, then closes the app. It asks first unless you turned that off in Settings"}){Text("Exit")}
                    }},
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = pager.currentPage == 0, onClick = { scope.launch { pager.animateScrollToPage(0) } },
                                icon = { Icon(AppIcons.Mic, contentDescription = null) },
                                label = { Text("Record") }
                            )
                            NavigationBarItem(
                                selected = pager.currentPage == 1, onClick = { scope.launch { pager.animateScrollToPage(1) } },
                                icon = { Icon(AppIcons.Folder, contentDescription = null) },
                                label = { Text("Recordings") }
                            )
                            NavigationBarItem(
                                selected = pager.currentPage == 2, onClick = { scope.launch { pager.animateScrollToPage(2) } },
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                label = { Text("Settings") }
                            )
                            NavigationBarItem(
                                selected = pager.currentPage == 3, onClick = { scope.launch { pager.animateScrollToPage(3) } },
                                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                label = { Text("Project") }
                            )
                        }
                    }
                ) { padding ->
                    HorizontalPager(state = pager, userScrollEnabled = false, modifier = Modifier.padding(padding), beyondBoundsPageCount = 0) { page ->
                        when (page) {
                            0 -> RecordScreen(
                                onCheckReady = { ensureReady() },
                                onNeedCapture = { then -> askCapture(then) }
                            )
                            1 -> FilesScreen(sharedFiles) { sharedFiles = emptyList() }
                            2 -> SettingsScreen()
                            else -> com.fathi.voicerecorder.ui.ProjectTab(pager.currentPage == 3) { scope.launch { pager.scrollToPage(0) } }
                        }
                    }
                }
            }
        }
    }
}
