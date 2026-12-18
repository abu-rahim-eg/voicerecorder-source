package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import com.fathi.voicerecorder.PitchSteps

/** Pitch: quarter-semitone steps (0.25), minus 12 to plus 12. Slider swipe 0.25, buttons 0.25 (hold repeats), typed value. TalkBack "plus 1.25 semitones". */
@Composable
internal fun PitchQuarterControl(quarters: Int, enabled: Boolean, onChange: (Int) -> Unit) = QuarterControl(
    "Pitch", quarters, PitchSteps.MIN, PitchSteps.MAX, 1, "0.25 semitones", "-12 to 12 semitones, steps of 0.25",
    "Enter a number from -12 to 12 in steps of 0.25, for example 1.25.", PitchSteps::spoken, PitchSteps::plain, PitchSteps::parse, enabled, onChange
)

@Composable
private fun QuarterControl(
    label: String, quarters: Int, min: Int, max: Int, swipe: Int, stepName: String, rangeText: String, errorText: String,
    spoken: (Int) -> String, plain: (Int) -> String, parse: (String) -> Int?, enabled: Boolean, onChange: (Int) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val text = spoken(quarters)
    Column {
        Text(label + ": " + text + ", buttons change by " + stepName)
        Slider(
            value = quarters.toFloat(), onValueChange = { onChange((min + Math.round((it - min) / swipe) * swipe).coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(), steps = (max - min) / swipe - 1, enabled = enabled,
            modifier = Modifier.sliderA11y(label, text).valueActions(label, quarters.toDouble(), com.fathi.voicerecorder.ValueSpec(min.toDouble(), max.toDouble(), 1.0, swipe.toDouble(), if (0 in min..max) 0.0 else null, false) { spoken(Math.round(it).toInt()) }, enabled, onExact = { input = plain(quarters); error = false; editing = true }) { onChange(Math.round(it).toInt().coerceIn(min, max)) }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            EffectStepButton("-", "Decrease " + label.lowercase() + " by " + stepName, enabled && quarters > min) { onChange((quarters - 1).coerceIn(min, max)) }
            TextButton(enabled = enabled, modifier = Modifier.semantics { contentDescription = "Enter " + label.lowercase() },
                onClick = { input = plain(quarters); error = false; editing = true }) { Text("Enter value") }
            EffectStepButton("+", "Increase " + label.lowercase() + " by " + stepName, enabled && quarters < max) { onChange((quarters + 1).coerceIn(min, max)) }
        }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text(label) }, text = {
        Column {
            OutlinedTextField(value = input, onValueChange = { input = it; error = false }, singleLine = true, isError = error,
                label = { Text(rangeText) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
            if (error) Text(errorText, modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = { TextButton(onClick = {
        val q = parse(input)
        if (q == null) error = true else { onChange(q); editing = false }
    }) { Text("Apply") } }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
}
