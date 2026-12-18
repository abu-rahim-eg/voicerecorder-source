package com.fathi.voicerecorder.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import com.fathi.voicerecorder.GoToTime
import com.fathi.voicerecorder.SpokenTime
import kotlinx.coroutines.delay

@Composable internal fun GoToTimeDialog(position:Long,duration:Long,onGo:(Long)->Unit,onDismiss:()->Unit){
 require(duration>0)
 val session=remember{GoToTime.Session(position,duration)}
 val initial=session.opening
 var local by remember{mutableStateOf(initial)};var unit by remember{mutableStateOf(GoToTime.Unit.HOURS)}
 var stopGeneration by remember{mutableStateOf(0)};val view=LocalView.current
 var lastSpeech by remember{mutableStateOf(0L)}
 val latestSeek by rememberUpdatedState(onGo)
 fun change(next:Long){session.change(next)?.let{local=it;latestSeek(it);val now=android.os.SystemClock.elapsedRealtime();if(now-lastSpeech>=900){lastSpeech=now;view.announceForAccessibility(SpokenTime.positionFromMilliseconds(it))}}}
 fun cancel(){stopGeneration++;session.cancel()?.let{latestSeek(it)};onDismiss()}
 DisposableEffect(session){onDispose{session.cancel()?.let{latestSeek(it)}}}
 val percent=local.toDouble()*100/duration
 AlertDialog(onDismissRequest={cancel()},title={Text("Go to time")},text={Column{
  Text("Current "+GoToTime.format(initial))
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr){Row(verticalAlignment=Alignment.CenterVertically){
   GoToTimeStep(false,unit,stopGeneration){change(GoToTime.shift(local,duration,unit,false));GoToTime.format(local)}
   GoToTime.Unit.values().forEach{value->Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){RadioButton(selected=unit==value,onClick={unit=value;stopGeneration++},modifier=Modifier.semantics{contentDescription=value.label+" "+GoToTime.value(local,value)});Text(value.label);Text(GoToTime.value(local,value))}}
   GoToTimeStep(true,unit,stopGeneration){change(GoToTime.shift(local,duration,unit,true));GoToTime.format(local)}
  }}
  Slider(value=percent.toFloat(),onValueChange={stopGeneration++;change((it.toDouble()/100*duration).toLong().coerceIn(0,duration))},valueRange=0f..100f,steps=1000,modifier=Modifier.semantics{contentDescription="Playback position";stateDescription=String.format(java.util.Locale.US,"%.1f percent",percent)}.valueActions("Playback position",percent,com.fathi.voicerecorder.ValueSpec(0.0,100.0,1.0,10.0,0.0,false){String.format(java.util.Locale.US,"%.1f percent",it)}){stopGeneration++;change((it/100*duration).toLong().coerceIn(0,duration))})
  Text(String.format(java.util.Locale.US,"%.1f%%",percent));Text("Elapsed "+GoToTime.format(local));Text("Remaining "+GoToTime.format(duration-local));Text("Total "+GoToTime.format(duration))
 }},confirmButton={TextButton(onClick={stopGeneration++;onGo(session.commit());view.announceForAccessibility("Moved to the selected time");onDismiss()}){Text("Go")}},dismissButton={TextButton(onClick={cancel()}){Text("Cancel")}})
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun GoToTimeStep(increase:Boolean,unit:GoToTime.Unit,stopGeneration:Int,onStep:()->String){
 val source=remember{MutableInteractionSource()};val pressed by source.collectIsPressedAsState();var repeating by remember{mutableStateOf(false)}
 val latest by rememberUpdatedState(onStep)
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var resumed by remember{mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))}
 DisposableEffect(lifecycle){val observer=androidx.lifecycle.LifecycleEventObserver{_,_->resumed=lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)};lifecycle.lifecycle.addObserver(observer);onDispose{lifecycle.lifecycle.removeObserver(observer)}}
 LaunchedEffect(stopGeneration,unit){repeating=false}
 LaunchedEffect(pressed,repeating,resumed){if(!pressed || !resumed)repeating=false;while(pressed && repeating && resumed){latest();delay(300)}}
 val label=(if(increase)"Increase " else "Decrease ")+unit.label
 Box(Modifier.minimumInteractiveComponentSize().combinedClickable(interactionSource=source,indication=LocalIndication.current,role=Role.Button,onClickLabel=label,onLongClickLabel=label,onClick={latest()},onLongClick={repeating=true}).semantics{contentDescription=label},contentAlignment=Alignment.Center){Text(if(increase)"+" else "-")}
}
