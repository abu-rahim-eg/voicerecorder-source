package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.DialogProperties

/** Every dialog in this package goes through here (same name, so it wins over the material import).
 * TalkBack batch 5: the title is a heading, so it is read first; the dialog has a "Cancel" action in the actions menu
 * that runs the same close as touching outside. Layout and behaviour are unchanged. */
@Composable
internal fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.semantics { customActions = listOf(CustomAccessibilityAction("Cancel") { onDismissRequest(); true }) },
        dismissButton = dismissButton,
        title = title?.let { t -> { Box(Modifier.semantics { heading() }) { t() } } },
        text = text,
        properties = properties
    )
}
