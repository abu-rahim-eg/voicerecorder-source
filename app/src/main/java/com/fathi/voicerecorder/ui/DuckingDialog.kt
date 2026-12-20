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
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Ducking: lower the music while the voice speaks. A project rule, no audio is changed. English only, every control labelled. */
@Composable
internal fun DuckingDialog(project:MultitrackProject,selection:MultitrackEdits.Selection,opener:MultitrackSourceAccess.Opener,
 onUpdate:(MultitrackProject)->Unit,say:(String)->Unit,onDismiss:()->Unit,onCursor:(Long)->Unit={},cursor:()->Long={0L}) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var triggers by remember { mutableStateOf(setOf<String>()) }
    var targets by remember { mutableStateOf(setOf<String>()) }
    var name by remember { mutableStateOf("Ducking") }
    var editing by remember { mutableStateOf<String?>(null) }
    var advanced by remember { mutableStateOf(false) }
    var manualDb by remember { mutableStateOf("12") }
    val shape = remember { mutableStateMapOf<String, String>() }
    var fadeInMs by remember { mutableStateOf(project.autoFadeInMs.toLong()) }
    var fadeOutMs by remember { mutableStateOf(project.autoFadeOutMs.toLong()) }
    var percentText by remember { mutableStateOf("") }
    var presetName by remember { mutableStateOf("") }
    val presetRoot = remember { LargeModelStore.root() }
    val presetRead = remember { runCatching { DuckHelp.list(presetRoot) } }
    var saved by remember { mutableStateOf(presetRead.getOrDefault(emptyList())) }
    LaunchedEffect(Unit) { presetRead.exceptionOrNull()?.let { say("Could not read the saved ducking presets. " + (it.message ?: "No reason was given.") + " You can still set the fields and apply them."); AppLog.error("Could not read saved ducking presets", it) } }
    var staged by remember { mutableStateOf(DuckingEngine.Params()) }
    val fields = remember { mutableStateMapOf<String, String>() }
    fun trackName(id: String) = project.tracks.firstOrNull { it.id == id }?.name ?: id
    fun load(p: DuckingEngine.Params) {
        staged = p
        fields["amount"] = p.amountDb.toString(); fields["threshold"] = p.thresholdDb.toString(); fields["attack"] = p.attackMs.toString()
        fields["hold"] = p.holdMs.toString(); fields["release"] = p.releaseMs.toString(); fields["look"] = p.lookAheadMs.toString()
        fields["ignore"] = p.ignoreShortMs.toString(); fields["sentence"] = p.sentenceHoldMs.toString(); fields["floor"] = p.musicFloorDb.toString(); fields["ratio"] = p.ratio.toString()
    }
    LaunchedEffect(Unit) { load(DuckingEngine.Params()) }
    fun parsed(): DuckingEngine.Params? = try {
        fun d(k: String) = requireNotNull(fields[k]?.trim()?.toDoubleOrNull()) { "Type a number for $k" }
        fun i(k: String) = requireNotNull(fields[k]?.trim()?.toIntOrNull()) { "Type a whole number for $k" }
        DuckingEngine.Params(d("amount"), d("threshold"), i("attack"), i("hold"), i("release"), i("look"), i("ignore"), i("sentence"), d("floor"), staged.ratioMode, d("ratio"), staged.curve)
    } catch (e: Exception) { say(e.message ?: "Not valid"); null }
    fun work(action: suspend () -> Unit) { if (busy) return; busy = true; scope.launch { try { action() } catch (e: Exception) { say(e.message ?: "Ducking step failed") } finally { busy = false } } }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ducking") }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            Text("Lowers the music while the voice speaks. It is a project rule: the audio files are not changed, and Render and the live player both follow it. Unsaved until you save the project.")
            Text(DuckRules.describe(project))
            if (busy) Text("Working. Long projects can take a while.")
            Text("Selected now: " + selection.tracks.joinToString(", ") { trackName(it) }.ifEmpty { "no tracks" })
            Text("Triggers: " + triggers.joinToString(", ") { trackName(it) }.ifEmpty { "none" } + ". Targets: " + targets.joinToString(", ") { trackName(it) }.ifEmpty { "none" })
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(enabled = !busy && selection.tracks.isNotEmpty(), onClick = { triggers = selection.tracks; say("Trigger tracks set") }) { Text("Use selected tracks as triggers") }
                TextButton(enabled = !busy && selection.tracks.isNotEmpty(), onClick = { targets = selection.tracks; say("Target tracks set") }) { Text("Use selected tracks as targets") }
                TextButton(enabled = !busy, onClick = {
                    work {
                        val found = withContext(Dispatchers.IO) {
                            MultitrackSourceAccess.ReadSession(opener).use { s ->
                                DuckRules.detectVoiceTrack(project.tracks.filter { it.clips.isNotEmpty() }.associate { t -> t.id to DuckingMix.trackLevels(project, listOf(t.id), s.reader) })
                            }
                        }
                        if (found == null) say("No track has audible speech") else { triggers = setOf(found); targets = project.tracks.map { it.id }.filter { it != found }.toSet().let { if (selection.tracks.isNotEmpty()) selection.tracks - found else it }; say("Voice track found: " + trackName(found) + ". It is the trigger. Other tracks, or your selected tracks, are targets. Check before creating.") }
                    }
                }) { Text("Auto-detect voice track") }
            }
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Rule name") })
            Text("Presets:")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { load(DuckingEngine.PODCAST); say("Podcast preset loaded into the fields") }) { Text("Podcast") }
                TextButton(onClick = { load(DuckingEngine.VIDEO); say("Video preset loaded into the fields") }) { Text("Video") }
                TextButton(onClick = { load(DuckingEngine.GENTLE); say("Gentle preset loaded into the fields") }) { Text("Gentle") }
                TextButton(onClick = { load(DuckingEngine.Params()); say("Defaults loaded into the fields") }) { Text("Defaults") }
            }
            val labels = listOf("amount" to "Amount in dB, 3 to 30, default 12", "threshold" to "Threshold in dB, default minus 40", "attack" to "Attack in ms, default 150", "hold" to "Hold in ms, default 400",
                "release" to "Release in ms, default 700", "look" to "Look-ahead in ms, default 50", "ignore" to "Ignore noises shorter than ms, default 120", "sentence" to "Hold between sentences in ms, default 900",
                "floor" to "Music floor in dB, default minus 40", "ratio" to "Ratio, 1.5 to 20, default 4")
            Text("Strength in five words. It sets the amount.")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for ((w, db) in DuckHelp.STRENGTHS) TextButton(onClick = { fields["amount"] = db.toString(); say(w + ": amount " + db.toInt() + " decibels, about " + DuckHelp.dbToPercent(db).toInt() + " percent of the music heard. Apply the fields to use it.") }) { Text(w) }
            }
            OutlinedTextField(value = percentText, onValueChange = { percentText = it; it.trim().toDoubleOrNull()?.let { v -> try {
                val db = DuckHelp.percentToDb(v)
                fields["amount"] = String.format(java.util.Locale.US, "%.1f", db)
                say("About " + com.fathi.voicerecorder.SpokenLevel.db(Math.abs(db),"decibels") + " lower. Apply the fields to use it.") } catch (e: Exception) { say(e.message ?: "Not valid") } } }, singleLine = true, label = { Text("Percent of the music heard while speaking, for example 20") })
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { fields["amount"] = DuckHelp.step("amount", fields["amount"] ?: "12", -1); say("Lighter: amount " + DuckHelp.spokenField("amount", fields["amount"] ?: "") + ". Apply the fields to use it.") }) { Text("Lighter") }
                TextButton(onClick = { fields["amount"] = DuckHelp.step("amount", fields["amount"] ?: "12", 1); say("Stronger: amount " + DuckHelp.spokenField("amount", fields["amount"] ?: "") + ". Apply the fields to use it.") }) { Text("Stronger") }
                TextButton(enabled = !busy && triggers.isNotEmpty(), onClick = {
                    work {
                        val t = withContext(Dispatchers.IO) { MultitrackSourceAccess.ReadSession(opener).use { s -> DuckingEngine.measureVoiceThreshold(DuckingMix.trackLevels(project, triggers, s.reader)) } }
                        if (t == null) say("Not enough speech on the trigger tracks to measure") else { val a = DuckHelp.auto(t, staged); load(a); say("Auto mode chose threshold " + com.fathi.voicerecorder.SpokenLevel.db(a.thresholdDb,"decibels") + ", amount " + com.fathi.voicerecorder.SpokenLevel.db(a.amountDb,"decibels") + ", ratio " + a.ratio.toInt() + ". Apply the fields to use it.") }
                    }
                }) { Text("Auto mode: measure and choose") }
            }
            TextButton(onClick = { advanced = !advanced; say(if (advanced) "Advanced fields shown" else "Advanced fields hidden") }) { Text(if (advanced) "Hide advanced fields" else "Show advanced fields") }
            if (advanced) for ((k, l) in labels) {
                OutlinedTextField(value = fields[k] ?: "", onValueChange = { fields[k] = it }, singleLine = true, label = { Text(l) })
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { fields[k] = DuckHelp.step(k, fields[k] ?: "", -1); say(l.substringBefore(",") + " " + DuckHelp.spokenField(k, fields[k] ?: "")) }, modifier = Modifier.semantics { contentDescription = "Minus, " + l.substringBefore(",") }) { Text("Minus") }
                    TextButton(onClick = { fields[k] = DuckHelp.step(k, fields[k] ?: "", 1); say(l.substringBefore(",") + " " + DuckHelp.spokenField(k, fields[k] ?: "")) }, modifier = Modifier.semantics { contentDescription = "Plus, " + l.substringBefore(",") }) { Text("Plus") }
                }
            }
            Text("Saved presets of your own, kept in the Filter folder and shared by all projects")
            OutlinedTextField(value = presetName, onValueChange = { presetName = it }, singleLine = true, label = { Text("Preset name, for example My podcast") })
            TextButton(onClick = { val p = parsed(); if (p != null) try { DuckHelp.save(presetRoot, presetName, p); saved = DuckHelp.list(presetRoot); say("Preset " + presetName.trim() + " saved") } catch (e: Exception) { say(e.message ?: "Could not save the preset") } }) { Text("Save fields as a preset") }
            for (n in saved) Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { try { load(DuckHelp.load(presetRoot, n)); say("Preset " + n + " loaded into the fields") } catch (e: Exception) { say(e.message ?: "Could not load") } }) { Text("Load preset " + n) }
                TextButton(onClick = { DuckHelp.delete(presetRoot, n); saved = DuckHelp.list(presetRoot); say("Preset " + n + " deleted") }) { Text("Delete preset " + n) }
            }
            TextButton(onClick = { HearWithFilter.duckBypass = !HearWithFilter.duckBypass; say(if (HearWithFilter.duckBypass) "Live player now plays with ducking bypassed, for comparing. Render and export still use ducking." else "Live player plays with ducking again") }) { Text(if (HearWithFilter.duckBypass) "Hear with ducking: bypassed, press to turn back on" else "Hear with ducking bypassed, for comparing") }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { staged = staged.copy(ratioMode = !staged.ratioMode); say(if (staged.ratioMode) "Ratio mode on: deeper ducking for louder speech" else "Fixed amount mode") }) { Text(if (staged.ratioMode) "Ratio mode on" else "Ratio mode off") }
                TextButton(onClick = { staged = staged.copy(curve = DuckingEngine.Curve.values()[(staged.curve.ordinal + 1) % 3]); say("Curve " + staged.curve.name.lowercase()) }) { Text("Curve: " + staged.curve.name.lowercase()) }
                TextButton(enabled = !busy && triggers.isNotEmpty(), onClick = {
                    work {
                        val t = withContext(Dispatchers.IO) { MultitrackSourceAccess.ReadSession(opener).use { s -> DuckingEngine.measureVoiceThreshold(DuckingMix.trackLevels(project, triggers, s.reader)) } }
                        if (t == null) say("Not enough speech on the trigger tracks to measure") else {
                            fields["threshold"] = String.format(java.util.Locale.US, "%.1f", t)
                            say("Threshold set to " + com.fathi.voicerecorder.SpokenLevel.db(t,"decibels") + ", twelve under your average speech level")
                        }
                    }
                }) { Text("Measure my voice") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(enabled = !busy && project.duckRules.size < DuckRules.MAX_RULES, onClick = {
                    val p = parsed()
                    if (p != null) try { onUpdate(DuckRules.create(project, name, triggers, targets, p, "d" + UUID.randomUUID().toString().replace("-", ""))); say("Ducking rule created") } catch (e: Exception) { say(e.message ?: "Refused") }
                }) { Text("Create rule from these settings") }
                TextButton(enabled = !busy && triggers.isNotEmpty(), onClick = {
                    onUpdate(project.copy(tracks = project.tracks.map { it.copy(solo = it.id in triggers) })); say("Trigger tracks are soloed so you can hear what triggers the ducking. Use unsolo all to go back.")
                }) { Text("Hear the trigger tracks alone") }
            }
            Text("When rules overlap: " + project.duckCombine.name.lowercase() + ". Multiply stacks them, deepest uses the strongest one, first uses the first active rule in list order.")
            TextButton(onClick = { val m = DuckCombine.values()[(project.duckCombine.ordinal + 1) % DuckCombine.values().size]; onUpdate(DuckRules.setCombine(project, m)); say("Overlap mode " + m.name.lowercase()) }) { Text("Overlap mode: " + project.duckCombine.name.lowercase() + ", press to change") }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                HundredthsField("Auto fade in at the project start, off when zero", fadeInMs, { v -> if (v !in 0L..30000L) "An auto fade runs from nothing up to thirty seconds." else null }, { fadeInMs = it }, say)
                HundredthsField("Auto fade out at the project end, off when zero", fadeOutMs, { v -> if (v !in 0L..30000L) "An auto fade runs from nothing up to thirty seconds." else null }, { fadeOutMs = it }, say)
                TextButton(onClick = { try { onUpdate(DuckRules.setAutoFade(project, fadeInMs.toInt(), fadeOutMs.toInt())); say("Auto fade of ducked tracks set to " + SpokenTime.length(fadeInMs) + " in and " + SpokenTime.length(fadeOutMs) + " out") } catch (e: Exception) { say(e.message ?: "Type whole milliseconds") } }) { Text("Apply auto fade") }
            }
            for (r in project.duckRules) {
                Text(r.name + if (r.enabled) ", on" else ", bypassed")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !busy, onClick = { onUpdate(DuckRules.setEnabled(project, r.id, !r.enabled)); say(if (r.enabled) r.name + " bypassed" else r.name + " on") }, modifier = Modifier.semantics { contentDescription = (if (r.enabled) "Bypass " else "Enable ") + r.name }) { Text(if (r.enabled) "Bypass " + r.name else "Enable " + r.name) }
                    TextButton(enabled = !busy, onClick = {
                        val p = parsed(); if (p != null) try { onUpdate(DuckRules.setParams(project, r.id, p)); say("Settings applied to " + r.name) } catch (e: Exception) { say(e.message ?: "Refused") }
                    }, modifier = Modifier.semantics { contentDescription = "Apply the fields above to " + r.name }) { Text("Apply fields to " + r.name) }
                    TextButton(enabled = !busy, onClick = { load(r.params); say("Fields loaded from " + r.name) }) { Text("Load " + r.name + " into fields") }
                    TextButton(enabled = !busy, onClick = { onUpdate(DuckRules.reset(project, r.id)); load(DuckingEngine.Params()); say(r.name + " reset to defaults") }) { Text("Reset " + r.name) }
                    TextButton(enabled = !busy, onClick = {
                        work { val red = withContext(Dispatchers.IO) { MultitrackSourceAccess.ReadSession(opener).use { s -> DuckingMix.reductions(project, r, s.reader) } }; say(DuckingEngine.report(red.values.firstOrNull() ?: DoubleArray(0), r.params)) }
                    }) { Text("Spoken report for " + r.name) }
                    TextButton(enabled = !busy, onClick = { try { onUpdate(DuckRules.setParams(project, r.id, r.params.copy(amountDb = maxOf(3.0, r.params.amountDb - 1.0)))); say(r.name + " lighter, " + maxOf(3.0, r.params.amountDb - 1.0).toInt() + " decibels") } catch (e: Exception) { say(e.message ?: "Refused") } }) { Text("Lighter: " + r.name) }
                    TextButton(enabled = !busy, onClick = { try { onUpdate(DuckRules.setParams(project, r.id, r.params.copy(amountDb = minOf(30.0, r.params.amountDb + 1.0)))); say(r.name + " stronger, " + minOf(30.0, r.params.amountDb + 1.0).toInt() + " decibels") } catch (e: Exception) { say(e.message ?: "Refused") } }) { Text("Stronger: " + r.name) }
                    TextButton(enabled = !busy, onClick = {
                        work { val red = withContext(Dispatchers.IO) { MultitrackSourceAccess.ReadSession(opener).use { s -> DuckingMix.reductions(project, r, s.reader) } }; say(DuckHelp.placesText(red.values.firstOrNull() ?: DoubleArray(0), DuckingEngine.WINDOW_MS)) }
                    }) { Text("Dry run: first places for " + r.name) }
                    TextButton(enabled = !busy, onClick = {
                        work { val red = withContext(Dispatchers.IO) { MultitrackSourceAccess.ReadSession(opener).use { s -> DuckingMix.reductions(project, r, s.reader) } }
                            val at = DuckHelp.firstSpeech(red.values.firstOrNull() ?: DoubleArray(0), DuckingEngine.WINDOW_MS)
                            if (at == null) say("Ducking never acts, nothing to preview") else { val frame = maxOf(0L, ((at - 1.0) * project.rate).toLong()); onCursor(frame); say("Cursor placed one second before the first ducking, at " + com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(Math.round(maxOf(0.0, at - 1.0) * 1000)) + ". Press Play in the live player to hear it.") } }
                    }) { Text("Cursor to first ducking of " + r.name) }
                    TextButton(enabled = !busy, onClick = { onUpdate(DuckRules.delete(project, r.id)); say(r.name + " deleted") }) { Text("Delete " + r.name) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !busy, onClick = { onUpdate(DuckRules.setVoiceFocus(project, r.id, !r.voiceFocus)); say(if (r.voiceFocus) "Trigger voice focus off for " + r.name else "Trigger voice focus on for " + r.name + ". Only the speech range of the trigger tracks starts the ducking.") }) { Text(r.name + ": trigger voice focus " + if (r.voiceFocus) "on" else "off") }
                    TextButton(enabled = !busy, onClick = { onUpdate(DuckRules.setBandLimited(project, r.id, !r.bandLimited)); say(if (r.bandLimited) "Band-limited ducking off for " + r.name + ", the whole music is lowered" else "Band-limited ducking on for " + r.name + ". Only the speech range of the music is lowered, the rest stays.") }) { Text(r.name + ": band-limited " + if (r.bandLimited) "on" else "off") }
                    TextButton(enabled = !busy, onClick = { try { val w = maxOf(0.0, r.wet * 100 - 10); onUpdate(DuckRules.setWet(project, r.id, w)); say("Wet " + w.toInt() + " percent. Wet 100 is full ducking, 0 is none.") } catch (e: Exception) { say(e.message ?: "Refused") } }, modifier = Modifier.semantics { contentDescription = "Less wet for " + r.name + ", now " + (r.wet * 100).toInt() + " percent" }) { Text("Wet minus 10 for " + r.name) }
                    TextButton(enabled = !busy, onClick = { try { val w = minOf(100.0, r.wet * 100 + 10); onUpdate(DuckRules.setWet(project, r.id, w)); say("Wet " + w.toInt() + " percent. Wet 100 is full ducking, 0 is none.") } catch (e: Exception) { say(e.message ?: "Refused") } }, modifier = Modifier.semantics { contentDescription = "More wet for " + r.name + ", now " + (r.wet * 100).toInt() + " percent" }) { Text("Wet plus 10 for " + r.name) }
                    TextButton(enabled = !busy && project.duckRules.first().id != r.id, onClick = { onUpdate(DuckRules.move(project, r.id, -1)); say(r.name + " moved up") }) { Text("Move " + r.name + " up") }
                    TextButton(enabled = !busy && project.duckRules.last().id != r.id, onClick = { onUpdate(DuckRules.move(project, r.id, 1)); say(r.name + " moved down") }) { Text("Move " + r.name + " down") }
                }
                Text(r.name + ": wet " + (r.wet * 100).toInt() + " percent, " + r.manual.size + " manual points")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    OutlinedTextField(value = manualDb, onValueChange = { manualDb = it }, singleLine = true, label = { Text("Manual point reduction in dB, 0 to 30") })
                    TextButton(enabled = !busy, onClick = { try { val ms = cursor() * 1000L / project.rate; onUpdate(DuckRules.addManual(project, r.id, ms, manualDb.trim().toDouble())); say("Manual point added at " + com.fathi.voicerecorder.SpokenTime.positionFromMilliseconds(ms) + ", " + manualDb.trim() + " decibels") } catch (e: Exception) { say(e.message ?: "Type a number of decibels") } }) { Text("Add manual point at the cursor for " + r.name) }
                    TextButton(enabled = !busy && r.manual.isNotEmpty(), onClick = { onUpdate(DuckRules.clearManual(project, r.id)); say("Manual points cleared for " + r.name) }) { Text("Clear manual points of " + r.name) }
                }
                for (t in r.targets) {
                    Text(trackName(t.trackId) + " own settings in this rule. Empty means the rule value. Attack in ms, release in ms, ratio, floor in dB.")
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for ((k, lab) in listOf("attack" to "Attack ms", "release" to "Release ms", "ratio" to "Ratio", "floor" to "Floor dB")) {
                            val key = r.id + t.trackId + k
                            OutlinedTextField(value = shape[key] ?: when (k) { "attack" -> t.attackMs?.toString(); "release" -> t.releaseMs?.toString(); "ratio" -> t.ratio?.toString(); else -> t.floorDb?.toString() } ?: "", onValueChange = { shape[key] = it }, singleLine = true, label = { Text(lab + " for " + trackName(t.trackId)) })
                        }
                        TextButton(enabled = !busy, onClick = {
                            try {
                                fun v(k: String, cur: String?) = (shape[r.id + t.trackId + k] ?: cur ?: "").trim()
                                onUpdate(DuckRules.setTargetShape(project, r.id, t.trackId, v("attack", t.attackMs?.toString()).toIntOrNull(), v("release", t.releaseMs?.toString()).toIntOrNull(), v("ratio", t.ratio?.toString()).toDoubleOrNull(), v("floor", t.floorDb?.toString()).toDoubleOrNull()))
                                say("Own settings applied for " + trackName(t.trackId))
                            } catch (e: Exception) { say(e.message ?: "Refused") }
                        }) { Text("Apply own settings for " + trackName(t.trackId)) }
                    }
                }
                for (t in r.targets) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        Text(trackName(t.trackId) + " by " + t.amountDb.toInt() + " dB. ")
                        TextButton(enabled = !busy && t.amountDb < 30.0, onClick = { onUpdate(DuckRules.setTargetAmount(project, r.id, t.trackId, minOf(30.0, t.amountDb + 1.0))) }, modifier = Modifier.semantics { contentDescription = "More ducking on " + trackName(t.trackId) }) { Text("More") }
                        TextButton(enabled = !busy && t.amountDb > 3.0, onClick = { onUpdate(DuckRules.setTargetAmount(project, r.id, t.trackId, maxOf(3.0, t.amountDb - 1.0))) }, modifier = Modifier.semantics { contentDescription = "Less ducking on " + trackName(t.trackId) }) { Text("Less") }
                    }
                }
            }
        }
    })
}
