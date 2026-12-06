package com.fathi.voicerecorder.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** A stepped relative gesture, never a misleading absolute waveform/time scale. */
@Composable
internal fun TimelineDragHandle(label:String,enabled:Boolean,onSelect:()->Unit,onStep:(Int)->Unit,extraActions:List<Pair<String,()->Unit>> = emptyList(),onLongPress:(()->Unit)? = null){
 val select by rememberUpdatedState(onSelect);val step by rememberUpdatedState(onStep);val longPress by rememberUpdatedState(onLongPress);val extras by rememberUpdatedState(extraActions)
 val threshold=with(LocalDensity.current){24.dp.toPx()}
 Text("Hold and drag: "+label,Modifier.fillMaxWidth().heightIn(min=48.dp).semantics{
  contentDescription="Move "+label+". Hold then drag horizontally. Each 24 dp uses the chosen movement step. Numeric and repeat buttons are also available."
  customActions=listOf(CustomAccessibilityAction("Select "+label){if(enabled){select();true}else false},CustomAccessibilityAction("Move "+label+" left one step"){if(enabled){step(-1);true}else false},CustomAccessibilityAction("Move "+label+" right one step"){if(enabled){step(1);true}else false})+extras.map{(name,run)->CustomAccessibilityAction(name){if(enabled){run();true}else false}}
 }.pointerInput(enabled,threshold){
  if(enabled){var accumulated=0f;var stepped=false;detectDragGesturesAfterLongPress(onDragStart={accumulated=0f;stepped=false;select()},onDragEnd={accumulated=0f;if(!stepped)longPress?.invoke()},onDragCancel={accumulated=0f}){change,amount->
   change.consume();accumulated+=amount.x
   while(accumulated>=threshold){step(1);stepped=true;accumulated-=threshold}
   while(accumulated<=-threshold){step(-1);stepped=true;accumulated+=threshold}
  }}
 })
}
