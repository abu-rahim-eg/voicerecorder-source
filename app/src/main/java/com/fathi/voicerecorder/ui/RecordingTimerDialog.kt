package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.RecordingLimit
import com.fathi.voicerecorder.RecordingTimer

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordingTimerDialog(previous: RecordingTimer?,say: (String) -> Unit,onDismiss: () -> Unit,onStart: (RecordingTimer?) -> Unit) {
    var chooseRetention by remember { mutableStateOf(previous!=null) }
    var duration by remember { mutableStateOf<Long?>(null) }
    var basis by remember { mutableStateOf<RecordingTimer.Basis?>(null) }
    var lengthMs by remember { mutableStateOf(0L) }
    AlertDialog(onDismissRequest=onDismiss,title={ Text("Recording timer") },text={
        Column(Modifier.fillMaxWidth().heightIn(max=440.dp).verticalScroll(rememberScrollState())) {
            if(chooseRetention) {
                Text("Keep the previous timer value or reset to zero?")
                TextButton(onClick={ duration=previous?.durationMs;basis=previous?.basis;chooseRetention=false }) { Text("Keep previous value") }
                TextButton(onClick={ duration=null;basis=null;chooseRetention=false }) { Text("Reset to zero") }
            } else {
                Text("Choose a duration and how pauses count. No clock basis is selected automatically.")
                FlowRow {
                    for(minutes in RecordingLimit.minuteChoices) TextButton(onClick={ lengthMs=minutes*60000L;duration=lengthMs }) { Text(minutes.toString()+" min") }
                }
                HundredthsField("Recording length, or choose a minute above",lengthMs,
                    { v -> when { v <= 0L -> "A timer needs a length. Choose a minute above or type one here."; v > 24L*3_600_000L -> "The longest timer is 24 hours."; else -> null } },
                    { lengthMs=it;duration=if(it>0L)it else null },say)
                Text("Selected duration: "+(duration?.let { com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(it) } ?: "none"))
                TextButton(onClick={ basis=RecordingTimer.Basis.ACTIVE }) { Text((if(basis==RecordingTimer.Basis.ACTIVE) "Selected: " else "")+"Recording time, pauses do not count") }
                TextButton(onClick={ basis=RecordingTimer.Basis.WALL }) { Text((if(basis==RecordingTimer.Basis.WALL) "Selected: " else "")+"Elapsed time, pauses count") }
                Text("Timer finishes and saves the current recording. Storage, power and Android restrictions still apply. Stop timing is best-effort and may overshoot while audio reads are blocked.")
            }
        }
    },confirmButton={ TextButton(enabled=!chooseRetention && duration!=null && basis!=null,onClick={ onStart(RecordingTimer(duration!!,basis!!)) }) { Text("Start with timer") } },dismissButton={
        Row { TextButton(onClick={ onStart(null) }) { Text("Record without timer") };TextButton(onClick=onDismiss) { Text("Cancel") } }
    })
}
