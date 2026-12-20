package com.fathi.voicerecorder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.delay

/** A unit written for the eye, said in words for the ear: " dB" is " decibels", " ms" is " milliseconds", " Hz" is
 * " hertz", "%" is " percent", ":1" is " to 1", " dB/octave" is " decibels per octave". A unit that is already words
 * is left exactly as it is. The two units the app writes with letters are said in full: dBFS is "decibels", as the
 * owner decided, and dBTP is "true peak decibels". */
internal fun unitWords(unit: String): String {
    val trimmed = unit.trimStart()
    val lead = unit.substring(0, unit.length - trimmed.length)
    fun rest(prefix: String) = trimmed.removePrefix(prefix)
    return when {
        trimmed.startsWith("%") -> lead + "percent" + rest("%")
        trimmed.startsWith(":1") -> lead + "to 1" + rest(":1")
        trimmed.startsWith("dB/octave") -> lead + "decibels per octave" + rest("dB/octave")
        trimmed.startsWith("dBTP") -> lead + "true peak decibels" + rest("dBTP")
        trimmed.startsWith("dBFS") -> lead + "decibels" + rest("dBFS")
        trimmed.startsWith("dB") -> lead + "decibels" + rest("dB")
        trimmed.startsWith("ms") -> lead + "milliseconds" + rest("ms")
        trimmed.startsWith("MB") -> lead + "megabytes" + rest("MB")
        trimmed.startsWith("Hz") -> lead + "hertz" + rest("Hz")
        else -> unit
    }
}

/** Integer effect value with one-step taps, hold-repeat and checked direct entry. With asTime the number is a position
 * or a length, so it is shown, spoken and typed in hours, minutes, seconds and hundredths like every other time, and a
 * tap moves one hundredth. A filter setting such as a click window stays in milliseconds. */
@Composable
internal fun EffectValueControl(label: String,value: Int,range: IntRange,unit: String,enabled: Boolean,sliderStep: Int=1,asTime: Boolean=false,onChange: (Int)->Unit) {
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    fun shown(v: Int): String = if (asTime) com.fathi.voicerecorder.SpokenTime.length(v.toLong()) else v.toString()+unitWords(unit)
    val stepMs = if (asTime) 10 else 1
    Column {
        Text(label+": "+shown(value))
        Slider(value=value.toFloat(),onValueChange={ onChange(if(sliderStep>1)(range.first+Math.round((it-range.first)/sliderStep)*sliderStep).coerceIn(range) else it.toInt().coerceIn(range)) },valueRange=range.first.toFloat()..range.last.toFloat(),steps=if(sliderStep>1)(range.last-range.first)/sliderStep-1 else 0,enabled=enabled,modifier=Modifier.sliderA11y(label,shown(value)).valueActions(label,value.toDouble(),com.fathi.voicerecorder.ValueSpec(range.first.toDouble(),range.last.toDouble(),maxOf(1,sliderStep).toDouble(),maxOf(1,(range.last-range.first)/10).toDouble(),null,false){shown(it.toInt())},enabled,onExact={ input=value.toString();error=false;editing=true }){onChange(it.toInt().coerceIn(range))})
        Row(verticalAlignment=Alignment.CenterVertically) {
            EffectStepButton("-","Decrease "+label,enabled && value>range.first) { onChange((value-stepMs).coerceIn(range)) }
            TextButton(enabled=enabled,modifier=Modifier.semantics {contentDescription="Enter "+label},onClick={ input=value.toString();error=false;editing=true }) { Text("Enter value") }
            EffectStepButton("+","Increase "+label,enabled && value<range.last) { onChange((value+stepMs).coerceIn(range)) }
        }
    }
    if(editing) AlertDialog(onDismissRequest={ editing=false },title={ Text(label) },text={
        Column {
            if (asTime) HundredthsField(label, value.toLong(),
                check = { ms -> if (ms in range.first.toLong()..range.last.toLong()) null else "Use " + shown(range.first) + " to " + shown(range.last) + ". Nothing changed." },
                onCommit = { onChange(it.toInt()) },
                announce = { view.announceForAccessibility(it) })
            else {
                OutlinedTextField(value=input,onValueChange={ input=it;error=false },singleLine=true,label={ Text(range.first.toString()+" to "+range.last+unit) },isError=error,keyboardOptions=KeyboardOptions(keyboardType=if(range.first<0) KeyboardType.Ascii else KeyboardType.Number))
                if(error) Text("Enter a whole number from " + range.first + " to " + range.last + unit + ".",modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)
            }
        }
    },confirmButton={ if (asTime) TextButton(onClick={ editing=false }) { Text("Close") } else TextButton(onClick={
        val parsed=input.toIntOrNull()
        if(parsed==null || parsed !in range) error=true else { onChange(parsed);editing=false }
    }) { Text("Apply") } },dismissButton={ TextButton(onClick={ editing=false }) { Text("Cancel") } })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EffectStepButton(symbol: String,label: String,enabled: Boolean,step: ()->Unit) {
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,_ -> resumed=lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    val interactions=remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val latest by rememberUpdatedState(step)
    var repeating by remember { mutableStateOf(false) }
    LaunchedEffect(pressed,repeating,enabled,resumed) {
        if(!pressed || !enabled || !resumed) repeating=false
        while(pressed && repeating && enabled && resumed) { latest();delay(150) }
    }
    Box(Modifier.minimumInteractiveComponentSize().combinedClickable(enabled=enabled,interactionSource=interactions,indication=LocalIndication.current,role=Role.Button,onClickLabel=label,onLongClickLabel="Repeat until released",onClick=step,onLongClick={ repeating=true }).semantics { contentDescription=label },contentAlignment=Alignment.Center) { Text(symbol,color=if(enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f)) }
}

/** Decimal EQ entry and repeat steps; caller retains its own linear/logarithmic slider. */
@Composable
internal fun EffectFineControl(label: String,value: Float,minimum: Float,maximum: Float,step: Float,unit: String,onChange: (Float)->Unit) {
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        EffectStepButton("-","Decrease "+label+" by "+step+unit,value>minimum) { onChange(com.fathi.voicerecorder.NumericEffectValue.step(value,-step,minimum,maximum)) }
        TextButton(modifier=Modifier.semantics {contentDescription="Enter "+label},onClick={ text=value.toString();error=false;editing=true }) { Text("Enter value") }
        EffectStepButton("+","Increase "+label+" by "+step+unit,value<maximum) { onChange(com.fathi.voicerecorder.NumericEffectValue.step(value,step,minimum,maximum)) }
    }
    if(editing) AlertDialog(onDismissRequest={ editing=false },title={ Text(label) },text={ Column {
        OutlinedTextField(value=text,onValueChange={ text=it;error=false },singleLine=true,isError=error,label={ Text(minimum.toString()+" to "+maximum+unit) },keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii))
        if(error) Text("Enter a finite number from " + minimum + " to " + maximum + unit + ".",modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)
    } },confirmButton={ TextButton(onClick={
        val parsed=com.fathi.voicerecorder.NumericEffectValue.parse(text,minimum,maximum)
        if(parsed==null) error=true else { onChange(parsed);editing=false }
    }) { Text("Apply") } },dismissButton={ TextButton(onClick={ editing=false }) { Text("Cancel") } })
}
