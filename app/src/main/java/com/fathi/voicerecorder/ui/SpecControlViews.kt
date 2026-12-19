package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.fathi.voicerecorder.ControlDef
import com.fathi.voicerecorder.ValueSpec

/** A number control from the spec: slider, one-step buttons, typed value that is clamped with the clamp said out loud,
 * and the accessibility actions menu. Every change is spoken as the spoken line. */
@Composable
internal fun SpecNumberControl(def:ControlDef,value:Double,enabled:Boolean=true,onChange:(Double)->Unit){
 val view=LocalView.current
 var editing by remember{mutableStateOf(false)}
 var text by remember{mutableStateOf("")}
 var error by remember{mutableStateOf(false)}
 fun commit(v:Double){onChange(def.snap(v))}
 Column{
  Text(def.line(value))
  Slider(value=def.position(value).toFloat(),onValueChange={commit(def.fromPosition(it.toDouble()))},enabled=enabled,
   modifier=Modifier.sliderA11y(def.label,def.spoken(value)).valueActions(def.label,value,ValueSpec(def.min,def.max,def.step,def.pageStep,def.default,false){def.spoken(it)},enabled,onExact={text=value.toString();error=false;editing=true}){commit(it)})
  Row(verticalAlignment=Alignment.CenterVertically){
   EffectStepButton("-","Decrease "+def.label,enabled && value>def.min){commit(value-def.step)}
   TextButton(enabled=enabled,modifier=Modifier.semantics{contentDescription="Enter "+def.label},onClick={text=value.toString();error=false;editing=true}){Text("Enter value")}
   EffectStepButton("+","Increase "+def.label,enabled && value<def.max){commit(value+def.step)}
  }
 }
 if(editing)AlertDialog(onDismissRequest={editing=false},title={Text(def.label)},text={Column{
  OutlinedTextField(value=text,onValueChange={text=it;error=false},singleLine=true,isError=error,label={Text(def.spoken(def.min)+" to "+def.spoken(def.max))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii))
  if(error)Text("Enter a number from "+def.spoken(def.min)+" to "+def.spoken(def.max)+".",modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)
 }},confirmButton={TextButton(onClick={
  val parsed=text.trim().toDoubleOrNull()
  if(parsed==null || !parsed.isFinite())error=true else {
   val snapped=def.snap(parsed);onChange(snapped);editing=false
   view.announceForAccessibility(def.line(snapped)+(if(parsed<def.min || parsed>def.max)". The value you typed was outside the range, so it was limited to the nearest end." else ""))
  }
 }){Text("Apply")}},dismissButton={TextButton(onClick={editing=false}){Text("Cancel")}})
}

/** A choice control: one button per word, the selected word spoken in the button's own text. */
@Composable
internal fun SpecChoiceControl(def:ControlDef,value:Double,enabled:Boolean=true,onChange:(Double)->Unit){
 val view=LocalView.current
 Column{
  Text(def.line(value))
  def.choices.forEachIndexed{index,word->
   val selected=index==value.toInt()
   TextButton(enabled=enabled,onClick={onChange(index.toDouble());view.announceForAccessibility(def.label+": "+word)}){Text(def.label+" "+word+(if(selected)", selected" else ""))}
  }
 }
}

/** A switch control: a checkbox named by the spec label, with the new state spoken. */
@Composable
internal fun SpecSwitchControl(def:ControlDef,value:Double,enabled:Boolean=true,onChange:(Double)->Unit){
 val view=LocalView.current
 BypassControl(def.label+(if(value>=0.5)", on" else ", off"),value>=0.5,enabled){on->onChange(if(on)1.0 else 0.0);view.announceForAccessibility(def.label+": "+(if(on)"on" else "off"))}
}

@Composable
internal fun SpecControlView(def:ControlDef,value:Double,enabled:Boolean=true,onChange:(Double)->Unit){
 when(def.kind){
  "choice"->SpecChoiceControl(def,value,enabled,onChange)
  "switch"->SpecSwitchControl(def,value,enabled,onChange)
  else->SpecNumberControl(def,value,enabled,onChange)
 }
}
