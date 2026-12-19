package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Split the selected clip at every pause, then optionally export the pieces as separate files. */
@Composable
internal fun PauseSplitDialog(project:MultitrackProject,clipId:String,opener:MultitrackSourceAccess.Opener,onUpdate:(MultitrackProject)->Unit,onDismiss:()->Unit){
 val context=LocalContext.current;val view=LocalView.current;val scope=rememberCoroutineScope()
 val savedDefaults=remember{Settings(context)}.pauseDefaults
 var pauseMs by remember{mutableStateOf(savedDefaults.pauseMs.toLong())};var thresholdText by remember{mutableStateOf(savedDefaults.thresholdDb.toString().removeSuffix(".0"))}
 var minMs by remember{mutableStateOf(savedDefaults.minPieceMs.toLong())};var padMs by remember{mutableStateOf(savedDefaults.paddingMs.toLong())}
 var keep by remember{mutableStateOf(true)}
 var levels by remember{mutableStateOf<DoubleArray?>(null)}
 var pieceIds by remember{mutableStateOf<List<String>>(emptyList())}
 var busy by remember{mutableStateOf(false)};var message by remember{mutableStateOf<String?>(null)};var job by remember{mutableStateOf<Job?>(null)}
 var baseText by remember{mutableStateOf(RenderOptions.defaultName(project.name))}
 var patternText by remember{mutableStateOf(PieceNames.DEFAULT_PATTERN)}
 var firstText by remember{mutableStateOf("1")};var digitsText by remember{mutableStateOf("0")}
 var folderText by remember{mutableStateOf(File(android.os.Environment.getExternalStorageDirectory(),"Studio Pro/Pieces").path)}
 var formats by remember{mutableStateOf(mapOf(FrozenFileExport.Format.WAV to 0))}
 var rate by remember{mutableStateOf(0)}
 fun say(t:String){message=t;view.announceForAccessibility(t)}
 fun params():PauseSplit.Params{
  val th=thresholdText.trim().toDoubleOrNull()
  require(th!=null){"Type a quiet threshold in decibels"}
  return PauseSplit.Params(pauseMs.toInt(),th,minMs.toInt(),padMs.toInt(),keep).also{it.validate()}
 }
 fun naming()=PieceNames.Naming(RenderOptions.cleanName(baseText,"Piece"),patternText,firstText.trim().toIntOrNull() ?: throw IllegalArgumentException("First number must be a whole number"),digitsText.trim().toIntOrNull() ?: throw IllegalArgumentException("Digits must be a whole number"))
 fun request(ids:List<String>)=PieceExport.Request(ids,File(folderText.trim()),naming(),formats.map{(f,q)->PieceExport.FormatChoice(f,q)}.sortedBy{it.format.ordinal},rate)
 suspend fun analyze():DoubleArray{
  levels?.let{return it}
  say("Analyzing the clip")
  val ctx=currentCoroutineContext();val l=withContext(Dispatchers.IO){PauseScan.levels(project,clipId,opener){!ctx.isActive}};levels=l;return l
 }
 fun guard(block:suspend ()->Unit){
  if(busy)return;busy=true
  job=scope.launch{try{block()}catch(e:CancellationException){say("Cancelled");throw e}catch(e:Exception){AppLog.error("Split at pauses",e);say(e.message ?: "The split failed. No reason was given.")}finally{busy=false}}
 }
 suspend fun doSplit():PauseSplit.Result{
  val l=analyze();val p=params();val segs=PauseSplit.plan(l,p)
  val r=PauseSplit.apply(project,clipId,segs){"c"+UUID.randomUUID().toString().replace("-","")}
  onUpdate(r.project);pieceIds=r.pieceIds
  say("Split into "+counted(r.pieceIds.size,"piece")+(if(r.removedPauses>0)", "+counted(r.removedPauses,"pause")+" removed" else "")+". Undo is available")
  return r
 }
 suspend fun doExport(ids:List<String>,p:MultitrackProject){
  val req=request(ids);PieceExport.validate(req)
  val ctx=currentCoroutineContext();val report=withContext(Dispatchers.IO){PieceExport.export(context,p,req,opener,{t->view.post{view.announceForAccessibility(t)}}){!ctx.isActive}}
  say("Exported "+counted(report.files.size,"file")+" to "+req.folder.absolutePath)
 }
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Split at pauses")},confirmButton={TextButton(onClick={if(busy)job?.cancel() else onDismiss()}){Text(if(busy)"Cancel" else "Close")}},text={
  Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState())){
   Text("Splits the selected clip wherever it is quiet for longer than the pause length. Source files are not changed. Undo is available. A very noisy room needs a threshold closer to zero.")
   HundredthsField("Pause length",pauseMs,{v->if(v<10L)"The shortest pause is one hundredth." else null},{pauseMs=it},{view.announceForAccessibility(it)})
   OutlinedTextField(value=thresholdText,onValueChange={thresholdText=it},enabled=!busy,singleLine=true,label={Text("Quiet threshold, dB, for example -45")})
   HundredthsField("Shortest piece",minMs,{v->if(v<10L)"The shortest piece is one hundredth." else null},{minMs=it},{view.announceForAccessibility(it)})
   HundredthsField("Padding kept around sound",padMs,{v->if(v<0L)"Padding cannot be negative." else null},{padMs=it},{view.announceForAccessibility(it)})
   Row(Modifier.fillMaxWidth().toggleable(value=keep,role=Role.Checkbox,enabled=!busy,onValueChange={keep=it})){Checkbox(checked=keep,onCheckedChange=null);Text("Keep the pauses. Off removes the pauses from the project")}
   TextButton(enabled=!busy,onClick={try{val p=params();Settings(context).pauseDefaults=p;say("Saved as your starting values: pause "+SpokenTime.length(p.pauseMs.toLong())+", threshold "+p.thresholdDb+" dB, shortest piece "+SpokenTime.length(p.minPieceMs.toLong())+", padding "+SpokenTime.length(p.paddingMs.toLong()))}catch(e:Exception){say(e.message ?: "Could not save")}}){Text("Save these as my starting values")}
   TextButton(enabled=!busy,onClick={val d=PauseSplit.Params();Settings(context).pauseDefaults=d;pauseMs=800L;thresholdText="-45";minMs=500L;padMs=100L;say("Starting values reset to "+SpokenTime.length(800L)+" pause, minus 45 dB, "+SpokenTime.length(500L)+" shortest piece and "+SpokenTime.length(100L)+" padding")}){Text("Reset starting values to the originals")}
   TextButton(enabled=!busy,onClick={guard{val l=analyze();val p=params();say(PauseSplit.describe(PauseSplit.plan(l,p),p))}}){Text("Preview count")}
   TextButton(enabled=!busy,onClick={guard{doSplit()}}){Text("Split the clip")}
   HorizontalDivider()
   Text("Export the pieces as separate files. Each piece keeps its own gain, fades and filters and its track gain, pan and filters. Master filters, sends and ducking are left out. New files only, nothing is replaced.")
   OutlinedTextField(value=folderText,onValueChange={folderText=it},enabled=!busy,singleLine=true,label={Text("Folder, full path")})
   OutlinedTextField(value=baseText,onValueChange={baseText=it},enabled=!busy,singleLine=true,label={Text("Name, used as {name}")})
   OutlinedTextField(value=patternText,onValueChange={patternText=it},enabled=!busy,singleLine=true,label={Text("Naming pattern, with {name} {track} {n} {count} {start}")})
   OutlinedTextField(value=firstText,onValueChange={firstText=it},enabled=!busy,singleLine=true,label={Text("First number")})
   OutlinedTextField(value=digitsText,onValueChange={digitsText=it},enabled=!busy,singleLine=true,label={Text("Digits in the number, 0 for automatic")})
   Text("Formats. Each chosen format gets its own file for every piece.")
   FrozenFileExport.Format.values().forEach{f->
    val on=formats.containsKey(f)
    Row(Modifier.fillMaxWidth().toggleable(value=on,role=Role.Checkbox,enabled=!busy,onValueChange={v->formats=if(v)formats+(f to RenderOptions.defaultQuality(f)) else formats-f})){Checkbox(checked=on,onCheckedChange=null);Text(f.label)}
    if(on && RenderOptions.qualities(f).isNotEmpty()){val q=formats.getValue(f);TextButton(enabled=!busy,onClick={formats=formats+(f to RenderOptions.nextQuality(f,q));say(RenderOptions.qualityLabel(f,formats.getValue(f)))}){Text("Quality for "+f.extension.uppercase()+": "+RenderOptions.qualityLabel(f,q)+". Press to change")}}
   }
   TextButton(enabled=!busy,onClick={rate=RenderOptions.nextRate(rate);say(RenderOptions.rateLabel(rate))}){Text("Sample rate: "+RenderOptions.rateLabel(rate))}
   TextButton(enabled=!busy && pieceIds.isNotEmpty(),onClick={guard{doExport(pieceIds,project)}}){Text("Export the "+counted(pieceIds.size,"piece"))}
   TextButton(enabled=!busy,onClick={guard{val r=doSplit();doExport(r.pieceIds,r.project)}}){Text("Split and export")}
   message?.let{Text(it)}
  }
 })
}
