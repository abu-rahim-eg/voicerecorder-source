package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

/** Edit clip edges: start and end as time, percent, slider and plus/minus, all linked. Nothing changes in the project until Apply.
 * English only, every control labelled. Previews are rendered with the existing clip-alone render, so they take a short wait. */
@Composable
internal fun ClipEdgesDialog(project:MultitrackProject,clipId:String,onApply:(MultitrackProject)->Unit,onHear:(MultitrackProject,String)->Unit,say:(String)->Unit,onDismiss:()->Unit) {
    var edges by remember { mutableStateOf<ClipEdges?>(null) }
    var startMs by remember { mutableStateOf(0L) }
    var endMs by remember { mutableStateOf(0L) }
    var startPct by remember { mutableStateOf("") }
    var endPct by remember { mutableStateOf("") }
    var stepMs by remember { mutableStateOf(10L) }
    fun show(e: ClipEdges) {
        edges = e
        startMs = Math.round(e.start * 1000.0 / e.rate); endMs = Math.round(e.end * 1000.0 / e.rate)
        startPct = String.format(java.util.Locale.US, "%.2f", e.startPercent); endPct = String.format(java.util.Locale.US, "%.2f", e.endPercent)
    }
    LaunchedEffect(clipId) { try { show(ClipEdges.of(project, clipId)) } catch (x: Exception) { say(x.message ?: "Clip not found") ; onDismiss() } }
    val e = edges
    fun change(done: Boolean = true, f: (ClipEdges) -> ClipEdges) { val cur = edges ?: return; try { val n = f(cur); show(n); if (done) say(n.describe()) } catch (x: Exception) { say(x.message ?: "Refused") } }
    fun step(): Long = TrimPlan.msToFrames(stepMs, project.rate)
    fun withStep(f: (ClipEdges, Long) -> ClipEdges) { try { val s = step(); require(s > 0) { "Step must be above zero" }; change { f(it, s) } } catch (x: Exception) { say(x.message ?: "Type a step longer than nothing") } }
    fun hear(fromStart: Boolean?) {
        val cur = edges ?: return
        val named = SpokenRefs.clip(project, clipId)
        try {
            onHear(if (fromStart == null) ClipEdges.wholePreviewProject(project, clipId, cur) else ClipEdges.previewProject(project, clipId, cur, fromStart),
                if (fromStart == null) "kept part of " + named else if (fromStart) "first 3 seconds of the kept part of " + named else "last 3 seconds of the kept part of " + named)
        } catch (x: Exception) { say(x.message ?: "Cannot preview") }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit clip edges") },
        confirmButton = { TextButton(enabled = e != null && e.changed, onClick = { val cur = edges; if (cur != null) try { onApply(ClipEdges.apply(project, clipId, cur)); say("Edges applied. " + cur.describe()); onDismiss() } catch (x: Exception) { say(x.message ?: "Cannot apply") } }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                if (e == null) { Text("Loading") } else {
                    Text(SpokenRefs.clip(project, clipId) + ", length " + com.fathi.voicerecorder.SpokenTime.position(e.length, e.rate) + ". Times are measured inside the clip, from its own start. Percent is of the whole clip length. Start, end, percent and sliders always follow each other. Nothing changes until Apply. Apply keeps the kept part where it is on the timeline. Clips with fades must have their fades cleared first.")
                    Text(e.describe())
                    HundredthsField("Plus and minus step", stepMs, { v -> if (v < 10L) "The shortest step is one hundredth." else null }, { stepMs = it }, say)
                    Text("Start")
                    HundredthsField("Start time inside the clip", startMs, { v -> when { v < 0L -> "A start cannot be negative."; v >= e.end * 1000 / e.rate -> "The start must come before the end, " + SpokenTime.position(e.end, e.rate) + "."; else -> null } }, { startMs = it }, say)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { change { c -> c.withStart(TrimPlan.msToFrames(startMs, c.rate)) } }) { Text("Set start time") }
                        TextButton(onClick = { withStep { c, s -> c.stepStart(-s) } }, modifier = Modifier.semantics { contentDescription = "Start earlier by the step" }) { Text("Start minus") }
                        TextButton(onClick = { withStep { c, s -> c.stepStart(s) } }, modifier = Modifier.semantics { contentDescription = "Start later by the step" }) { Text("Start plus") }
                    }
                    if (e.end > 1) Slider(modifier = Modifier.semantics { contentDescription = "Start position slider"; stateDescription = SpokenTime.position(e.start, e.rate) }.valueActions("Start position", e.start.toDouble(), com.fathi.voicerecorder.ValueSpec(0.0, maxOf(1L, e.end - 1).toDouble(), 100.0, 1000.0, 0.0, false) { SpokenTime.milliseconds(it.toLong()) }) { s -> change(false) { c -> c.copy(start = Math.round(s).coerceIn(0L, c.end - 1)) } }, value = e.start.toFloat().coerceIn(0f, (e.end - 1).toFloat()), onValueChange = { v -> change(false) { c -> c.copy(start = Math.round(v.toDouble()).coerceIn(0L, c.end - 1)) } }, onValueChangeFinished = { edges?.let { say(it.describe()) } }, valueRange = 0f..(e.end - 1).toFloat())
                    OutlinedTextField(value = startPct, onValueChange = { startPct = it }, singleLine = true, label = { Text("Percent trimmed from the start, for example 10") })
                    TextButton(onClick = { change { c -> c.withStartPercent(requireNotNull(startPct.trim().toDoubleOrNull()) { "Type a number for the start percent" }) } }) { Text("Set start percent") }
                    Text("End")
                    HundredthsField("End time inside the clip", endMs, { v -> when { v <= e.start * 1000 / e.rate -> "The end must come after the start, " + SpokenTime.position(e.start, e.rate) + "."; v > e.length * 1000 / e.rate -> "The clip is only " + SpokenTime.position(e.length, e.rate) + " long."; else -> null } }, { endMs = it }, say)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { change { c -> c.withEnd(TrimPlan.msToFrames(endMs, c.rate)) } }) { Text("Set end time") }
                        TextButton(onClick = { withStep { c, s -> c.stepEnd(-s) } }, modifier = Modifier.semantics { contentDescription = "End earlier by the step" }) { Text("End minus") }
                        TextButton(onClick = { withStep { c, s -> c.stepEnd(s) } }, modifier = Modifier.semantics { contentDescription = "End later by the step" }) { Text("End plus") }
                    }
                    if (e.length > e.start + 1) Slider(modifier = Modifier.semantics { contentDescription = "End position slider"; stateDescription = SpokenTime.position(e.end, e.rate) }.valueActions("End position", e.end.toDouble(), com.fathi.voicerecorder.ValueSpec((e.start + 1).toDouble(), e.length.toDouble(), 100.0, 1000.0, null, false) { SpokenTime.milliseconds(it.toLong()) }) { s -> change(false) { c -> c.copy(end = Math.round(s).coerceIn(c.start + 1, c.length)) } }, value = e.end.toFloat().coerceIn((e.start + 1).toFloat(), e.length.toFloat()), onValueChange = { v -> change(false) { c -> c.copy(end = Math.round(v.toDouble()).coerceIn(c.start + 1, c.length)) } }, onValueChangeFinished = { edges?.let { say(it.describe()) } }, valueRange = (e.start + 1).toFloat()..e.length.toFloat())
                    OutlinedTextField(value = endPct, onValueChange = { endPct = it }, singleLine = true, label = { Text("Percent trimmed from the end, for example 10") })
                    TextButton(onClick = { change { c -> c.withEndPercent(requireNotNull(endPct.trim().toDoubleOrNull()) { "Type a number for the end percent" }) } }) { Text("Set end percent") }
                    Text("Listen. These render the clip first, so there is a short wait. The result appears in the player below.")
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { hear(true) }) { Text("Preview start, 3 seconds") }
                        TextButton(onClick = { hear(false) }) { Text("Preview end, last 3 seconds") }
                        TextButton(onClick = { hear(null) }) { Text("Hear whole kept part") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { show(ClipEdges.of(project, clipId)); say("Edges reset. Whole clip kept") }) { Text("Reset to whole clip") }
                        TextButton(onClick = { say(e.describe()) }) { Text("Spoken report") }
                    }
                }
            }
        })
}
