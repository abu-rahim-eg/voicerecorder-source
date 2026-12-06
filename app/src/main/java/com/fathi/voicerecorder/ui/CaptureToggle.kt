package com.fathi.voicerecorder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CaptureToggle(label:String,checked:Boolean,enabled:Boolean,onSettings:()->Unit,onChange:(Boolean)->Unit) {
 Row(Modifier.heightIn(min=48.dp).combinedClickable(enabled=enabled,role=Role.Checkbox,onClickLabel=if(checked)"Disable "+label else "Enable "+label,onLongClickLabel="Open "+label+" settings",onClick={onChange(!checked)},onLongClick=onSettings).semantics{contentDescription=label;stateDescription=if(checked)"On" else "Off"},verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checked,onCheckedChange=null,enabled=enabled);Text(label)}
}
