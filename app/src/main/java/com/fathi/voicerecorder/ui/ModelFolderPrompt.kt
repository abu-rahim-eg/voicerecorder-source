package com.fathi.voicerecorder.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/** Says plainly which large model is missing, where the folder should be, and offers the two ways out:
 * choose the folder, or download that model again. */
@Composable
internal fun ModelFolderPrompt(missing: List<ModelReadiness.Item>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var remaining by remember { mutableStateOf(missing) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun say(text: String) { message = text; view.announceForAccessibility(text) }
    fun recheck() {
        scope.launch {
            busy = true
            val left = withContext(Dispatchers.IO) { runCatching { ModelReadiness.missing(context) }.getOrDefault(remaining) }
            remaining = left
            busy = false
            if (left.isEmpty()) { say("Every model is in place now"); onDismiss() }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            runCatching { ModelFolder.choose(context, tree) }
                .onSuccess { say("Models folder saved as " + ModelFolder.describe(context)); recheck() }
                .onFailure { say(it.message ?: "That folder could not be used. Choose another one.") }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Models folder") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("The large models are kept in a folder you choose, so they stay if the app is deleted. Right now the models folder is " + ModelFolder.describe(context) + ".")
                TextButton(enabled = !busy, onClick = { picker.launch(null) }) { Text("Choose the models folder") }
                message?.let { Text(it, modifier = Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
                remaining.forEach { item ->
                    HorizontalDivider()
                    Text(ModelReadiness.describe(context, item))
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { downloadOne(context, item) }
                                say(item.spoken + " is in place now")
                                recheck()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                say(e.message ?: "The download did not finish. Try again when the connection is back.")
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text("Download " + item.spoken + " again") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun downloadOne(context: Context, item: ModelReadiness.Item) {
    when (item.key) {
        "deepfilter" -> DeepFilterModel.download()
        "fullsubnet" -> FullSubNetModelStore.downloadBytes(context)
        "room" -> RoomModelFolder.load(context, true, false, true) { false }
        else -> error("Unknown model " + item.key)
    }
}
