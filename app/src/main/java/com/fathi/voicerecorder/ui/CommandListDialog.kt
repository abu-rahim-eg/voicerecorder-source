package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

/** Find any command by typing a few words, then run it. Works from the screen reader with no menu walking. */
@Composable
internal fun CommandListDialog(hub: MultitrackCommands.Hub, say: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val hits = remember(query) { CommandSearch.search(query, setOf(MultitrackCommands.Cmd.FIND_COMMAND)) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Find a command") }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Type words, for example split or loop or filters") })
            Text(if (query.isBlank()) hits.size.toString() + " commands, in alphabetical order" else hits.size.toString() + (if (hits.size == 1) " command found" else " commands found"))
            for (h in hits) {
                TextButton(onClick = {
                    onDismiss()
                    if (!hub.run(h.command)) say(h.command.label + " is not available now")
                }, modifier = Modifier.semantics { contentDescription = h.command.label + ", in the " + h.menu + " menu. " + h.command.help + (if (hub.has(h.command)) "" else ". Not available now") }) {
                    Text(h.command.label + ", " + h.menu + " menu")
                }
            }
        }
    })
}
