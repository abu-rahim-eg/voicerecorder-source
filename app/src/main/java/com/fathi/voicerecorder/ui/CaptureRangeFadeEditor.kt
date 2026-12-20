package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.CaptureRange

@Composable
internal fun CaptureRangeFadeEditor(current:CaptureRange.Parameters,onDismiss:()->Unit,onSave:(CaptureRange.Parameters)->Unit) {
 var input by remember {mutableIntStateOf(current.fadeInMs)}
 var output by remember {mutableIntStateOf(current.fadeOutMs)}
 val choices=remember{listOf(0)+(5..60 step 5).toList()+listOf(-1)}
 var error by remember {mutableStateOf<String?>(null)}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Capture range entry and exit fades")},text={Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
  Text("Each entry/exit uses a linear fade. Short runs can receive both fades. Longer is not always better. Values are saved only with Save; the separate fade switch controls whether they apply.")
  RangeFadePicker("Fade in preset",if(input in choices)input.toString()+" milliseconds" else "Custom: "+input+" milliseconds",choices,{if(it<0)"Custom" else it.toString()+" milliseconds"}){if(it>=0)input=it else input=maxOf(61,input)}
  EffectValueControl("Fade in custom or preset value",input,0..60000," ms",true){input=it}
  RangeFadePicker("Fade out preset",if(output in choices)output.toString()+" milliseconds" else "Custom: "+output+" milliseconds",choices,{if(it<0)"Custom" else it.toString()+" milliseconds"}){if(it>=0)output=it else output=maxOf(61,output)}
  EffectValueControl("Fade out custom or preset value",output,0..60000," ms",true){output=it}
  Text("Exit fade buffers audio before writing. High rates, stereo or long fades can exceed the 64 MiB safety limit and be refused when recording starts. An interrupted recording may lose that buffered tail.")
  SpokenNotice(error)
 }},confirmButton={TextButton(onClick={try{val next=current.copy(fadeInMs=input,fadeOutMs=output);next.validate();onSave(next)}catch(e:Exception){error=e.message}}){Text("Save fades")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@Composable
private fun RangeFadePicker(label:String,current:String,choices:List<Int>,name:(Int)->String,onChange:(Int)->Unit) {
 var open by remember {mutableStateOf(false)}
 TextButton(onClick={open=true}){Text(label+": "+current)}
 if(open)AlertDialog(onDismissRequest={open=false},title={Text(label)},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){for(value in choices)TextButton(onClick={onChange(value);open=false}){Text(name(value))}}},confirmButton={TextButton(onClick={open=false}){Text("Cancel")}})
}
