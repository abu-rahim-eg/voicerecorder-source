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

/** Everything about one clip in a copyable box, plus typed start and length, typed and spoken in hours, minutes,
 * seconds and hundredths. */
@Composable
internal fun ClipDetailsDialog(p:MultitrackProject,clipId:String,ripple:MultitrackEdits.Ripple,locked:Set<String>,onApply:(MultitrackProject)->Unit,say:(String)->Unit,onDismiss:()->Unit) {
 val ctx=LocalContext.current
 val clip=p.tracks.flatMap{it.clips}.firstOrNull{it.id==clipId}
 if(clip==null){onDismiss();return}
 var startMs by remember(clipId){mutableStateOf(Math.round(clip.position*1000.0/p.rate))}
 var lengthMs by remember(clipId){mutableStateOf(Math.round(clip.frames*1000.0/p.rate))}
 var fromStart by remember(clipId){mutableStateOf(false)}
 val info=ClipDetails.describe(p,clipId)
 fun run(block:()->ClipDetails.Result){try{val r=block();if(r.project!==p)onApply(r.project);say(r.spoken)}catch(e:IllegalArgumentException){say(e.message ?: "That did not work")}catch(e:ArithmeticException){say("That time is too large")}}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Clip details")},text={Column(Modifier.verticalScroll(rememberScrollState())){
  SelectionContainer{Text(info)}
  TextButton(onClick={(ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Clip details",info));say("Copied all details of "+SpokenRefs.clip(p,clipId))}){Text("Copy all details")}
  HundredthsField("Start on the track",startMs,{v->if(v<0L)"A start cannot be negative." else null},{startMs=it},say)
  HundredthsField("Length",lengthMs,{v->if(v<10L)"The shortest clip is one hundredth, ten milliseconds." else null},{lengthMs=it},say)
  Row(Modifier.semantics{contentDescription="Change length from the start, the end stays. "+(if(fromStart)"on" else "off")}){Checkbox(checked=fromStart,onCheckedChange={fromStart=it});Text("Change length from the start")}
  Text("By default the end is trimmed. Later clips follow the ripple setting. Speed never changes. Type four numbers: hours, minutes, seconds, then "+ClockFields.PLACE_WORD+".")
  Row{
   TextButton(onClick={run{ClipDetails.setStart(p,clipId,TrimPlan.msToFrames(startMs,p.rate),ripple,locked)}}){Text("Set start")}
   TextButton(onClick={run{ClipDetails.setLength(p,clipId,TrimPlan.msToFrames(lengthMs,p.rate),fromStart,ripple,locked)}}){Text("Set length")}
  }
 }},
 confirmButton={TextButton(onClick={run{val a=ClipDetails.setStart(p,clipId,TrimPlan.msToFrames(startMs,p.rate),ripple,locked)
  val b=ClipDetails.setLength(a.project,clipId,TrimPlan.msToFrames(lengthMs,p.rate),fromStart,ripple,locked);ClipDetails.Result(b.project,a.spoken+". "+b.spoken)};onDismiss()}){Text("Apply")}},
 dismissButton={TextButton(onClick=onDismiss){Text("Close")}})
}
