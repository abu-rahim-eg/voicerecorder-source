package com.fathi.voicerecorder.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.fathi.voicerecorder.ValueSpec

/** Accessibility actions for any value control or slider: Increase, Decrease, Large increase, Large decrease,
 * Set exact value, Reset to default (when there is one) and Read value. Each change is spoken. Nothing here changes how touch works.
 * onExact replaces the built-in typed-value window when the control already has its own. */
@Composable
internal fun Modifier.valueActions(label: String, value: Double, spec: ValueSpec, enabled: Boolean = true, onExact: (() -> Unit)? = null, extra: List<CustomAccessibilityAction> = emptyList(), onSet: (Double) -> Unit): Modifier {
    val view = LocalView.current
    var asking by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(value)
    fun apply(v: Double) { onSet(v); view.announceForAccessibility(label + " " + spec.format(v)) }
    val actions = buildList {
        add(CustomAccessibilityAction("Read value of " + label) { view.announceForAccessibility(label + " " + spec.format(current)); true })
        if (enabled) {
            add(CustomAccessibilityAction("Increase " + label) { apply(spec.move(current, 1, false)); true })
            add(CustomAccessibilityAction("Decrease " + label) { apply(spec.move(current, -1, false)); true })
            add(CustomAccessibilityAction("Large increase " + label) { apply(spec.move(current, 1, true)); true })
            add(CustomAccessibilityAction("Large decrease " + label) { apply(spec.move(current, -1, true)); true })
            add(CustomAccessibilityAction("Set exact value of " + label) { if (onExact != null) onExact() else { text = spec.format(current).filter { it.isDigit() || it == '.' || it == '-' }; error = false; asking = true }; true })
            if (spec.reset() != null) add(CustomAccessibilityAction("Reset " + label + " to default") { apply(spec.reset()!!); true })
        }
    }
    if (asking) AlertDialog(onDismissRequest = { asking = false }, title = { Text(label) }, text = {
        androidx.compose.foundation.layout.Column {
            OutlinedTextField(value = text, onValueChange = { text = it; error = false }, singleLine = true, isError = error,
                label = { Text(spec.format(spec.min) + " to " + spec.format(spec.max)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
            if (error) Text("Type a number inside the shown range.", modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = { TextButton(onClick = { val v = spec.parse(text); if (v == null) error = true else { apply(v); asking = false } }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } })
    return this.semantics { customActions = actions + extra }
}
