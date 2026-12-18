package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.ClockFields
import kotlinx.coroutines.delay

/** The four boxes for one end of the file: hours, minutes, seconds and the place that carries at one hundred.
 * One box per row, label beside it, no spin controls: typing is the only way to change a number.
 * Every change takes effect at once, with nothing to press and nothing to confirm. A change that is out of range is refused
 * and spoken, and the value stays where it was. Escape or Close shuts the dialog; closing without touching a box changes nothing.
 * Focus starts in Hours and tabs in reading order. */
@Composable
internal fun ClockBoxesDialog(
    name: String,
    ms: Long,
    check: (Long) -> String?,
    onApply: (Long) -> Unit,
    onClose: () -> Unit,
    announce: (String) -> Unit
) {
    val at = ClockFields.fromMilliseconds(ms)
    var hours by remember { mutableStateOf(at.hours.toString()) }
    var minutes by remember { mutableStateOf(at.minutes.toString()) }
    var seconds by remember { mutableStateOf(at.seconds.toString()) }
    var place by remember { mutableStateOf(at.place.toString()) }
    var refusal by remember { mutableStateOf("") }
    val hoursFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val isStart = name == "Start"
    fun refuse(sentence: String) { refusal = sentence + " Nothing was changed."; announce(refusal) }
    fun apply() {
        when (val parsed = ClockFields.parse(hours, minutes, seconds, place)) {
            is ClockFields.Result.Refused -> refuse(parsed.sentence)
            is ClockFields.Result.Ok -> {
                val why = check(parsed.ms)
                if (why != null) refuse(why) else { refusal = ""; if (parsed.ms != ms) onApply(parsed.ms) }
            }
        }
    }

    LaunchedEffect(Unit) { delay(80); runCatching { hoursFocus.requestFocus() } }
    AlertDialog(
        onDismissRequest = { onClose() },
        title = { Text(if (isStart) "The start of the file" else "The end of the file") },
        text = {
            Column(Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) { onClose(); true } else false
            }) {
                Text(if (isStart) "Where the file starts." else "Where the file ends.")
                Text(
                    "Four numbers: hours, minutes, seconds, and hundredths. Hundredths is its own place, from 0 to 99, so half a second is 50 there. " +
                        "Any change takes effect at once. Tab moves between the four, Escape closes."
                )
                Text(ClockFields.written(hours, minutes, seconds, place))
                BoxRow("Hours", "Hours", hours, { hours = it; apply() }, hoursFocus, focusManager)
                BoxRow("Minutes", "Minutes", minutes, { minutes = it; apply() }, null, focusManager)
                BoxRow("Seconds", "Seconds", seconds, { seconds = it; apply() }, null, focusManager)
                BoxRow("Hundredths, 0 to 99", "Hundredths", place, { place = it; apply() }, null, focusManager)
                if (refusal.isNotEmpty()) Text(refusal, modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { onClose() }) { Text("Close") } }
    )
}

/** One row: the label beside its box. The label carries the range where there is one; the box's own name is just the place. */
@Composable
private fun BoxRow(
    label: String,
    boxName: String,
    value: String,
    onChange: (String) -> Unit,
    focus: FocusRequester?,
    focusManager: androidx.compose.ui.focus.FocusManager
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.padding(end = 8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            label = { Text(boxName) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
            modifier = Modifier.weight(1f).then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
        )
    }
}
