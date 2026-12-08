package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.*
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

/**
 * Crossfade at one point of one file. The end of the audio before the point fades out while the start of the audio after it fades in,
 * overlapped, so the file gets shorter by the crossfade length. Writes a new copy, the original is not changed.
 */
@Composable
internal fun FileCrossfadePanel(file: File) {
    val context = androidx.compose.ui.platform.LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    var total by remember(file) { mutableStateOf(0L) }; var rate by remember(file) { mutableStateOf(0) }
    var point by remember(file) { mutableStateOf(0L) }; var lengthMs by remember(file) { mutableStateOf(CrossfadePlan.DEFAULT_MS) }
    var curve by remember(file) { mutableStateOf(CrossfadePlan.Curve.EQUAL_POWER) }
    var format by remember(file) { mutableStateOf(TempoPitchFormat.forSource(file)) }
    var busy by remember(file) { mutableStateOf(false) }; var playing by remember(file) { mutableStateOf(false) }; var progress by remember(file) { mutableStateOf(0f) }
    var message by remember(file) { mutableStateOf<String?>(null) }; var job by remember(file) { mutableStateOf<Job?>(null) }; var playJob by remember(file) { mutableStateOf<Job?>(null) }
    var typed by remember(file) { mutableStateOf("") }; var focus by remember(file) { mutableStateOf(false) }
    val gen = remember(file) { intArrayOf(0) }
    val decoded = remember(file) { arrayOfNulls<PrivateAudioEditing.Session>(1) }
    val latestJob = rememberUpdatedState(job); val latestPlay = rememberUpdatedState(playJob)
    DisposableEffect(file) { onDispose { latestJob.value?.cancel(); latestPlay.value?.cancel(); synchronized(decoded) { decoded[0]?.close(); decoded[0] = null } } }
    fun say(t: String) { message = t; view.announceForAccessibility(t) }
    fun inputFor(stop: () -> Boolean): File {
        if (runCatching { TempoPitchWavReader(file).close() }.isSuccess) return file
        synchronized(decoded) { decoded[0]?.let { return it.input }; val s = PrivateAudioEditing.open(file, context.cacheDir, stop); decoded[0] = s; return s.input }
    }
    LaunchedEffect(file) {
        try { val (t, r) = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); TempoPitchWavReader(inputFor { !c.isActive }).use { it.frames to it.sampleRate } }
            total = t; rate = r; point = t / 2 }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { say(e.message ?: "Could not open this file"); AppLog.error("Crossfade open failed", e) }
    }
    val ready = total > 0 && rate > 0
    val lengthFrames = if (ready) TrimPlan.msToFrames(lengthMs.toLong(), rate) else 0L
    val maxFrames = if (ready) CrossfadePlan.maxLengthFrames(total, point) else 0L
    val plan: CrossfadePlan? = if (ready && lengthFrames in 1..maxFrames) CrossfadePlan(total, rate, point, lengthFrames, curve) else null
    val problem = if (!ready) null else if (plan == null) "Not enough audio on both sides of the point for " + SpokenTime.length(lengthMs.toLong()) + ". At this point the most is " + SpokenTime.length(maxFrames * 1000 / rate) + ". Move the point toward the middle or choose a shorter crossfade." else null
    val planNow = rememberUpdatedState(plan)
    fun movePoint(deltaMs: Long) { if (!ready) return; point = (point + TrimPlan.msToFrames(deltaMs, rate)).coerceIn(1, total - 1)
        view.announceForAccessibility("Crossfade point " + TrimPlan.format(point, rate)) }
    fun playJoin() { val p = planNow.value ?: run { say(problem ?: "Not ready"); return }
        playJob?.cancel(CancellationException("restart")); val my = ++gen[0]; playing = true; message = null
        playJob = scope.launch { try {
            val pcm = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); FileCrossfade.preview(inputFor { !c.isActive }, p) }
            say("Playing the join, " + counted(CrossfadePlan.PREVIEW_SECONDS,"second") + " before and after")
            withContext(Dispatchers.IO) { val c = currentCoroutineContext(); TempoPitchPreview.play(pcm) { !c.isActive } }
        } catch (e: CancellationException) { if (e.message != "restart") view.announceForAccessibility("Stopped"); throw e }
        catch (e: Throwable) { say(e.message ?: "Preview failed"); AppLog.error("Crossfade preview failed", e) } finally { if (my == gen[0]) playing = false } } }
    fun apply() { val p = plan ?: return; playJob?.cancel(); busy = true; progress = 0f; message = null
        job = scope.launch { try {
            val out = withContext(Dispatchers.IO) { val c = currentCoroutineContext(); val stop: () -> Boolean = { !c.isActive }
                FileCrossfade.run(file, file.parentFile ?: file, p, { progress = it }, stop, inputFor(stop), format) }
            say(if (out == null) "Cancelled, nothing was written" else "Saved a new file: " + out.name + ". It is " + SpokenTime.length(p.lengthMs.toLong()) + " shorter.")
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { say(e.message ?: "Crossfade failed"); AppLog.error("Crossfade failed", e) } finally { busy = false } } }
    Column {
        Text("Crossfade in " + file.name + ". The end of the audio before the point fades out while the start of the audio after it fades in. The file becomes shorter by the crossfade length. Applies to a new copy, the original is not changed.")
        if (!ready) { Text(message ?: "Opening the file"); return@Column }
        val on = !busy
        Text("Original length " + TrimPlan.format(total, rate) + ". Result " + TrimPlan.format(total - lengthFrames.coerceAtMost(total), rate) + ".")
        OutlinedTextField(value = if (focus) typed else TrimPlan.format(point, rate), enabled = on, singleLine = true, label = { Text("Crossfade point, hours, minutes, seconds, " + ClockFields.PLACE_WORD) },
            onValueChange = { typed = it; TrimPlan.parseTime(it, rate)?.let { f -> if (f in 1 until total) point = f } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { TrimPlan.parseTime(typed, rate)?.let { f -> point = f.coerceIn(1, total - 1) } }),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Crossfade point, hours minutes seconds. Edit box. Now " + spokenTime(point, rate) }
                .onFocusChanged { f -> if (f.isFocused && !focus) typed = TrimPlan.format(point, rate); if (!f.isFocused && focus) TrimPlan.parseTime(typed, rate)?.let { x -> point = x.coerceIn(1, total - 1) }; focus = f.isFocused })
        Row { for ((label, ms) in listOf("1 second earlier" to -1000L, "10 hundredths earlier" to -100L, "1 hundredth earlier" to -10L)) TextButton(enabled = on, onClick = { movePoint(ms) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Move the crossfade point " + label }) { Text(label) } }
        Row { for ((label, ms) in listOf("1 hundredth later" to 10L, "10 hundredths later" to 100L, "1 second later" to 1000L)) TextButton(enabled = on, onClick = { movePoint(ms) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Move the crossfade point " + label }) { Text(label) } }
        Text("Crossfade length: " + SpokenTime.length(lengthMs.toLong()))
        for (row in CrossfadePlan.CHOICES_MS.chunked(4)) Row { for (ms in row) TextButton(enabled = on, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Crossfade length " + SpokenTime.length(ms.toLong()); stateDescription = if (ms == lengthMs) "selected" else "not selected" },
            onClick = { lengthMs = ms; view.announceForAccessibility("Crossfade length " + SpokenTime.length(ms.toLong())) }) { Text((if (ms == lengthMs) "[" else "") + SpokenTime.length(ms.toLong()) + (if (ms == lengthMs) "]" else "")) } }
        HundredthsField("Crossfade length", lengthMs.toLong(),
            { v -> when { v < 10L -> "The shortest crossfade is one hundredth, ten milliseconds."; v > CrossfadePlan.MAX_MS.toLong() -> "The longest is " + ClockFields.speak(CrossfadePlan.MAX_MS.toLong()) + "."; else -> null } },
            { lengthMs = it.toInt() }, { say(it) })
        Text("Curve: " + curve.label)
        TextButton(enabled = on, onClick = { curve = CrossfadePlan.Curve.values()[(curve.ordinal + 1) % CrossfadePlan.Curve.values().size]; view.announceForAccessibility("Curve " + curve.label) }) { Text("Change curve") }
        problem?.let { Text(it) }
        if (busy) { LinearProgressIndicator(progress = { progress }); TextButton(onClick = { job?.cancel() }) { Text("Stop") } }
        else {
            if (playing) TextButton(onClick = { playJob?.cancel() }) { Text("Stop playing") }
            TextButton(enabled = plan != null && !playing, onClick = { playJoin() }) { Text("Play the join, " + counted(CrossfadePlan.PREVIEW_SECONDS,"second") + " before and after") }
            TextButton(enabled = plan != null, onClick = { apply() }) { Text("Apply to a new copy: crossfade " + SpokenTime.length(lengthMs.toLong()) + " at " + TrimPlan.format(point, rate)) }
        }
        Text("Save as: " + format.label + (if (format == TempoPitchFormat.forSource(file)) " (original format)" else ""))
        TextButton(enabled = on, onClick = { val all = TempoPitchFormat.values(); format = all[(format.ordinal + 1) % all.size]; view.announceForAccessibility("Save format " + format.label) }) { Text("Change save format") }
        message?.let { Text(it) }
    }
}
