package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fathi.voicerecorder.WebrtcControls
@Composable
internal fun WebrtcPolicyControls(value:Int,enabled:Boolean=true,onChange:(Int)->Unit) {
 Column {Text("Suppression policy");for((index,label) in WebrtcControls.policies.withIndex())Row {RadioButton(selected=value==index,onClick={onChange(index)},enabled=enabled,modifier=Modifier.semantics{contentDescription="Suppression policy "+label});Text(label)}}
}
