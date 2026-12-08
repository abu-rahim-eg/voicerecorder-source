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
 var pauseText by remember{mutableStateOf(String.format(java.util.Locale.US,"%.3f",savedDefaults.pauseMs/1000.0).trimEnd('0').trimEnd('.'))};var thresholdText by remember{mutableStateOf(savedDefaults.thresholdDb.toString().removeSuffix(".0"))}
 var minText by remember{mutableStateOf(String.format(java.util.Locale.US,"%.3f",savedDefaults.minPieceMs/1000.0).trimEnd('0').trimEnd('.'))};var padText by remember{mutableStateOf(savedDefaults.paddingMs.toString())}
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
  val pause=pauseText.trim().toDoubleOrNull();val th=thresholdText.trim().toDoubleOrNull();val min=minText.trim().toDoubleOrNull();val pad=padText.trim().toIntOrNull()
  require(pause!=null && th!=null && min!=null && pad!=null){"Type numbers in every field"}
  return PauseSplit.Params(Math.round(pause*1000).toInt(),th,Math.round(min*1000).toInt(),pad,keep).also{it.validate()}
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
  job=scope.launch{try{block()}catch(e:CancellationException){say("Cancelled");throw e}catch(e:Exception){AppLog.error("Split at pauses",e);say(e.message ?: e.javaClass.simpleName)}finally{busy=false}}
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
   OutlinedTextField(value=pauseText,onValueChange={pauseText=it},enabled=!busy,singleLine=true,label={Text("Pause length, seconds")})
   OutlinedTextField(value=thresholdText,onValueChange={thresholdText=it},enabled=!busy,singleLine=true,label={Text("Quiet threshold, dB, for example -45")})
   OutlinedTextField(value=minText,onValueChange={minText=it},enabled=!busy,singleLine=true,label={Text("Shortest piece, seconds")})
   OutlinedTextField(value=padText,onValueChange={padText=it},enabled=!busy,singleLine=true,label={Text("Padding kept around sound, milliseconds, used when pauses are removed")})
   Row(Modifier.fillMaxWidth().toggleable(value=keep,role=Role.Checkbox,enabled=!busy,onValueChange={keep=it})){Checkbox(checked=keep,onCheckedChange=null);Text("Keep the pauses. Off removes the pauses from the project")}
   TextButton(enabled=!busy,onClick={try{val p=params();Settings(context).pauseDefaults=p;say("Saved as your starting values: pause "+String.format(java.util.Locale.US,"%.3f",p.pauseMs/1000.0)+" seconds, threshold "+p.thresholdDb+" dB, shortest piece "+String.format(java.util.Locale.US,"%.3f",p.minPieceMs/1000.0)+" seconds, padding "+p.paddingMs+" milliseconds")}catch(e:Exception){say(e.message ?: "Could not save")}}){Text("Save these as my starting values")}
   TextButton(enabled=!busy,onClick={val d=PauseSplit.Params();Settings(context).pauseDefaults=d;pauseText="0.8";thresholdText="-45";minText="0.5";padText="100";say("Starting values reset to 0.8 seconds, minus 45 dB, 0.5 seconds and 100 milliseconds")}){Text("Reset starting values to the originals")}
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
