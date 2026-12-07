package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fathi.voicerecorder.AutoMix
import com.fathi.voicerecorder.Settings

/** The two levels of the microphone plus system audio mix. Automatic by default; either source can be set by
 * hand instead, and that level wins over the automatic one for that source only. */
@Composable
internal fun MixLevelControls(settings: Settings) {
    var levels by remember { mutableStateOf(settings.mixLevels) }
    fun update(next: AutoMix.Settings) { next.validate(); settings.mixLevels = next; levels = next }
    Text("Automatic leveling keeps the mix from clipping when the microphone and the system audio are both loud, and brings a quiet one up. A level set by hand wins over the automatic one for that source.")
    BypassControl("Automatic leveling", levels.automatic, true) { on -> update(levels.copy(automatic = on)) }
    Text("Automatic leveling is " + (if (levels.automatic) "on" else "off") + ". Microphone level: " +
        (levels.micDb?.let { "set by hand at " + AutoMix.level(it) } ?: "automatic") +
        ". System audio level: " +
        (levels.systemDb?.let { "set by hand at " + AutoMix.level(it) } ?: "automatic") + ".")
    LevelRow("Microphone", levels.micDb) { update(levels.copy(micDb = it)) }
    LevelRow("System audio", levels.systemDb) { update(levels.copy(systemDb = it)) }
    Text("Applies to the next recording. Nothing changes silently: the recording says what the levels settled on, and when a level set by hand is overriding the automatic one.")
}

@Composable
private fun LevelRow(name: String, db: Double?, onChange: (Double?) -> Unit) {
    Column {
        BypassControl("Set the " + name.lowercase() + " level by hand", db != null, true) { on ->
            onChange(if (on) (db ?: 0.0) else null)
        }
        if (db != null) {
            Text(name + " level: " + AutoMix.level(db))
            Row {
                TextButton(onClick = { onChange((db - 3.0).coerceAtLeast(-24.0)) }) {
                    Text(name + " quieter by 3 decibels")
                }
                TextButton(onClick = { onChange((db + 3.0).coerceAtMost(24.0)) }) {
                    Text(name + " louder by 3 decibels")
                }
            }
        }
    }
}
