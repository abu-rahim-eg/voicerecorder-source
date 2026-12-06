package com.fathi.voicerecorder.ui
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File

internal fun spokenTime(frame: Long, rate: Int): String {
    val ms = (frame * 1000 + rate / 2) / rate
    return (ms / 3600000).toString() + " hours " + (ms / 60000 % 60) + " minutes " + (ms / 1000 % 60) + " seconds " + (ms % 1000) + " milliseconds"
}

/**
 * Trim the start and end of one file. Two time boxes (start and end of the kept part, h:mm:ss.mmm) and two millisecond
 * fields describe the same two positions and always agree. Writes a new copy, the original is not changed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileTrimPanel(file: File) {
    val context = androidx.compose.ui.platform.LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    var plan by remember(file) { mutableStateOf<TrimPlan?>(null) }
    val history = remember(file) { mutableStateListOf<TrimPlan>() }
    var stepStart by remember(file) { mutableStateOf(10) }; var stepEnd by remember(file) { mutableStateOf(10) }
    var loop by remember(file) { mutableStateOf(false) }
    var silenceDb by remember(file) { mutableStateOf(SilenceTrim.DEFAULT_DB) }
    var mode by remember(file) { mutableStateOf(0) } // 0 stopped, 1 boundary, 2 kept, 3 deleted
    var busy by remember(file) { mutableStateOf(false) }; var progress by remember(file) { mutableStateOf(0f) }
    var message by remember(file) { mutableStateOf<String?>(null) }
    var job by remember(file) { mutableStateOf<Job?>(null) }; var playJob by remember(file) { mutableStateOf<Job?>(null) }
    var format by remember(file) { mutableStateOf(TempoPitchFormat.forSource(file)) }
    var dialog by remember(file) { mutableStateOf<Pair<Boolean, Boolean>?>(null) } // (isStart, isPlus)
    val gen = remember(file) { intArrayOf(0) }
    val decoded = remember(file) { arrayOfNulls<PrivateAudioEditing.Session>(1) }
    val latestJob = rememberUpdatedState(job); val latestPlay = rememberUpdatedState(playJob)
    val loopNow = rememberUpdatedState(loop); val planNow = rememberUpdatedState(plan)
    DisposableEffect(file) { onDispose { latestJob.value?.cancel(); latestPlay.value?.cancel(); synchronized(decoded) { decoded[0]?.close(); decoded[0] = null } } }
    fun say(t: String) { message = t; view.announceForAccessibility(t) }
    fun inputFor(stop: () -> Boolean): File {
        if (runCatching { TempoPitchWavReader(file).close() }.isSuccess) return file
        synchronized(decoded) { decoded[0]?.let { return it.input }; val s = PrivateAudioEditing.open(file, context.cacheDir, stop); decoded[0] = s; return s.input }
    }
    LaunchedEffect(file) {
        try { plan = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); FileTrim.planFor(inputFor { !c.isActive }) } }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { say(e.message ?: "Could not open this file"); AppLog.error("Trim open failed", e) }
    }
    fun stopPlay() { playJob?.cancel(CancellationException("stop")); mode = 0 }
    fun playPcm(newMode: Int, announce: String, build: (File) -> List<TempoPitchJob.Pcm>) {
        playJob?.cancel(CancellationException("restart")); val my = ++gen[0]; mode = newMode; message = null
        playJob = scope.launch { try {
            val parts = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); build(inputFor { !c.isActive }) }
            if (parts.all { it.samples.isEmpty() }) { say("Nothing to play there"); return@launch }
            say(announce)
            withContext(Dispatchers.IO) { val c = currentCoroutineContext()
                do { for (p in parts) if (p.samples.isNotEmpty()) TempoPitchPreview.play(p) { !c.isActive } } while (newMode == 1 && loopNow.value && c.isActive) }
        } catch (e: CancellationException) { if (e.message == "stop") view.announceForAccessibility("Stopped"); throw e }
        catch (e: Throwable) { say(e.message ?: "Playback failed"); AppLog.error("Trim playback failed", e) }
        finally { if (my == gen[0]) mode = 0 } }
    }
    fun playBoundary() {
        val p = planNow.value ?: return; val side = p.last ?: TrimPlan.Side.START
        val range = p.loopRange() ?: (p.startFrame until minOf(p.endFrame, p.startFrame + TrimPlan.msToFrames(TrimPlan.LOOP_MS.toLong(), p.rate)))
        playPcm(1, "Playing 3 seconds around the " + (if (side == TrimPlan.Side.START) "start" else "end") + " edge" + (if (loopNow.value) ", looping" else "")) { listOf(FileTrim.readRange(it, range)) }
    }
    fun playKept() { val p = planNow.value ?: return; playPcm(2, "Playing the kept part, up to 60 seconds") { listOf(FileTrim.readRange(it, p.keptRange, 60L * p.rate)) } }
    fun playDeleted() {
        val p = planNow.value ?: return
        if (p.isUntouched) { say("Nothing is cut yet"); return }
        val five = 5L * p.rate
        playPcm(3, "Playing what was removed, up to 5 seconds from each end") { w ->
            listOf(FileTrim.readRange(w, maxOf(0L, p.startFrame - five) until p.startFrame), FileTrim.readRange(w, p.endFrame until minOf(p.totalFrames, p.endFrame + five))) }
    }
    fun change(new: TrimPlan, record: Boolean, announce: Boolean = true) {
        val old = planNow.value
        if (record && old != null && old != new) history.add(old)
        plan = new
        if (announce) view.announceForAccessibility("Start " + spokenTime(new.startFrame, new.rate) + ". End " + spokenTime(new.endFrame, new.rate) + ". Kept " + new.keptMs + " milliseconds")
        if (mode == 1 && loopNow.value) playBoundary()
    }
    fun step(isStart: Boolean, plus: Boolean, ms: Int) { val p = planNow.value ?: return
        change(if (isStart) p.moveStart(if (plus) ms.toLong() else -ms.toLong()) else p.moveEnd(if (plus) ms.toLong() else -ms.toLong()), true) }
    fun trimSilence() { val p0 = planNow.value ?: return; stopPlay(); message = null
        scope.launch { try {
            val found = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); SilenceTrim.find(inputFor { !c.isActive }, silenceDb) }
            if (found == null) { say("Everything is quieter than " + silenceDb + " dB, nothing changed"); return@launch }
            val p = planNow.value ?: p0
            val next = p.reset().withEnd(found.second).withStart(found.first)
            if (next == p) say("No silence to trim at " + silenceDb + " dB") else { change(next, true, false)
                say("Trimmed silence: start " + spokenTime(next.startFrame, next.rate) + ", end " + spokenTime(next.endFrame, next.rate) + ". Adjust by ear, or undo.") }
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { say(e.message ?: "Silence trim failed"); AppLog.error("Silence trim failed", e) } } }
    fun apply() { val p = plan ?: return; stopPlay(); busy = true; progress = 0f; message = null
        job = scope.launch { try {
            val out = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); val stop: () -> Boolean = { !c.isActive }
                FileTrim.run(file, file.parentFile ?: file, p, { progress = it }, stop, inputFor(stop), format) }
            say(if (out == null) "Cancelled, nothing was written" else "Saved a new file: " + out.name)
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { say(e.message ?: "Trim failed"); AppLog.error("Trim failed", e) } finally { busy = false } } }
    val p = plan
    Column {
        Text("Trim the start and end of " + file.name + ". Applies to a new copy, the original is not changed. Positions are in the original file.")
        if (p == null) { Text(message ?: "Opening the file"); return@Column }
        val on = !busy
        Text("Original length " + TrimPlan.format(p.totalFrames, p.rate) + ". Kept " + TrimPlan.format(p.keptFrames, p.rate) + " (" + p.keptMs + " ms).")
        TrimSide("Start of kept part", true, p, on, view,
            shown = p.startText, shownMs = p.cutStartMs.toString(), step = stepStart,
            live = { t -> val f = TrimPlan.parseTime(t, p.rate); if (f != null && f in 0..(p.endFrame - TrimPlan.minFrames(p.totalFrames, p.rate))) { change(p.setStartText(t)!!, false, false); true } else false },
            liveMs = { t -> val v = t.toLongOrNull(); if (v != null && TrimPlan.msToFrames(v, p.rate) <= p.endFrame - TrimPlan.minFrames(p.totalFrames, p.rate)) { change(p.setCutStartMs(v), false, false); true } else false },
            snap = { t -> planNow.value?.setStartText(t)?.let { change(it, false) } },
            snapMs = { t -> t.toLongOrNull()?.let { v -> planNow.value?.let { change(it.setCutStartMs(v), false) } } },
            mark = { planNow.value }, record = { before -> val now = planNow.value; if (before != null && now != null && before != now) history.add(before) },
            onStep = { plus -> step(true, plus, stepStart) }, onLong = { plus -> dialog = true to plus })
        TrimSide("End of kept part", false, p, on, view,
            shown = p.endText, shownMs = p.cutEndMs.toString(), step = stepEnd,
            live = { t -> val f = TrimPlan.parseTime(t, p.rate); if (f != null && f in (p.startFrame + TrimPlan.minFrames(p.totalFrames, p.rate))..p.totalFrames) { change(p.setEndText(t)!!, false, false); true } else false },
            liveMs = { t -> val v = t.toLongOrNull(); if (v != null && p.totalFrames - TrimPlan.msToFrames(v, p.rate) >= p.startFrame + TrimPlan.minFrames(p.totalFrames, p.rate)) { change(p.setCutEndMs(v), false, false); true } else false },
            snap = { t -> planNow.value?.setEndText(t)?.let { change(it, false) } },
            snapMs = { t -> t.toLongOrNull()?.let { v -> planNow.value?.let { change(it.setCutEndMs(v), false) } } },
            mark = { planNow.value }, record = { before -> val now = planNow.value; if (before != null && now != null && before != now) history.add(before) },
            onStep = { plus -> step(false, plus, stepEnd) }, onLong = { plus -> dialog = false to plus })
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = loop, role = Role.Checkbox, onValueChange = { loop = it
            view.announceForAccessibility(if (it) "Loop the boundary being edited, checked" else "Loop the boundary being edited, unchecked")
            if (!it && mode == 1) { /* current pass ends, then stops */ } else if (it && mode == 1) playBoundary() })
            .semantics(mergeDescendants = true) { contentDescription = "Loop the boundary being edited, currently the " + (if (p.last == TrimPlan.Side.END) "end" else "start") + ". When checked, Play repeats 3 seconds around that edge."; stateDescription = if (loop) "checked" else "unchecked" }) {
            Checkbox(checked = loop, onCheckedChange = null); Text("Loop the boundary being edited (" + (if (p.last == TrimPlan.Side.END) "end" else "start") + ")") }
        if (busy) { LinearProgressIndicator(progress = { progress }); TextButton(onClick = { job?.cancel() }) { Text("Stop") } }
        else {
            if (mode != 0) TextButton(onClick = { stopPlay() }) { Text("Stop playing") }
            TextButton(onClick = { playBoundary() }) { Text("Play the " + (if (p.last == TrimPlan.Side.END) "end" else "start") + " edge, 3 seconds") }
            TextButton(onClick = { playKept() }) { Text("Play kept part") }
            TextButton(enabled = !p.isUntouched, onClick = { playDeleted() }) { Text("Play deleted part") }
            TextButton(enabled = history.isNotEmpty(), onClick = { val last = history.removeAt(history.lastIndex); change(last, false) }) { Text("Undo last change") }
            TextButton(onClick = { trimSilence() }) { Text("Trim silence at start and end (quieter than " + silenceDb + " dB, 50 ms kept)") }
            TextButton(onClick = { val all = SilenceTrim.CHOICES_DB; silenceDb = all[(all.indexOf(silenceDb) + 1) % all.size]; view.announceForAccessibility("Silence threshold " + silenceDb + " dB") }) { Text("Change silence threshold, now " + silenceDb + " dB") }
            TextButton(enabled = !p.isUntouched, onClick = { change(p.reset(), true); say("Back to the original, nothing cut") }) { Text("Reset to original") }
            TextButton(enabled = !p.isUntouched, onClick = { apply() }) { Text("Apply to a new copy: cut " + p.cutStartMs + " ms from the start and " + p.cutEndMs + " ms from the end") }
        }
        Text("Save as: " + format.label + (if (format == TempoPitchFormat.forSource(file)) " (original format)" else ""))
        TextButton(enabled = on, onClick = { val all = TempoPitchFormat.values(); format = all[(format.ordinal + 1) % all.size]; view.announceForAccessibility("Save format " + format.label) }) { Text("Change save format") }
        message?.let { Text(it) }
    }
    dialog?.let { (isStart, plus) ->
        val sideName = if (isStart) "start" else "end"
        val verb = if (plus) "Cut more from the " + sideName else "Give back to the " + sideName
        var text by remember(dialog) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { dialog = null }, title = { Text(verb) },
            text = { Column {
                Text("Choose a value in milliseconds. It is applied once and becomes the step for this button.")
                for (row in PRESETS.chunked(3)) Row { for (ms in row) TextButton(modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = verb + " " + ms + " milliseconds" }, onClick = {
                    if (isStart) stepStart = ms else stepEnd = ms; step(isStart, plus, ms); dialog = null }) { Text(ms.toString() + " ms") } }
                OutlinedTextField(value = text, onValueChange = { text = it.filter { c -> c.isDigit() }.take(8) }, label = { Text("Typed value, milliseconds") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            } },
            confirmButton = { TextButton(enabled = text.toIntOrNull()?.let { it > 0 } == true, onClick = { val ms = text.toInt(); if (isStart) stepStart = ms else stepEnd = ms; step(isStart, plus, ms); dialog = null }) { Text("Apply typed value") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Close") } })
    }
}

private val PRESETS = listOf(1, 5, 10, 20, 50, 100, 250, 500, 1000, 5000)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrimSide(
    label: String, isStart: Boolean, p: TrimPlan, enabled: Boolean, view: android.view.View, shown: String, shownMs: String, step: Int,
    live: (String) -> Boolean, liveMs: (String) -> Boolean, snap: (String) -> Unit, snapMs: (String) -> Unit,
    mark: () -> TrimPlan?, record: (TrimPlan?) -> Unit, onStep: (Boolean) -> Unit, onLong: (Boolean) -> Unit
) {
    val side = if (isStart) "start" else "end"
    var text by remember { mutableStateOf(shown) }; var focus by remember { mutableStateOf(false) }; var before by remember { mutableStateOf<TrimPlan?>(null) }
    var msText by remember { mutableStateOf(shownMs) }; var msFocus by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(value = if (focus) text else shown, enabled = enabled, singleLine = true, isError = error != null,
            onValueChange = { text = it; error = null; live(it) },
            label = { Text(label + ", h:mm:ss.mmm") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { snap(text) }),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label + ", hours minutes seconds. Edit box. Now " + spokenTime(if (isStart) p.startFrame else p.endFrame, p.rate) }
                .onFocusChanged { f -> if (f.isFocused && !focus) { text = shown; before = mark() }
                    if (!f.isFocused && focus) { if (TrimPlan.parseTime(text, p.rate) == null) error = "Use h:mm:ss.mmm, mm:ss.mmm or seconds" else snap(text); record(before) }
                    focus = f.isFocused })
        error?.let { Text(it) }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            StepButton("-", "Give back to the " + side + ", " + step + " milliseconds", enabled, { onStep(false) }, { onLong(false) })
            OutlinedTextField(value = if (msFocus) msText else shownMs, enabled = enabled, singleLine = true, modifier = Modifier.weight(1f)
                .onFocusChanged { f -> if (f.isFocused && !msFocus) { msText = shownMs; before = mark() }; if (!f.isFocused && msFocus) { snapMs(msText); record(before) }; msFocus = f.isFocused },
                onValueChange = { msText = it.filter { c -> c.isDigit() }.take(9); liveMs(msText) },
                label = { Text("Cut from " + side + ", milliseconds") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { snapMs(msText) }))
            StepButton("+", "Cut more from the " + side + ", " + step + " milliseconds", enabled, { onStep(true) }, { onLong(true) })
        }
        Text("Step " + step + " ms. Tap plus to cut more, minus to give back. Long press for a list of values.")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StepButton(sign: String, description: String, enabled: Boolean, onTap: () -> Unit, onLong: () -> Unit) {
    OutlinedCard(modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(4.dp)
        .combinedClickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = description, onLongClickLabel = "Choose a value from a list or type one", onClick = onTap, onLongClick = onLong)
        .semantics { contentDescription = description }) {
        Box(Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { Text(sign) }
    }
}
