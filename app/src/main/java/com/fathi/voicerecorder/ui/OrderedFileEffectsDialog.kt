package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Explicit offline list render. Output is a new recording; originals are never replaced. */
@Composable
internal fun OrderedFileEffectsDialog(recording:Recording,initialKinds:List<OrderedAudioEffects.Kind> = emptyList(),onDismiss:()->Unit,compressedSession:PrivateAudioEditing.Session?=null,compressedOriginal:Recording?=null,exportSupport:CompressedEditExport.Support?=null){
 val context=LocalContext.current;val scope=rememberCoroutineScope();val view=LocalView.current
 var progressText by remember{mutableStateOf<String?>(null)}
 var editSourceIdentity by remember{mutableStateOf<DraftJournal.Identity?>(null)}
 var panSolo by remember{mutableStateOf<Pair<String,PanRangeMute.Parameters>?>(null)}
 var editPlan by remember{mutableStateOf<AudioEditList?>(null)}
 var arrangementEditor by remember{mutableStateOf(false)}
 var previewOriginal by remember{mutableStateOf<DraftJournal.Identity?>(null)}
 var targetRate by remember{mutableStateOf(0)}
 var rateAccepted by remember{mutableStateOf(false)}
 var fileFormat by remember{mutableStateOf(FrozenFileExport.Format.WAV)}
 var precisionAccepted by remember{mutableStateOf(false)}
 var platformBitrate by remember{mutableStateOf(128)}
 var platformAvailable by remember{mutableStateOf<Set<FrozenFileExport.Format>>(emptySet())}
 var flacLevel by remember{mutableStateOf(5)}
 var backgroundExport by remember{mutableStateOf(true)}
 var exportJobsOpen by remember{mutableStateOf(false)}
 var snapshotName by remember{mutableStateOf("Snapshot")}
 var savedPlans by remember{mutableStateOf<List<File>?>(null)}
 var exportBitrate by remember{mutableStateOf(128)}
 var exportAccepted by remember{mutableStateOf(false)}
 var editorAudition by remember{mutableStateOf<OrderedAudioEffects?>(null)}
 var chain by remember{mutableStateOf(if(initialKinds.isEmpty())OrderedAudioEffects() else OrderedAudioEffects().add(initialKinds))}
 var audition by remember{mutableStateOf<OrderedEffectsAudition.Snapshot?>(null)}
 var matchedListening by remember{mutableStateOf(false)}
 var pairIndex by remember{mutableStateOf(0)}
 var inputInfo by remember{mutableStateOf<Pair<Int,Int>?>(null)}
 var editing by remember{mutableStateOf(true)}
 var busy by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf<String?>(null)}
 var preview by remember{mutableStateOf<File?>(null)}
 var job by remember{mutableStateOf<Job?>(null)}
 val root=remember{File(context.cacheDir,"file_chain_"+UUID.randomUUID()).apply{check(mkdirs())}}
 val previewCache=remember{AudioPreviewCache(root)}
 val regionalGainCache=remember{AudioRegionalGainCache(root)}
 val owner=remember{ProjectOperationOwner({try{DraftWorkspace.remove(root)}finally{compressedSession?.close()}},{AppLog.error("Filter list cleanup failed",it)})}
 LaunchedEffect(recording.file){try{
  val captured=withContext(Dispatchers.IO){val c=currentCoroutineContext();VerifiedWavSource.capture(recording.file){!c.isActive}}
  ensureActive();val input=captured.info;editSourceIdentity=captured.identity;editPlan=AudioEditList.whole(input.dataSize/input.frameSize);inputInfo=input.sampleRate to input.channels
 }catch(e:CancellationException){throw e}catch(e:Exception){status=e.message}}
 LaunchedEffect(inputInfo,platformBitrate,targetRate){val info=inputInfo;platformAvailable=if(info==null)emptySet() else withContext(Dispatchers.IO){setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS).filter{PlatformCompressedExport.available(if(it==FrozenFileExport.Format.AAC)PlatformExportContract.Codec.AAC else PlatformExportContract.Codec.OPUS,if(targetRate==0)info.first else targetRate,info.second,platformBitrate)}.toSet()}}
 DisposableEffect(Unit){onDispose{owner.dispose()}}

 fun auditionPlan(targetRoot:File,cancel:()->Boolean,fx:OrderedAudioEffects,progress:(String)->Unit={}):OrderedEffectsAudition.Snapshot {
  progress("Verifying source and preview cache")
  val plan=requireNotNull(editPlan){"Inspect source before preview"}
  val info=WavIO.read(recording.file)
  val identity=DraftJournal.identity(recording.file,cancel)
  check(identity==editSourceIdentity){"Editing source changed; reopen the file"}
  val cacheKey=previewCache.key(identity,info.sampleRate,info.channels,plan,fx)
  previewCache.find(cacheKey,targetRoot,cancel)?.let{return it}
  progress("Preparing arrangement. Original audio stays unchanged.")
  val arranged=File(targetRoot,"arrangement_"+UUID.randomUUID()+".wav")
  val before=DraftJournal.identity(recording.file,cancel)
  check(before==editSourceIdentity){"Editing source changed; reopen the file"}
  val converted=File(targetRoot,"source_float_"+UUID.randomUUID()+".wav")
  try{
   EqWavRender.render(recording.file,converted,EqSnapshot.capture(EqEngine()),cancel)
   plan.render(converted,arranged,cancel)
  }finally{converted.delete()}
  val result=OrderedEffectsAudition.renderWithProgress(context,arranged,targetRoot,fx,progress,cancel,if(targetRoot.canonicalFile==root.canonicalFile)regionalGainCache else null)
  check(DraftJournal.identity(recording.file,cancel)==before){"Original changed during preview"}
  previewCache.remember(cacheKey,result)
  return result
 }
 fun conversionPlanNow():ConversionPlan.Plan?{val info=inputInfo ?: return null;return ConversionPlan.plan(chain,info.first,info.second)}
 fun render(save:Boolean,sameFormat:Boolean=false){
  val token=owner.begin() ?: return;busy=true;status=null;progressText=null
  // The conversion is explained out loud before it runs: in full the first time in a session, one short line after that.
  val speechPlan=conversionPlanNow()
  val before=if(speechPlan==null)"" else ConversionPlan.spokenBefore(speechPlan)
  if(before.isNotBlank()){status=before;view.announceForAccessibility(before)}
  var pendingAnnouncement:Job?=null
  fun reportProgress(message:String){scope.launch{if(owner.current(token)){progressText=message;pendingAnnouncement?.cancel();pendingAnnouncement=launch{delay(800);if(owner.current(token))view.announceForAccessibility(message)}}}}
  val launch=scope.launch(start=CoroutineStart.LAZY){
   try{
    val snapshot=chain
    var exportsNote:String?=null
    val result=withContext(Dispatchers.IO){
     val c=currentCoroutineContext();val cancel={!c.isActive}
     if(!save){
      val identity=DraftJournal.identity(recording.file,cancel)
      val rendered=auditionPlan(root,cancel,snapshot,::reportProgress)
      check(DraftJournal.identity(recording.file,cancel)==identity){"Original changed during preview"}
      return@withContext Triple<File?,OrderedEffectsAudition.Snapshot?,DraftJournal.Identity?>(null,rendered,identity)
     }
     check(DraftJournal.identity(recording.file,cancel)==previewOriginal){"Source changed since arrangement preview; render again"}
     reportProgress("Verifying frozen preview before saving a separate copy")
     val frozen=requireNotNull(audition){"Render a preview before saving"}
     val codec=exportSupport?.codec
     val extension=if(sameFormat)requireNotNull(codec).extension else fileFormat.extension
     val original=compressedOriginal
     // A manual export is saved into Studio Pro/Exports by default. The folder is created here, on the first real
     // export, never when the window opens; when it cannot be written the earlier place is used and the reason is spoken.
     val exportsPlace=com.fathi.voicerecorder.StudioPro.exports()
     exportsNote=exportsPlace.reason
     if(exportsNote!=null)status=exportsNote
     val resultFolder=if(exportsPlace.reason==null)exportsPlace.dir else (original?.file?.parentFile ?: RecorderService.recordingsDir())
     val result=File(resultFolder,"Filtered_"+System.currentTimeMillis()+"_"+UUID.randomUUID()+"."+extension)
     compressedSession?.verify(cancel)
     if(!sameFormat && targetRate!=0 && targetRate!=inputInfo?.first)require(rateAccepted){"Confirm sample-rate conversion first"}
     if(!sameFormat && fileFormat.precisionLoss)require(precisionAccepted){"Review integer precision conversion before saving"}
     if(backgroundExport){
      if(sameFormat)require(exportAccepted){"Review lossy export and PCM16 precision before saving"}
      frozen.verify(cancel)
      val actualOriginal=original?.file ?: recording.file
      val prepared=AudioExportJobs.prepare(context.filesDir,frozen.pairs.first().result,DraftJournal.identity(actualOriginal,cancel),result,if(sameFormat)requireNotNull(codec).name else fileFormat.name,if(sameFormat)exportBitrate else if(fileFormat in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS,FrozenFileExport.Format.MP3))platformBitrate else flacLevel,cancel,targetRate=if(sameFormat)0 else targetRate)
      try{frozen.verify(cancel)}catch(t:Throwable){ResourceCleanup.afterFailure(t,{AudioExportJobs.remove(prepared)});throw t}
      return@withContext Triple<File?,OrderedEffectsAudition.Snapshot?,DraftJournal.Identity?>(prepared.directory,null,null)
     }
     if(sameFormat){
      require(exportAccepted){"Review lossy export and PCM16 precision before saving"}
      requireNotNull(compressedSession).export(result,cancel){staged,checkCancel->
       frozen.verify(checkCancel)
       reportProgress("Encoding the separate compressed result. No time estimate available.")
       CompressedEditExport.render(frozen.pairs.first().result,staged,requireNotNull(codec),exportBitrate,root,checkCancel)
       frozen.verify(checkCancel)
      }
     }else {frozen.verify(cancel);FrozenFileExport.renderAtRate(frozen.pairs.first().result,result,fileFormat,if(fileFormat in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS,FrozenFileExport.Format.MP3))platformBitrate else flacLevel,root,targetRate,cancel);frozen.verify(cancel)}
     Triple<File?,OrderedEffectsAudition.Snapshot?,DraftJournal.Identity?>(result,null,null)
    }
    ensureActive();if(!owner.current(token))return@launch
    if(save && backgroundExport){
     val queued=withContext(Dispatchers.IO){AudioExportJobs.read(requireNotNull(result.first))}
     try{AudioExportService.start(context,queued.id);status="Export queued. Closing the editor does not cancel it. See Export jobs / recovery."+(if(exportsNote==null)"" else " "+exportsNote)}catch(e:Exception){status="Job prepared but service could not start. Retry in Export jobs: "+e.message}
     view.announceForAccessibility(status);return@launch
    }
    pendingAnnouncement?.cancel()
    if(save){status="Saved separate result: "+result.first!!.name+". "+(if(exportsNote==null)"" else exportsNote+" ")+(if(sameFormat)"${exportSupport?.codec?.label}, $exportBitrate kbps, one lossy re-encode from PCM16 input. ${inputInfo?.first} Hz, ${inputInfo?.second} channels preserved. Original unchanged." else inputInfo?.let{ExportConversionNotice.describe(fileFormat,it.first,if(targetRate==0)it.first else targetRate,it.second,if(fileFormat in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS,FrozenFileExport.Format.MP3))platformBitrate else flacLevel)});view.announceForAccessibility(status)}else{audition=result.second;previewOriginal=result.third;pairIndex=0;preview=result.second!!.pairs.first().result;val done=if(speechPlan==null)"" else ConversionPlan.spokenAfter(speechPlan);status="Full-quality frozen preview ready. Exact session-cache reuse is allowed only for verified matching decisions. Original unchanged."+(if(done.isBlank())"" else " "+done);view.announceForAccessibility(status)}
   }catch(e:CancellationException){if(owner.current(token))view.announceForAccessibility("Processing cancelled");throw e}catch(e:Exception){val reason=e.message ?: "Unknown error";view.announceForAccessibility(if(!save && speechPlan!=null && speechPlan.needsConversion)speechPlan.failureExplanation(reason) else "Processing failed. "+reason);AppLog.error("Ordered file effects failed",e);status=e.message ?: "Filter operation failed"}finally{pendingAnnouncement?.cancel();if(owner.current(token))busy=false}
  }
  job=launch;launch.invokeOnCompletion{owner.complete(token)};owner.attach(token){launch.cancel()};launch.start()
 }
 AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("File filter list")},text={Column(Modifier.heightIn(max=560.dp)){
 Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
  Text(recording.name);Text(counted(chain.items.size,"filter")+". Rendered preview, not live processing. Save creates a separate result. Time-changing comparisons use separate timelines.")
  Text("Regional reuse: exact fixed-gain PCM blocks only, up to 256 blocks, 64 MiB per window. Stateful/model/EQ/dynamics/global-statistics tools rerender fully; no guessed warm-up or reduced-quality substitution.")
  Text("Cache index: up to 3 full-quality decisions, 256 MiB. This is not a total temporary disk limit. Other previews stay until close to protect playback. No reduced-quality export substitution.")
  Text("Arrangement: "+(editPlan?.segments?.size ?: 0)+" source segments. Arrangement is rendered before this filter list.")
  TextButton(enabled=!busy && editPlan!=null,onClick={arrangementEditor=true}){Text("Split / trim / delete / reorder without rewriting source")}
  OutlinedTextField(value=snapshotName,onValueChange={snapshotName=it},enabled=!busy,singleLine=true,label={Text("Private snapshot name")})
  Text("Named decisions only, no audio embedded. Up to 200 snapshots, 32 MiB. No automatic deletion. Original is required.")
  TextButton(enabled=!busy && editPlan!=null,onClick={
   val token=owner.begin()
   if(token!=null){busy=true;val task=scope.launch(start=CoroutineStart.LAZY){try{
    val name=withContext(Dispatchers.IO){val c=currentCoroutineContext();val cancel={!c.isActive}
     compressedSession?.verify(cancel)
     val original=compressedOriginal?.file ?: recording.file
     val info=WavIO.read(recording.file)
     val value=AudioEditListFile.Decisions(DraftJournal.identity(original,cancel),info.sampleRate,info.channels,requireNotNull(editPlan),chain)
     val folder=File(context.filesDir,"audio_edit_decisions").apply{check(isDirectory || mkdirs())}
     AudioDecisionSnapshots.save(folder,snapshotName,value).name
    };status="Saved private project decisions: "+name+". No audio embedded; original needed to reopen."
   }catch(e:CancellationException){throw e}catch(e:Exception){status=e.message}finally{if(owner.current(token))busy=false}}
    job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
   }
  }){Text("Save arrangement and filter project decisions")}
  TextButton(enabled=!busy,onClick={
   val folder=File(context.filesDir,"audio_edit_decisions")
   savedPlans=folder.listFiles()?.filter{it.isFile && it.extension=="ved"}?.sortedByDescending{it.lastModified()}?.take(200) ?: emptyList()
  }){Text("Open saved decisions for this original")}
  TextButton(enabled=!busy,onClick={editing=true}){Text("Edit ordered filter list")}
  TextButton(enabled=!busy,onClick={render(false)}){Text("Render list preview")}
  TextButton(enabled=!busy,onClick={val p=conversionPlanNow();val text=if(p==null)"" else ConversionPlan.spokenAgain(p);if(text.isNotBlank()){status=text;view.announceForAccessibility(text)}}){Text("Hear the full conversion explanation again")}
  audition?.let{snapshot->
   snapshot.reports.forEach{Text(it)}
   val pair=snapshot.pairs[pairIndex]
   Text(pair.label)
   TextButton(enabled=!busy && !matchedListening,onClick={matchedListening=true}){Text("Open A/B level-matched listening")}
   if(matchedListening)key(snapshot,pairIndex){MatchedListeningPanel(pair){matchedListening=false}}
   Row{
    TextButton(enabled=!busy && !matchedListening && pairIndex>0,onClick={pairIndex--;preview=snapshot.pairs[pairIndex].result}){Text("Previous stage")}
    TextButton(enabled=!busy && !matchedListening && pairIndex<snapshot.pairs.lastIndex,onClick={pairIndex++;preview=snapshot.pairs[pairIndex].result}){Text("Next stage")}
   }
   Row{
    TextButton(enabled=!busy,onClick={matchedListening=false;preview=pair.input}){Text("Stage input")}
    TextButton(enabled=!busy,onClick={matchedListening=false;preview=pair.result}){Text("Stage result")}
    TextButton(enabled=!busy && pair.aligned,onClick={
     val token=owner.begin()
     if(token!=null){busy=true;val task=scope.launch(start=CoroutineStart.LAZY){try{
      val file=withContext(Dispatchers.IO){val c=currentCoroutineContext();File(root,UUID.randomUUID().toString()+".wav").also{OrderedEffectsAudition.difference(pair,it){!c.isActive}}}
      ensureActive();if(owner.current(token))preview=file
     }catch(e:CancellationException){throw e}catch(e:Exception){status=e.message}finally{if(owner.current(token))busy=false}}
      job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
     }
    }){Text("Difference")}
   }
   if(!pair.aligned)Text("Time changed. Input and result have separate timelines. Difference is unavailable.")
  }
  if(compressedSession!=null){
   Text("Private decoded working copy. Original compressed file unchanged. No WAV working file is added to the library. Temporary previews are removed after closing.")
   Text(exportSupport?.reason ?: "Inspecting export support")
   exportSupport?.codec?.let{codec->
    Text("Same-format Save makes one new lossy generation using PCM16 input, losing precision versus float editing. No metadata/artwork copying, original bitrate recovery or certified exact delay/padding round trip. No hidden gain: overrange output is refused. Set explicit normalization/limiter before rendering if needed.")
    val rates=if(codec==CompressedEditExport.Codec.MP3)inputInfo?.first?.let{Mp3WavExport.bitrates(it)} ?: emptyList() else if(inputInfo?.first in listOf(44100,48000))listOf(64,96,128,160,192) else emptyList()
    rates.forEach{value->TextButton(enabled=!busy,onClick={exportBitrate=value;exportAccepted=false}){Text((if(value==exportBitrate)"Selected: " else "")+value+" kbps")}}
    Text("Same-format output: ${codec.label}, $exportBitrate kbps, ${inputInfo?.first} Hz, ${inputInfo?.second} channels preserved. This button ignores the separate format/rate controls below.")
    BypassControl("I accept lossy re-encoding and PCM16 precision for this new copy",exportAccepted,!busy){exportAccepted=it}
    TextButton(enabled=!busy && audition!=null && exportAccepted && exportBitrate in rates,onClick={render(true,true)}){Text("Save edited "+codec.label+" copy")}
    if(rates.isEmpty())Text("This decoded sample rate has no supported same-format exporter here. Choose WAV explicitly or prepare another rate separately.")
   }
  }
  Text("File export format. Highest retained precision first. WAV/FLAC at equal integer depth have equal PCM quality. Lossy quality also depends on bitrate/content, not only format order.")
  Text("Output sample rate: "+(inputInfo?.first?.toString() ?: "inspecting")+" Hz source. Output channels: "+(inputInfo?.second?.let{if(it==2)"Stereo, 2 channels" else "Mono, 1 channel"} ?: "inspecting")+". Channels are preserved; selected rate conversion is shown below.")
  listOf(0,16000,44100,48000).forEach{value->TextButton(enabled=!busy,onClick={targetRate=value;rateAccepted=false;precisionAccepted=false}){Text((if(targetRate==value)"Selected: " else "")+if(value==0)"Keep original sample rate" else "Output $value Hz, preserve channels")}}
  if(targetRate!=0 && targetRate!=inputInfo?.first)BypassControl("I confirm sample-rate conversion; stereo stays stereo",rateAccepted,!busy){rateAccepted=it}
  inputInfo?.let{info->Text(ExportConversionNotice.describe(fileFormat,info.first,if(targetRate==0)info.first else targetRate,info.second,if(fileFormat in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS,FrozenFileExport.Format.MP3))platformBitrate else flacLevel))}
  FrozenFileExport.Format.values().forEach{format->TextButton(enabled=!busy && (format !in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS) || format in platformAvailable),onClick={fileFormat=format;precisionAccepted=false}){Text((if(fileFormat==format)"Selected: " else "")+format.label)}}
  Text("Selected bit depth: "+when(fileFormat){FrozenFileExport.Format.WAV->"32-bit float";FrozenFileExport.Format.WAV24,FrozenFileExport.Format.FLAC24->"24-bit integer";FrozenFileExport.Format.WAV16,FrozenFileExport.Format.FLAC16->"16-bit integer";else->"Lossy codec, 16-bit encoder input; output has no selectable PCM bit depth"})
  if(fileFormat.precisionLoss){
   Text("Integer output is explicit quantization without dither or hidden gain. FLAC is lossless relative to the selected integer PCM depth, not the float preview. Overrange/nonfinite audio is refused. This does not increase source detail.")
   BypassControl("I accept integer precision conversion and lossy encoding when selected",precisionAccepted,!busy){precisionAccepted=it}
  }
  if(FrozenFileExport.Format.AAC !in platformAvailable)Text("AAC/M4A unavailable for this phone encoder, current rate/channels and selected bitrate.")
  if(FrozenFileExport.Format.OPUS !in platformAvailable)Text("Opus/Ogg unavailable for this phone encoder, current rate/channels and selected bitrate. This route needs 48000 Hz input.")
  Text("AAC/M4A and Opus/Ogg are enabled only when this device declares an encoder for the selected output rate, preserved channels and bitrate. Opus route requires 48 kilohertz. No sample-exact delay/padding guarantee, original bitrate or metadata preservation.")
  if(fileFormat in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS,FrozenFileExport.Format.MP3)){
   (if(fileFormat==FrozenFileExport.Format.MP3)inputInfo?.first?.let{Mp3WavExport.bitrates(if(targetRate==0)it else targetRate)} ?: emptyList() else listOf(32,48,64,96,128,160,192,256,320)).forEach{value->TextButton(enabled=!busy,onClick={platformBitrate=value;precisionAccepted=false}){Text((if(value==platformBitrate)"Selected: " else "")+value+" kbps")}}
  }
  if(fileFormat in setOf(FrozenFileExport.Format.FLAC16,FrozenFileExport.Format.FLAC24)){
   Text("FLAC compression 0 to 8 changes size/speed, not integer PCM quality. 16 and 24-bit FLAC uses bundled free libFLAC with lossless verification. Float is explicitly quantized to the selected depth.")
   Row{TextButton(enabled=!busy && flacLevel>0,onClick={flacLevel--}){Text("Less compression")};Text("Level $flacLevel");TextButton(enabled=!busy && flacLevel<8,onClick={flacLevel++}){Text("More compression")}}
  }
  BypassControl("Background export from durable frozen input",backgroundExport,!busy){backgroundExport=it}
  Text("Background mode copies the frozen input into private job storage before starting. Up to 3 jobs, 1 GiB. Interrupted exports require explicit retry from the beginning. No partial recording is published. Foreground notification has Cancel. Initial staging still needs this window open.")
  TextButton(onClick={exportJobsOpen=true}){Text("Export jobs / recovery")}
  TextButton(enabled=!busy && (fileFormat!=FrozenFileExport.Format.MP3 || platformBitrate in (inputInfo?.first?.let{Mp3WavExport.bitrates(if(targetRate==0)it else targetRate)} ?: emptyList())) && (targetRate==0 || targetRate==inputInfo?.first || rateAccepted) && audition!=null && (!fileFormat.precisionLoss || precisionAccepted) && (fileFormat !in setOf(FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS) || fileFormat in platformAvailable),onClick={render(true)}){Text("Save separate "+fileFormat.label+" result")}
  if(busy)progressText?.let{Text(it)}
  if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel processing")}
  status?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  }
  if(!editing && !matchedListening){
   Text("Loudness target: "+if(preview!=null)"current rendered result" else "original input")
   LoudnessSummaryControl(preview ?: recording.file,!busy)
   FilePreviewPlayer(preview ?: recording.file)
  }
 }},confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("Close")}})
 if(exportJobsOpen)AudioExportJobsDialog{exportJobsOpen=false}
 if(editing)OrderedEffectsEditor("Filters: "+recording.name,chain,onApply={chain=it;preview=null;audition=null;editing=false},onDismiss={editing=false},rate=inputInfo?.first,channels=inputInfo?.second,transport={FilePreviewPlayer(recording.file)},onAudition={editorAudition=it},onPanSolo={label,p->panSolo=label to p})
 if(arrangementEditor)editPlan?.let{plan->AudioEditListDialog(plan,inputInfo?.first ?: 48000,onApply={editPlan=it;audition=null;preview=null;previewOriginal=null;arrangementEditor=false},onDismiss={arrangementEditor=false},persistentSource=(compressedSession?.source ?: editSourceIdentity)?.let{source->AudioArrangementJournal.Source(source,inputInfo?.first ?: 48000,inputInfo?.second ?: 1,plan.sourceFrames)})}
 savedPlans?.let{files->AlertDialog(onDismissRequest={savedPlans=null},title={Text("Open saved audio decisions")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){
  Text("Only a matching original identity, decoded rate/channels and source length can reopen here. No automatic relinking.")
  if(files.isEmpty())Text("No saved audio decisions")
  files.forEach{file->TextButton(enabled=!busy,onClick={
   val token=owner.begin()
   if(token!=null){busy=true;val task=scope.launch(start=CoroutineStart.LAZY){try{
    val value=withContext(Dispatchers.IO){
     val c=currentCoroutineContext();val cancel={!c.isActive}
     val value=AudioEditListFile.read(file);val original=compressedOriginal?.file ?: recording.file;val info=WavIO.read(recording.file)
     check(DraftJournal.identity(original,cancel)==value.original){"Saved original does not match this file"}
     check(DraftJournal.identity(recording.file,cancel)==editSourceIdentity){"Editing source changed"}
     check(value.rate==info.sampleRate && value.channels==info.channels && value.edits.sourceFrames==info.dataSize/info.frameSize){"Decoded timeline differs; decisions not applied"}
     value
    };ensureActive();if(owner.current(token)){editPlan=value.edits;chain=value.filters;audition=null;preview=null;previewOriginal=null;savedPlans=null;status="Saved decisions opened. Render preview again."}
   }catch(e:CancellationException){throw e}catch(e:Exception){status=e.message}finally{if(owner.current(token))busy=false}}
    job=task;task.invokeOnCompletion{owner.complete(token)};owner.attach(token){task.cancel()};task.start()
   }
  }){Text(AudioDecisionSnapshots.title(file)+". "+file.name)}}
 }},confirmButton={TextButton(onClick={savedPlans=null}){Text("Close")}})}
 editorAudition?.let{fx->FilterAuditionDialog(render={root,cancel->auditionPlan(root,cancel,fx)},onDismiss={editorAudition=null})}
 panSolo?.let{(label,p)->PanRangeSoloDialog(recording.file,label,p){panSolo=null}}
}
