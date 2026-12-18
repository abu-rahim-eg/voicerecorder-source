package com.fathi.voicerecorder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fathi.voicerecorder.EqBand
import com.fathi.voicerecorder.EqEngine
import com.fathi.voicerecorder.EqSnapshot
import com.fathi.voicerecorder.EqSpeech
import com.fathi.voicerecorder.EqStore
import com.fathi.voicerecorder.FilterType
import com.fathi.voicerecorder.ValueSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Modifier.sliderA11y(name: String, value: String): Modifier = this.semantics {
    contentDescription = name
    stateDescription = value
}

/** One list, every band inline, every setting of every band in the list itself. The band window stays as an extra path.
 * The ten layer words are section headings. The chain output gain is the last row and has one stored value. */
@Composable
internal fun EqualizerScreen(engine: EqEngine, modifier: Modifier = Modifier,analysisFile: java.io.File?=null,allowFileEdits:Boolean=true,allowRegionMute:Boolean=true,onOpenFileEdit:()->Unit={},onTools:((com.fathi.voicerecorder.OrderedAudioEffects.Kind?)->Unit)?=null) {
    var muteBand by remember(engine) {mutableStateOf<EqBand?>(null)}
    var timeEdit by remember(engine) {mutableStateOf(false)}
    muteBand?.let {band ->analysisFile?.let {file ->SelectionEditDialog(file,band,engine.bands.map {it.copy()}) {muteBand=null}}}
    if(timeEdit)analysisFile?.let {file ->SelectionEditDialog(file) {timeEdit=false}}
    var selectedBandId by remember(engine) { mutableStateOf<Int?>(null) }
    var lastBandId by remember(engine) { mutableStateOf<Int?>(null) }
    val returnFocus = remember { FocusRequester() }
    val view = LocalView.current
    val announce: (String) -> Unit = { view.announceForAccessibility(it) }
    androidx.activity.compose.BackHandler(enabled = selectedBandId != null) { selectedBandId = null }
    var bands by remember(engine) { mutableStateOf(engine.bands.toList()) }
    var resetCount by remember(engine) { mutableStateOf(0) }
    var outGain by remember(engine) { mutableStateOf(engine.outputGainDb) }
    var bypass by remember(engine) { mutableStateOf(engine.bypass) }
    var listenOnly by remember(engine) { mutableStateOf(engine.listenOnly) }
    var tick by remember(engine) { mutableStateOf(0) }
    val rc = resetCount
    val list = bands

    fun refresh() { bands = engine.bands.toList(); tick++ }
    fun reloadAll() { outGain = engine.outputGainDb; bypass = engine.bypass; listenOnly = engine.listenOnly; resetCount++; bands = engine.bands.toList() }

    LaunchedEffect(selectedBandId) {
        if(selectedBandId == null && lastBandId != null) runCatching { returnFocus.requestFocus() }
    }
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item {
            if(onTools!=null)EffectsEntryStrip("current filter list",onOpen=onTools)
            else FileEffectsStrip(analysisFile,beforeOpen=onOpenFileEdit)
        }
        if(selectedBandId != null) {
            val selected = list.firstOrNull { it.id == selectedBandId }
            item {
                if (selected == null) {
                    TextButton(onClick = { selectedBandId = null }) { Text("Back to band list") }
                } else {
                    BandWindow(
                        band = selected,
                        allowRegionMute = allowRegionMute,
                        fileActions = analysisFile != null && allowFileEdits,
                        onOpenFileEdit = onOpenFileEdit,
                        onMuteRegion = { muteBand = selected.copy() },
                        onTimeEdit = { timeEdit = true },
                        onChanged = { refresh() },
                        onDelete = {
                            engine.removeBand(selected.id)
                            com.fathi.voicerecorder.AppLog.log("EQ band deleted=" + selected.id)
                            refresh(); selectedBandId = null; announce("Band " + selected.id + " deleted")
                        },
                        onBack = { selectedBandId = null }
                    )
                }
            }
        } else {
        item {
            Column {
                Text(
                    "Equalizer",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                Text("Thirty bands, one list. Every band works from minus 30 to plus 30 decibels. Each band has its own rows below its sentence.")
                MicrophoneEqControl(engine){reloadAll()}
                analysisFile?.let {file ->EqFileAnalysisControl(engine,file) {reloadAll()}}
                EqPresetControl(engine) { reloadAll() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = bypass,
                        onCheckedChange = { bypass = it; engine.bypass = it; announce(if (it) "Whole chain bypassed. The sound is not filtered." else "Chain active.") },
                        modifier = Modifier.semantics { contentDescription = "Bypass the whole chain, including band solo" }
                    )
                    Text("Bypass the whole chain")
                }
                // The one key. It listens to the original and never touches what is rendered or exported.
                Button(
                    onClick = {
                        listenOnly = !listenOnly; engine.listenOnly = listenOnly
                        com.fathi.voicerecorder.AppLog.log("EQ listen only=" + listenOnly)
                        announce(if (listenOnly) "Listen only on. You hear the original in the single file preview. The filters are still on the file. It does nothing in multitrack." else "Listen only off. You hear the filtered sound.")
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "Listen only"
                        stateDescription = if (listenOnly) "On. You hear the original in the single file preview. The filters are still on the file." else "Off. You hear the filtered sound."
                    }
                ) { Text(if (listenOnly) "Listen only: on" else "Listen only: off") }
                Text(if (listenOnly) "Listen only is on. It plays the original in the single file preview while the filters stay on the file. It never changes what is rendered or exported, and it does nothing in multitrack."
                     else "Listen only is off. It plays the original in the single file preview while the filters stay on the file. It never changes what is rendered or exported, and it does nothing in multitrack.")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            engine.resetNeutral(); reloadAll()
                            announce("All bands back to neutral. Frequencies and bandwidths kept.")
                        },
                        modifier = Modifier.semantics { contentDescription = "Reset all current bands including added bands to neutral, keeping frequencies and bandwidths" }
                    ) { Text("Reset all bands to neutral") }
                    Button(
                        enabled = engine.canAddBand,
                        onClick = { val nb = engine.addBand(); refresh(); announce("Band added as band " + nb.id + ", in the widest gap. Bands renumbered.") },
                        modifier = Modifier.semantics { contentDescription = "Add frequency band into the widest gap, " + engine.bands.size + " of " + EqEngine.MAX_BANDS + " used" }
                    ) { Text("Add band") }
                    Button(
                        onClick = {
                            engine.redistribute(EqEngine.DEFAULT_BANDS); reloadAll()
                            announce(EqEngine.DEFAULT_BANDS.toString() + " bands on the third octave grid from 25 to 20000 hertz")
                        },
                        modifier = Modifier.semantics { contentDescription = "Back to 30 bands from 25 to 20000 hertz" }
                    ) { Text("Back to " + EqEngine.DEFAULT_BANDS + " bands") }
                }
            }
        }
        // Section headings are the ten layer words; bands sit under their word, in frequency order.
        val sections = list.sortedBy { it.freqHz }.groupBy { EqSpeech.layer(it.freqHz) }
        sections.forEach { (word, group) ->
            item(key = "head-" + rc + "-" + word) {
                Text(
                    word.replaceFirstChar { it.uppercase() } + ", " + group.size + (if (group.size == 1) " band" else " bands"),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp).semantics { heading() }
                )
            }
            items(group, key = { rc.toString() + "-" + it.id }) { band ->
                BandInline(
                    band = band, tick = tick, announce = announce, onChanged = { refresh() },
                    fileActions = analysisFile != null && allowFileEdits,
                    allowRegionMute = allowRegionMute,
                    onMuteRegionInFile = { onOpenFileEdit(); muteBand = band.copy() },
                    onOpenWindow = { lastBandId = band.id; selectedBandId = band.id },
                    onDelete = { engine.removeBand(band.id); refresh(); announce("Band " + band.id + " deleted. Bands renumbered.") },
                    modifier = if (lastBandId == band.id) Modifier.focusRequester(returnFocus) else Modifier
                )
            }
        }
        // The output gain is the last row of the list and one stored value.
        item(key = "output-gain") {
            Column(Modifier.padding(top = 16.dp)) {
                Text("Chain output", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                InlineValueRow(
                    label = "Chain output gain",
                    value = EqSpeech.gain(outGain) + ", in a range of " + EqSpeech.RANGE_WORDS,
                    hint = "Minus 30 to plus 30 dB. Exactly minus 30 and plus 30 can be typed.",
                    onMinus = { outGain = EqSpeech.stepGain(outGain, -1); engine.outputGainDb = outGain; announce("Chain output gain " + EqSpeech.gain(outGain)) },
                    onPlus = { outGain = EqSpeech.stepGain(outGain, 1); engine.outputGainDb = outGain; announce("Chain output gain " + EqSpeech.gain(outGain)) },
                    onPageMinus = { outGain = EqSpeech.stepGainPage(outGain, -1); engine.outputGainDb = outGain; announce("Chain output gain " + EqSpeech.gain(outGain)) },
                    onPagePlus = { outGain = EqSpeech.stepGainPage(outGain, 1); engine.outputGainDb = outGain; announce("Chain output gain " + EqSpeech.gain(outGain)) },
                    onEnter = { text -> EqSpeech.parseGain(text)?.let { outGain = it; engine.outputGainDb = it; announce("Chain output gain " + EqSpeech.gain(it)); true } ?: false }
                )
                Text("Nothing limits the level after this row. Thirty bands boosted together can clip. Pull this row down if they do.")
            }
        }
        }
    }
}

/** One band, all its rows inline. The sentence first, then only the rows this shape uses. */
@Composable
private fun BandInline(
    band: EqBand,
    tick: Int,
    announce: (String) -> Unit,
    onChanged: () -> Unit,
    fileActions: Boolean,
    allowRegionMute: Boolean,
    onMuteRegionInFile: () -> Unit,
    onOpenWindow: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showOpenWindow: Boolean = true
) {
    @Suppress("UNUSED_VARIABLE") val recomposeOn = tick
    val type = band.type
    val id = band.id
    fun changed(spoken: String) { onChanged(); announce(spoken) }
    // A shape change never touches the band's width, so switching to a pass and back leaves the width he set.
    // A pass has no width of its own: its slope is the Butterworth spread, so the stored width waits unused and returns with the shape.
    fun setShape(next: FilterType) {
        band.type = next
        var extra = ""
        if (band.dynamic && !EqSpeech.hasGain(next)) { band.dynamic = false; extra = " Dynamic turned off, it has no effect on a " + next.label.lowercase() + "." }
        changed("Band " + id + " shape " + next.label.lowercase() + "." + extra + " " + EqSpeech.row(band))
    }
    val actions = listOf(
        CustomAccessibilityAction("Read all details of band " + id) { announce(EqSpeech.details(band)); true },
        CustomAccessibilityAction("Open band window for band " + id) { onOpenWindow(); true },
        CustomAccessibilityAction("Delete band " + id) { onDelete(); true }
    )
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            EqSpeech.row(band),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { customActions = actions; heading() }
        )
        InlineValueRow(
            label = "Band " + id + " frequency",
            value = EqSpeech.frequency(band.freqHz),
            hint = "20 to 20000 hertz. Type 800 hz, 1k or 1.5 khz.",
            onMinus = { band.freqHz = EqSpeech.stepFrequency(band.freqHz, -1); changed("Band " + id + " frequency " + EqSpeech.frequency(band.freqHz)) },
            onPlus = { band.freqHz = EqSpeech.stepFrequency(band.freqHz, 1); changed("Band " + id + " frequency " + EqSpeech.frequency(band.freqHz)) },
            onEnter = { text -> EqSpeech.parseFrequency(text)?.let { band.freqHz = it; changed("Band " + id + " frequency " + EqSpeech.frequency(it)); true } ?: false }
        )
        InlineValueRow(
            label = "Band " + id + " shape",
            value = type.label.lowercase(),
            hint = "Type bell, low shelf, high shelf, low pass, high pass, notch, all pass or tilt.",
            onMinus = { setShape(EqSpeech.stepType(type, -1)) },
            onPlus = { setShape(EqSpeech.stepType(type, 1)) },
            onEnter = { text -> EqSpeech.parseType(text)?.let { setShape(it); true } ?: false }
        )
        // The control set belongs to the shape.
        if (EqSpeech.hasGain(type)) {
            InlineValueRow(
                label = "Band " + id + " gain",
                value = EqSpeech.gainInRange(band.gainDb),
                hint = "Minus 30 to plus 30 dB. Fine is a tenth of a decibel, page is one decibel.",
                onMinus = { band.gainDb = EqSpeech.stepGain(band.gainDb, -1); changed("Band " + id + " gain " + EqSpeech.gain(band.gainDb)) },
                onPlus = { band.gainDb = EqSpeech.stepGain(band.gainDb, 1); changed("Band " + id + " gain " + EqSpeech.gain(band.gainDb)) },
                onPageMinus = { band.gainDb = EqSpeech.stepGainPage(band.gainDb, -1); changed("Band " + id + " gain " + EqSpeech.gain(band.gainDb)) },
                onPagePlus = { band.gainDb = EqSpeech.stepGainPage(band.gainDb, 1); changed("Band " + id + " gain " + EqSpeech.gain(band.gainDb)) },
                onEnter = { text -> EqSpeech.parseGain(text)?.let { band.gainDb = it; changed("Band " + id + " gain " + EqSpeech.gain(it)); true } ?: false }
            )
        }
        if (EqSpeech.isPass(type)) {
            InlineValueRow(
                label = "Band " + id + " slope",
                value = band.slopeDb.toString() + " decibels per octave",
                hint = "6, 12, 24, 36 or 48 decibels per octave.",
                onMinus = { band.slopeDb = EqSpeech.stepSlope(band.slopeDb, -1); changed("Band " + id + " slope " + band.slopeDb + " decibels per octave") },
                onPlus = { band.slopeDb = EqSpeech.stepSlope(band.slopeDb, 1); changed("Band " + id + " slope " + band.slopeDb + " decibels per octave") },
                onEnter = { text -> EqSpeech.parseSlope(text)?.let { band.slopeDb = it; changed("Band " + id + " slope " + it + " decibels per octave"); true } ?: false }
            )
        } else if (type != FilterType.TILT) {
            InlineValueRow(
                label = "Band " + id + " width",
                value = EqSpeech.width(band),
                hint = "Q from 0.1 to 10. Higher Q is narrower.",
                onMinus = { band.q = EqSpeech.stepQ(band.q, -1); changed("Band " + id + " width " + EqSpeech.width(band)) },
                onPlus = { band.q = EqSpeech.stepQ(band.q, 1); changed("Band " + id + " width " + EqSpeech.width(band)) },
                onEnter = { text -> EqSpeech.parseQ(text)?.let { band.q = it; changed("Band " + id + " width " + EqSpeech.width(band)); true } ?: false }
            )
        }
        if (type == FilterType.NOTCH) {
            InlineValueRow(
                label = "Band " + id + " notch depth",
                value = EqSpeech.depthWord(band),
                hint = "3 to 60 decibels. 60 cuts the region out completely.",
                onMinus = { band.notchDepthDb = EqSpeech.stepNotchDepth(band.notchDepthDb, -1); changed("Band " + id + " notch " + EqSpeech.depthWord(band)) },
                onPlus = { band.notchDepthDb = EqSpeech.stepNotchDepth(band.notchDepthDb, 1); changed("Band " + id + " notch " + EqSpeech.depthWord(band)) },
                onEnter = { text -> EqSpeech.parseDepth(text)?.let { band.notchDepthDb = it; changed("Band " + id + " notch " + EqSpeech.depthWord(band)); true } ?: false }
            )
        }
        if (EqSpeech.isShelf(type)) {
            InlineValueRow(
                label = "Band " + id + " shelf slope",
                value = EqSpeech.shelfWord(band.shelfSlope),
                hint = "Gentle, medium or steep.",
                onMinus = { band.shelfSlope = EqSpeech.stepShelfSlope(band.shelfSlope, -1); changed("Band " + id + " shelf slope " + EqSpeech.shelfWord(band.shelfSlope)) },
                onPlus = { band.shelfSlope = EqSpeech.stepShelfSlope(band.shelfSlope, 1); changed("Band " + id + " shelf slope " + EqSpeech.shelfWord(band.shelfSlope)) },
                onEnter = { text -> val w = text.trim().lowercase(); val v = listOf("gentle", "medium", "steep").indexOf(w); if (v < 0) false else { band.shelfSlope = v; changed("Band " + id + " shelf slope " + w); true } }
            )
        }
        if (type == FilterType.TILT) Text("Tilt leans around 1 kilohertz. Its frequency is not used.")
        if (type == FilterType.ALL_PASS) Text("All pass changes phase only. It has no gain.")
        // State: on, kill mute, solo and monitor (opposite each other), dynamic.
        BypassControl("Band " + id + " on", band.enabled, true) { band.enabled = it; changed("Band " + id + " " + (if (it) "on" else "off")) }
        if (allowRegionMute) BypassControl("Band " + id + " kill mute, removes this band's region from the sound", !band.regionAudible, true) {
            band.regionAudible = !it
            com.fathi.voicerecorder.AppLog.log("EQ kill mute band=" + id + " muted=" + it)
            changed("Band " + id + " kill mute " + (if (it) "on. Its region is taken out of the sound, in playback and in the render." else "off. Its region is back."))
        }
        BypassControl("Band " + id + " solo, you hear only this band's region", band.solo, true) {
            band.solo = it; if (it) band.monitor = false
            changed("Band " + id + " solo " + (if (it) "on. Monitor is off for this band." else "off"))
        }
        BypassControl("Band " + id + " monitor, you hear the mix without this band", band.monitor, true) {
            band.monitor = it; if (it) band.solo = false
            changed("Band " + id + " monitor " + (if (it) "on. Solo is off for this band." else "off"))
        }
        // Dynamic works by scaling the band's gain, so a shape with no gain does not offer it at all.
        if (EqSpeech.hasGain(type)) DynamicRows(band, id) { changed(it) }
        if (fileActions) TextButton(onClick = onMuteRegionInFile) { Text("Mute frequency region of band " + id + " in separate file") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showOpenWindow) TextButton(onClick = onOpenWindow) { Text("Open band " + id + " window") }
            TextButton(onClick = onDelete) { Text("Delete band " + id) }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

/** The extra path: one band in its own window. It shows the same rows, in the same order, with the same sentences as the list,
 * so the two ways to reach a band can never disagree. */
@Composable
private fun BandWindow(
    band: EqBand,
    allowRegionMute: Boolean,
    fileActions: Boolean,
    onOpenFileEdit: () -> Unit,
    onMuteRegion: () -> Unit,
    onTimeEdit: () -> Unit,
    onChanged: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    val view = LocalView.current
    val announce: (String) -> Unit = { view.announceForAccessibility(it) }
    var tick by remember(band.id) { mutableStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            "Band " + band.id + " window",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        Text("The same rows as the list, in the same order.")
        BandInline(
            band = band,
            tick = tick,
            announce = announce,
            onChanged = { tick++; onChanged() },
            fileActions = fileActions,
            allowRegionMute = allowRegionMute,
            onMuteRegionInFile = { onOpenFileEdit(); onMuteRegion() },
            onOpenWindow = {},
            onDelete = onDelete,
            showOpenWindow = false
        )
        if (fileActions) {
            TextButton(onClick = { onOpenFileEdit(); onTimeEdit() }) { Text("Silence or delete a time interval in separate file") }
        }
        TextButton(onClick = {
            band.gainDb = 0f; band.type = FilterType.BELL; band.enabled = true; band.solo = false; band.regionAudible = true
            tick++; onChanged()
            com.fathi.voicerecorder.AppLog.log("EQ band reset=" + band.id)
            announce("Band " + band.id + " reset. " + EqSpeech.row(band))
        }) { Text("Reset band " + band.id + " to neutral, keep frequency and width") }
        Text("Disable skips this filter, it does not silence this frequency range. Solo auditions the frequency and bandwidth, even when this filter is disabled. Other band settings stay unchanged.")
        TextButton(onClick = { onBack() }, modifier = Modifier.semantics { contentDescription = "Back to band list, returns to band " + band.id }) { Text("Back to band list") }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

/** The dynamic tick and its four numbers. Offered only for a shape that has a gain to scale. */
@Composable
private fun DynamicRows(band: EqBand, id: Int, changed: (String) -> Unit) {
    BypassControl("Band " + id + " dynamic", band.dynamic, true) {
        band.dynamic = it
        changed("Band " + id + " dynamic " + (if (it) "on. It reads the input before the chain and adds its change only above the threshold." else "off"))
    }
    if (band.dynamic) {
        InlineValueRow(
            label = "Band " + id + " dynamic threshold",
            value = EqSpeech.threshold(band.dynThresholdDb),
            hint = "Minus 60 to 0 decibels.",
            onMinus = { band.dynThresholdDb = EqSpeech.stepDynThreshold(band.dynThresholdDb, -1); changed("Band " + id + " threshold " + EqSpeech.threshold(band.dynThresholdDb)) },
            onPlus = { band.dynThresholdDb = EqSpeech.stepDynThreshold(band.dynThresholdDb, 1); changed("Band " + id + " threshold " + EqSpeech.threshold(band.dynThresholdDb)) },
            onEnter = { text -> EqSpeech.parseDynThreshold(text)?.let { band.dynThresholdDb = it; changed("Band " + id + " threshold " + EqSpeech.threshold(it)); true } ?: false }
        )
        InlineValueRow(
            label = "Band " + id + " dynamic ratio",
            value = EqSpeech.ratio(band.dynRatio),
            hint = "1 to 20.",
            onMinus = { band.dynRatio = EqSpeech.stepDynRatio(band.dynRatio, -1); changed("Band " + id + " ratio " + EqSpeech.ratio(band.dynRatio)) },
            onPlus = { band.dynRatio = EqSpeech.stepDynRatio(band.dynRatio, 1); changed("Band " + id + " ratio " + EqSpeech.ratio(band.dynRatio)) },
            onEnter = { text -> EqSpeech.parseDynRatio(text)?.let { band.dynRatio = it; changed("Band " + id + " ratio " + EqSpeech.ratio(it)); true } ?: false }
        )
        InlineValueRow(
            label = "Band " + id + " dynamic attack",
            value = EqSpeech.milliseconds(band.dynAttackMs),
            hint = "0.1 to 100 milliseconds.",
            onMinus = { band.dynAttackMs = EqSpeech.stepDynAttack(band.dynAttackMs, -1); changed("Band " + id + " attack " + EqSpeech.milliseconds(band.dynAttackMs)) },
            onPlus = { band.dynAttackMs = EqSpeech.stepDynAttack(band.dynAttackMs, 1); changed("Band " + id + " attack " + EqSpeech.milliseconds(band.dynAttackMs)) },
            onEnter = { text -> EqSpeech.parseDynAttack(text)?.let { band.dynAttackMs = it; changed("Band " + id + " attack " + EqSpeech.milliseconds(it)); true } ?: false }
        )
        InlineValueRow(
            label = "Band " + id + " dynamic release",
            value = EqSpeech.milliseconds(band.dynReleaseMs),
            hint = "5 to 2000 milliseconds.",
            onMinus = { band.dynReleaseMs = EqSpeech.stepDynRelease(band.dynReleaseMs, -1); changed("Band " + id + " release " + EqSpeech.milliseconds(band.dynReleaseMs)) },
            onPlus = { band.dynReleaseMs = EqSpeech.stepDynRelease(band.dynReleaseMs, 1); changed("Band " + id + " release " + EqSpeech.milliseconds(band.dynReleaseMs)) },
            onEnter = { text -> EqSpeech.parseDynRelease(text)?.let { band.dynReleaseMs = it; changed("Band " + id + " release " + EqSpeech.milliseconds(it)); true } ?: false }
        )
    }
}

/** The window that owns this dialog, for a sentence that must be heard after the dialog has gone. */
private fun hostActivity(context: android.content.Context): android.app.Activity? {
    var c: android.content.Context? = context
    while (c is android.content.ContextWrapper) { if (c is android.app.Activity) return c; c = c.baseContext }
    return c as? android.app.Activity
}

/** One value row: label with the spoken value, fine minus and plus, optional page minus and plus, enter value.
 * The label and the value are one spoken unit, so a row is never only a number. */
@Composable
private fun InlineValueRow(
    label: String,
    value: String,
    hint: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onEnter: (String) -> Boolean,
    onPageMinus: (() -> Unit)? = null,
    onPagePlus: (() -> Unit)? = null
) {
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label + ": " + value, modifier = Modifier.semantics { contentDescription = label; stateDescription = value })
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onPageMinus != null) EffectStepButton("--", "Page decrease " + label, true) { onPageMinus() }
            EffectStepButton("-", "Decrease " + label, true) { onMinus() }
            TextButton(onClick = { text = ""; error = false; editing = true }, modifier = Modifier.semantics { contentDescription = "Enter " + label }) { Text("Enter value") }
            EffectStepButton("+", "Increase " + label, true) { onPlus() }
            if (onPagePlus != null) EffectStepButton("++", "Page increase " + label, true) { onPagePlus() }
        }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text(label) }, text = {
        Column {
            OutlinedTextField(value = text, onValueChange = { text = it; error = false }, singleLine = true, isError = error,
                label = { Text(hint) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
            if (error) Text("Not a value in the shown range. Check the example above, then press Apply again.", modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        }
    }, confirmButton = {
        TextButton(onClick = { if (onEnter(text)) editing = false else error = true }) { Text("Apply") }
    }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
}

@Composable
internal fun EqDialog(engine: EqEngine, storeKey: String, audition: ((com.fathi.voicerecorder.EqAudition) -> Unit)? = null, transport: (@Composable () -> Unit)? = null,analysisFile: java.io.File?=null,onOpenFileEdit:()->Unit={}, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val original = remember(engine) { EqSnapshot.capture(engine) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    // Listen only must never survive a close with the key hidden: it is turned off here and the reason is said aloud.
    val leave: () -> Unit = {
        val wasListening = engine.listenOnly
        engine.listenOnly = false
        onClose()
        if (wasListening) {
            val decor = hostActivity(ctx)?.window?.decorView
            decor?.postDelayed({ decor.announceForAccessibility("Listen only is off now that the equalizer is closed. You hear the filtered sound again.") }, 400)
        }
    }
    val cancel: () -> Unit = { if (!saving) { original.applyTo(engine); leave() } }
    Dialog(
        onDismissRequest = cancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !saving, onClick = {
                        saving = true; saveError = false
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) { EqStore.save(ctx, storeKey, engine) }
                            saving = false
                            if (saved) { com.fathi.voicerecorder.AppLog.log("EQ settings saved");leave() } else saveError = true
                        }
                    }) { Text(if (saving) "Saving" else "Save and close") }
                    TextButton(enabled = !saving, onClick = cancel) { Text("Cancel changes") }
                }
                if (audition != null) {
                    var selected by remember { mutableStateOf(com.fathi.voicerecorder.EqAudition.RESULT) }
                    Text("Listen on the same playback timeline. Difference is input minus EQ, not only removed noise. Export always uses EQ result.")
                    Column {
                        for ((mode, label) in listOf(com.fathi.voicerecorder.EqAudition.INPUT to "Before EQ", com.fathi.voicerecorder.EqAudition.RESULT to "After EQ", com.fathi.voicerecorder.EqAudition.DIFFERENCE to "EQ difference")) {
                            TextButton(onClick = { selected = mode;com.fathi.voicerecorder.AppLog.log("EQ audition=" + mode.name); audition(mode) }, modifier = Modifier.semantics { stateDescription = if(selected == mode) "Selected" else "Not selected" }) { Text(label) }
                        }
                    }
                }
                if(audition==null && analysisFile==null)Text("Removed-part listening needs an audio input. Recording EQ settings do not record or monitor audio here; use a file preview to hear input/result/difference.")
                if (saveError) Text("Could not save equalizer settings. Changes remain open. Retry or cancel.", Modifier.padding(horizontal = 16.dp)
                    .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                if (!saving) EqualizerScreen(engine, Modifier.weight(1f),analysisFile,onOpenFileEdit=onOpenFileEdit)
                transport?.invoke()
            }
        }
    }
}
