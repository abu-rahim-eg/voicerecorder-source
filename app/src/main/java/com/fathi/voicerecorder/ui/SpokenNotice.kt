package com.fathi.voicerecorder.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/** A failure or a refusal he must hear, not only see. The sentence is a live region and it is announced again whenever
 * it changes, so a screen he cannot see never holds the only copy of a problem. Empty means nothing to say. */
@Composable
internal fun SpokenNotice(text: String?, modifier: Modifier = Modifier) {
    if (text.isNullOrBlank()) return
    val view = LocalView.current
    LaunchedEffect(text) { view.announceForAccessibility(text) }
    Text(text, modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
}
