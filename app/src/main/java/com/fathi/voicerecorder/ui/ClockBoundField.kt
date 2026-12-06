package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.ClockFields

/** One end of the preview, typed in the four parts he asked for and spoken in the same four parts.
 * The field in the transport row is one stop and one line: four numbers, hours first, and the whole four-part time is spoken as it is.
 * The Boxes button opens the four labelled boxes for the same value, for when he wants to change one part only.
 * Typing the fourth part applies it at once; there is no apply button. A part outside its range, or an end on the wrong side of the
 * start, is refused with a sentence and nothing moves. */
@Composable
internal fun ClockBoundField(
    name: String,
    ms: Long,
    check: (Long) -> String?,
    onCommit: (Long) -> Unit,
    announce: (String) -> Unit,
    onOpenBoxes: () -> Unit,
    boxesFocus: FocusRequester,
    modifier: Modifier = Modifier
) {
    fun fourParts(value: Long): String = ClockFields.written(value)
    var typed by remember { mutableStateOf(fourParts(ms)) }
    var refusal by remember { mutableStateOf("") }
    val spoken = ClockFields.speak(ms)
    // A change from anywhere else, such as a different file length, is shown here.
    LaunchedEffect(ms) {
        val parsed = ClockFields.parseTyped(typed)
        if (parsed !is ClockFields.Result.Ok || parsed.ms != ms) { typed = fourParts(ms); refusal = "" }
    }
    Column(modifier.padding(4.dp)) {
        OutlinedTextField(
            value = typed,
            onValueChange = { next ->
                typed = next
                val parsed = ClockFields.parseTyped(next) ?: return@OutlinedTextField
                when (parsed) {
                    is ClockFields.Result.Refused -> { refusal = parsed.sentence; announce(parsed.sentence) }
                    is ClockFields.Result.Ok -> {
                        val why = check(parsed.ms)
                        if (why != null) { refusal = why; announce(why) }
                        else {
                            refusal = ""
                            if (parsed.ms != ms) { onCommit(parsed.ms); announce(name + ", " + ClockFields.speak(parsed.ms)) }
                        }
                    }
                }
            },
            singleLine = true,
            isError = refusal.isNotEmpty(),
            label = { Text(name) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth()
        )
        Text(name + ": " + spoken, style = MaterialTheme.typography.labelSmall)
        TextButton(onClick = onOpenBoxes, modifier = Modifier.focusRequester(boxesFocus).semantics { contentDescription = name + ", open the four boxes for hours, minutes, seconds and " + ClockFields.PLACE_WORD }) { Text("Boxes") }
        Text("Four numbers: hours, minutes, seconds, then " + ClockFields.PLACE_WORD + ".", style = MaterialTheme.typography.labelSmall)
        if (refusal.isNotEmpty()) Text(refusal, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    }
}
