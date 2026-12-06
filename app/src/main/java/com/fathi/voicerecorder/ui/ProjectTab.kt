package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Project tab. Selecting it opens the project full screen. The X closes the project and returns to the main screen. */
@Composable
internal fun ProjectTab(selected:Boolean,onReturnHome:()->Unit) {
    var open by remember { mutableStateOf(false) }
    var recordings by remember { mutableStateOf<List<Recording>>(emptyList()) }
    LaunchedEffect(selected) {
        if (selected) {
            recordings = try { withContext(Dispatchers.IO) { RecordingsRepo.list() } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { AppLog.error("Project tab recordings list unavailable", e); emptyList() }
            open = true
        } else open = false
    }
    Column {
        Text("Project")
        TextButton(onClick = { open = true }) { Text("Open project window") }
    }
    if (open && selected) MultitrackDialog(recordings, onDismiss = { open = false; ProjectSession.clear(); onReturnHome() })
}
