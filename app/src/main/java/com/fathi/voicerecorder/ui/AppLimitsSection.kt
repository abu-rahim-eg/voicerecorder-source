package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.AppLimits

/** Limits and lengths. Each shows its default and can be reset on its own, or all at once. */
@Composable
internal fun AppLimitsSection() {
    val ctx = LocalContext.current
    val store = remember { AppLimits.store(ctx).also { AppLimits.use(it) } }
    var values by remember { mutableStateOf(store.all()) }
    Column {
        Text("These limits and lengths have default values and each can be reset. Changes apply the next time the work starts.")
        for (key in AppLimits.Key.values()) {
            EffectValueControl(key.label, values.getValue(key), key.min..key.max, key.unit, true) { store.set(key, it); values = store.all() }
            Text(key.help + " Default: " + key.default + unitWords(key.unit) + ".")
            if (!store.isDefault(key)) TextButton(onClick = { store.reset(key); values = store.all() }) { Text("Reset " + key.label + " to default") }
        }
        TextButton(onClick = { store.resetAll(); values = store.all() }) { Text("Reset all limits to defaults") }
    }
}
