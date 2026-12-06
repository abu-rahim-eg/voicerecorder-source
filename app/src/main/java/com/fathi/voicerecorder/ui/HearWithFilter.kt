package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** One shared listening state for the filters window and the project screen. Not saved in the project, always starts
 * checked, never affects render or export. */
internal object HearWithFilter {
 var enabled by mutableStateOf(true)
 var bypassed by mutableStateOf(setOf<String>())
 /** Listening only: ducking rules are left out of the live player. Never affects render or export. */
 var duckBypass by mutableStateOf(false)
}

@Composable
internal fun HearWithFilterCheckbox() {
 Row(Modifier.fillMaxWidth().toggleable(value=HearWithFilter.enabled,role=Role.Checkbox,onValueChange={HearWithFilter.enabled=it})){
  Checkbox(checked=HearWithFilter.enabled,onCheckedChange=null);Text("Hear with filter effect")
 }
}
