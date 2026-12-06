package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fathi.voicerecorder.MultitrackCommands
import com.fathi.voicerecorder.MultitrackCommands.Cmd

/** Menu bar, toolbar and quick bar. They show only on the multi-track screen. Every button is labelled for TalkBack. */
@Composable
internal fun MultitrackMenuBar(onRun:(Cmd)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        for ((title, items) in MultitrackCommands.MENUS) {
            var open by remember { mutableStateOf(false) }
            Column {
                TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = title + " menu" }) { Text(title) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for (c in items) DropdownMenuItem(text = { Text(c.label) }, onClick = { open = false; onRun(c) }, modifier = Modifier.semantics { contentDescription = c.label + ". " + c.help })
                }
            }
        }
    }
}

@Composable
internal fun MultitrackToolbar(onRun:(Cmd)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        for (c in MultitrackCommands.TOOLBAR) TextButton(onClick = { onRun(c) }, modifier = Modifier.semantics { contentDescription = "Toolbar: " + c.label + ". " + c.help }) { Text(c.label) }
    }
}

@Composable
internal fun MultitrackQuickBar(onRun:(Cmd)->Unit) {
    val context = LocalContext.current
    val bar = remember { MultitrackCommands.quickBar(context) }
    val items = bar.items()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        if (items.isEmpty()) Text("Quick bar is empty. Add buttons in Settings, Quick bar.")
        for (c in items) FilledTonalButton(onClick = { onRun(c) }, modifier = Modifier.semantics { contentDescription = "Quick bar: " + c.label + ". " + c.help }) { Text(c.label) }
    }
}

/** Settings, Quick bar: add, remove, move, reset. */
@Composable
internal fun QuickBarSettingsSection() {
    val context = LocalContext.current
    val bar = remember { MultitrackCommands.quickBar(context) }
    var rev by remember { mutableStateOf(0) }
    Column {
        rev.let {}
        Text("The quick bar is the row of buttons at the bottom of the multi-track screen. Default: Play, Stop, Status, Undo, Render.")
        val items = bar.items()
        if (items.isEmpty()) Text("The bar is empty.")
        items.forEachIndexed { i, c ->
            Text((i + 1).toString() + " of " + items.size + ": " + c.label)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(enabled = i > 0, onClick = { bar.move(c, -1); rev++ }, modifier = Modifier.semantics { contentDescription = "Move " + c.label + " earlier" }) { Text("Move earlier") }
                TextButton(enabled = i < items.size - 1, onClick = { bar.move(c, 1); rev++ }, modifier = Modifier.semantics { contentDescription = "Move " + c.label + " later" }) { Text("Move later") }
                TextButton(onClick = { bar.remove(c); rev++ }, modifier = Modifier.semantics { contentDescription = "Remove " + c.label + " from the quick bar" }) { Text("Remove") }
            }
        }
        Text("Add a button:")
        for (c in bar.available()) TextButton(onClick = { bar.add(c); rev++ }, modifier = Modifier.semantics { contentDescription = "Add " + c.label + " to the quick bar" }) { Text(c.label) }
        TextButton(enabled = !bar.isDefault(), onClick = { bar.reset(); rev++ }) { Text("Reset the quick bar to default") }
    }
}
