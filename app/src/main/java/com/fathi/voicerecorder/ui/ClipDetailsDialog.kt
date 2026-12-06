package com.fathi.voicerecorder.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fathi.voicerecorder.*
import java.util.Locale

/** Everything about one clip in a copyable box, plus typed start and length. Seconds and milliseconds only. */
@Composable
internal fun ClipDetailsDialog(p:MultitrackProject,clipId:String,ripple:MultitrackEdits.Ripple,locked:Set<String>,onApply:(MultitrackProject)->Unit,say:(String)->Unit,onDismiss:()->Unit) {
 val ctx=LocalContext.current
 val clip=p.tracks.flatMap{it.clips}.firstOrNull{it.id==clipId}
 if(clip==null){onDismiss();return}
 var start by remember(clipId){mutableStateOf(Math.round(clip.position*1000.0/p.rate).toString()+"ms")}
 var length by remember(clipId){mutableStateOf(Math.round(clip.frames*1000.0/p.rate).toString()+"ms")}
 var fromStart by remember(clipId){mutableStateOf(false)}
 val info=ClipDetails.describe(p,clipId)
 fun run(block:()->ClipDetails.Result){try{val r=block();if(r.project!==p)onApply(r.project);say(r.spoken)}catch(e:IllegalArgumentException){say(e.message ?: "That did not work")}catch(e:ArithmeticException){say("That time is too large")}}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Clip details")},text={Column(Modifier.verticalScroll(rememberScrollState())){
  SelectionContainer{Text(info)}
  TextButton(onClick={(ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Clip details",info));say("Copied all details of clip "+clipId)}){Text("Copy all details")}
  OutlinedTextField(value=start,onValueChange={start=it},singleLine=true,label={Text("Start on the track, seconds or milliseconds")})
  OutlinedTextField(value=length,onValueChange={length=it},singleLine=true,label={Text("Length, seconds or milliseconds")})
  Row(Modifier.semantics{contentDescription="Change length from the start, the end stays. "+(if(fromStart)"on" else "off")}){Checkbox(checked=fromStart,onCheckedChange={fromStart=it});Text("Change length from the start")}
  Text("By default the end is trimmed. Later clips follow the ripple setting. Speed never changes. Type 1.5 or 1.5s for seconds, 250ms for milliseconds.")
  Row{
   TextButton(onClick={run{ClipDetails.setStart(p,clipId,TypedTimes.parseFrames(start,p.rate,false),ripple,locked)}}){Text("Set start")}
   TextButton(onClick={run{ClipDetails.setLength(p,clipId,TypedTimes.parseFrames(length,p.rate,false),fromStart,ripple,locked)}}){Text("Set length")}
  }
 }},
 confirmButton={TextButton(onClick={run{val a=ClipDetails.setStart(p,clipId,TypedTimes.parseFrames(start,p.rate,false),ripple,locked)
  val b=ClipDetails.setLength(a.project,clipId,TypedTimes.parseFrames(length,p.rate,false),fromStart,ripple,locked);ClipDetails.Result(b.project,a.spoken+". "+b.spoken)};onDismiss()}){Text("Apply")}},
 dismissButton={TextButton(onClick=onDismiss){Text("Close")}})
}
