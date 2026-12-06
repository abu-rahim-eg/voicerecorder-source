package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
internal fun BypassControl(label: String,checked: Boolean,enabled: Boolean=true,onChange: (Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked=checked,enabled=enabled,onCheckedChange=onChange,
            modifier=Modifier.semantics {contentDescription=label})
        Text(label)
    }
}
