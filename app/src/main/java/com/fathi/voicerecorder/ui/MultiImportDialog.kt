package com.fathi.voicerecorder.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/**
 * Several files at once, each one kept in its own format. Nothing is converted, renamed or overwritten:
 * a name already in use gets the next number, and every file that could not be copied is named with its reason.
 */
@Composable
internal fun MultiImportDialog(uris: List<Uri>, onDismiss: () -> Unit, onImported: () -> Unit) {
 val context = LocalContext.current
 val scope = rememberCoroutineScope()
 val view = LocalView.current
 var names by remember(uris) { mutableStateOf<List<String>>(emptyList()) }
 var busy by remember(uris) { mutableStateOf(false) }
 var line by remember(uris) { mutableStateOf<String?>(null) }
 var copied by remember(uris) { mutableStateOf(listOf<String>()) }
 var failed by remember(uris) { mutableStateOf(listOf<String>()) }
 var job by remember(uris) { mutableStateOf<Job?>(null) }
 DisposableEffect(Unit) { onDispose { job?.cancel() } }
 LaunchedEffect(uris) {
  names = withContext(Dispatchers.IO) { uris.map { uri -> displayName(context, uri) } }
 }
 fun start() {
  if (busy) return
  busy = true; copied = emptyList(); failed = emptyList()
  line = "Copying " + uris.size + " files. Each one keeps its own format."
  view.announceForAccessibility(line!!)
  val task = scope.launch {
   try {
    val root = RecorderService.recordingsDir()
    for ((index, uri) in uris.withIndex()) {
     ensureActive()
     val shown = names.getOrNull(index).orEmpty().ifBlank { "file " + (index + 1) }
     line = "Copying " + (index + 1) + " of " + uris.size + ": " + shown
     view.announceForAccessibility(line!!)
     try {
      val saved = withContext(Dispatchers.IO) {
       val c = currentCoroutineContext()
       val safe = safeName(shown, index)
       AudioImport.copy(root, safe, AudioImport.Choice.NUMBERED, null, { !c.isActive }) {
        requireNotNull(context.contentResolver.openInputStream(uri)) { "this file could not be opened" }
       }
      }
      copied = copied + saved.name
     } catch (e: CancellationException) { throw e }
     catch (e: Exception) { failed = failed + shown + ": " + (e.message ?: e.javaClass.simpleName) }
    }
    val summary = "Copied " + copied.size + " of " + uris.size + " files into the recordings folder." +
     (if (failed.isEmpty()) "" else " Not copied: " + failed.joinToString("; "))
    line = summary
    view.announceForAccessibility(summary)
    onImported()
   } catch (e: CancellationException) {
    val stopped = "Stopped. " + copied.size + " files were copied and stay in the library; nothing was removed."
    line = stopped; view.announceForAccessibility(stopped)
   } finally { busy = false }
  }
  job = task
 }
 AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("Copy several files into recordings") }, text = {
  Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
   Text(uris.size.toString() + " files chosen. Sources stay read-only and are not deleted or changed. No conversion is applied, so each file keeps its own format and rate. A name already in use gets the next number instead of replacing anything.")
   if (names.isNotEmpty() && !busy && copied.isEmpty() && failed.isEmpty()) {
    names.forEachIndexed { index, name -> Text((index + 1).toString() + ". " + name.ifBlank { "unnamed file " + (index + 1) }) }
   }
   line?.let { Text(it) }
   if (copied.isNotEmpty()) Text("Copied: " + copied.joinToString(", "))
   failed.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
   if (busy) TextButton(onClick = { job?.cancel() }) { Text("Stop after this file") }
  }
 }, confirmButton = {
  if (busy) TextButton(enabled = false, onClick = {}) { Text("Copying") }
  else TextButton(onClick = { start() }) { Text("Copy " + uris.size + " files") }
 }, dismissButton = { TextButton(onClick = { if (!busy) onDismiss() }) { Text("Close") } })
}

/** The file name the provider reports, without any path, or an empty string when it reports none. */
internal fun displayName(context: android.content.Context, uri: Uri): String {
 val fromProvider = try {
  context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
   if (cursor.moveToFirst()) cursor.getString(0) else null
  }
 } catch (e: Exception) { AppLog.error("Import filename query failed", e); null }
 val raw = fromProvider ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
 return raw.substringAfterLast('/').trim()
}

/**
 * A name the library accepts. A file with no usable name or an extension the library does not hold is refused
 * here with words that say what to do, instead of failing later with a storage error.
 */
internal fun safeName(shown: String, index: Int): String {
 val cleaned = shown.substringAfterLast('/').trim()
 if (cleaned.isNotEmpty() && AudioImport.accepts(cleaned)) return cleaned
 if (cleaned.isNotEmpty()) throw IllegalArgumentException("its format is not one the library holds. Choose a FLAC, MP3, WAV, M4A, AMR, OGG, AAC or OPUS file")
 throw IllegalArgumentException("its name could not be read, so its format is unknown. Choose the file again, or copy it into the recordings folder yourself")
}
