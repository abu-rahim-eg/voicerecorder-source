package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.fathi.voicerecorder.LiveMixSettings

/** Live mixer settings page. Each setting shows its default and can be reset on its own, or all at once. */
@Composable
internal fun LiveMixerSettingsSection() {
    val ctx = LocalContext.current
    val store = remember { LiveMixSettings.store(ctx) }
    var values by remember { mutableStateOf(store.all()) }
    Column {
        Text("Live mixer settings change how the project plays while you edit. Every setting has a default value and can be reset.")
        for (key in LiveMixSettings.Key.values()) {
            val v = values.getValue(key)
            when (key) {
                LiveMixSettings.Key.AUTO_RESUME -> Row(Modifier.fillMaxWidth().toggleable(value = v == 1, role = Role.Checkbox, onValueChange = { store.set(key, if (it) 1 else 0); values = store.all() })) {
                    Checkbox(checked = v == 1, onCheckedChange = null); Text(key.label)
                }
                LiveMixSettings.Key.WAIT_MODE -> Row(Modifier.fillMaxWidth().toggleable(value = v == 1, role = Role.Checkbox, onValueChange = { store.set(key, if (it) 1 else 0); values = store.all() })) {
                    Checkbox(checked = v == 1, onCheckedChange = null); Text("Play the unfiltered sound while filters are not ready. Off means wait and say so.")
                }
                else -> EffectValueControl(key.label, v, key.min..key.max, key.unit, true) { store.set(key, it); values = store.all() }
            }
            Text(key.help + " Default: " + key.default + key.unit + ".")
            if (!store.isDefault(key)) TextButton(onClick = { store.reset(key); values = store.all() }) { Text("Reset " + key.label + " to default") }
        }
        TextButton(onClick = { store.resetAll(); values = store.all() }) { Text("Reset all live mixer settings to defaults") }
    }
}
