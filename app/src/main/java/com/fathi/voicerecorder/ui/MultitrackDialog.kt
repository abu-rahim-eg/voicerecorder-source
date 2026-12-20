package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.provider.OpenableColumns
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** First explicit project window. No automatic playback or source copying. */
@Composable
internal fun MultitrackDialog(recordings:List<Recording>,initialLinked:LinkedAudioLibrary.Entry?=null,initialProject:MultitrackProject?=null,onDismiss:()->Unit) {

 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val accessibilityView=androidx.compose.ui.platform.LocalView.current
 var selectedCommands by remember{mutableStateOf(false)}
 var selection by remember{mutableStateOf(MultitrackEdits.Selection())}
 var movementStep by remember{mutableStateOf(TimelineMovement.Step(10,TimelineMovement.Unit.MILLISECONDS))}
 var movementLocks by remember{mutableStateOf<Set<String>>(emptySet())}
 var movementReference by remember{mutableStateOf(0L)}
 val directory=remember {File(context.cacheDir,"multitrack_"+UUID.randomUUID()).apply{check(mkdirs())}}
 var project by remember{mutableStateOf(initialProject)}
 val movementRipple=project?.ripple ?: MultitrackEdits.Ripple.ALL
 var importTrack by remember{mutableStateOf<String?>(null)}
 var pendingUris by remember{mutableStateOf<List<android.net.Uri>>(emptyList())}
 /** The saved choice for several files imported at once. One after another on one track unless he switched it. */
 var importMode by remember{mutableStateOf(if(Settings(context).multitrackImportOwnTracks)MultitrackImport.Mode.OWN_TRACKS else MultitrackImport.Mode.ONE_AFTER_ANOTHER)}
 var renameFor by remember{mutableStateOf<String?>(null)}
 var trackPanel by remember{mutableStateOf<String?>(null)}
 var trackListen by remember{mutableStateOf<String?>(null)}
 var copiedTrack by remember{mutableStateOf<TrackPanel.Settings?>(null)}
 var renameText by remember{mutableStateOf("")}
 var timelineClip by remember{mutableStateOf<String?>(null)}
 var timeline by remember{mutableStateOf(false)}
 var savedBaseline by remember{mutableStateOf<MultitrackProject?>(null)}
 var closeRequested by remember{mutableStateOf(false)}
 var history by remember{mutableStateOf<List<MultitrackProject?>>(emptyList())}
 var redoStack by remember{mutableStateOf<List<MultitrackProject?>>(emptyList())}
 var helpOpen by remember{mutableStateOf(false)}
 var groupsOpen by remember{mutableStateOf(false)}
 var duckingOpen by remember{mutableStateOf(false)}
 var sendsOpen by remember{mutableStateOf(false)}
 var edgesClip by remember{mutableStateOf<String?>(null)}
 var detailsClip by remember{mutableStateOf<String?>(null)}
 var panelClip by remember{mutableStateOf<String?>(null)}
 var gotoOpen by remember{mutableStateOf(false)};var gotoMs by remember{mutableStateOf(0L)}
 var shiftOpen by remember{mutableStateOf(false)};var shiftText by remember{mutableStateOf("1")}
 var insertOpen by remember{mutableStateOf(false)};var insertPush by remember{mutableStateOf(true)}
 var loopClipId by remember{mutableStateOf<String?>(null)};var loopRange by remember{mutableStateOf<ClipLoop.Range?>(null)}
 var groupName by remember{mutableStateOf("")}
 var nudgeOpen by remember{mutableStateOf(false)}
 var nudgeText by remember{mutableStateOf("")}
 var silenceOpen by remember{mutableStateOf(false)}
 var dupOpen by remember{mutableStateOf(false)}
 var joinOpen by remember{mutableStateOf(false)};var joinMs by remember{mutableStateOf(50L)};var joinEqual by remember{mutableStateOf(true)}
 var gapOpen by remember{mutableStateOf(false)};var gapMs by remember{mutableStateOf(500L)}
 var bounceId by remember{mutableStateOf<String?>(null)}
 var pauseClipId by remember{mutableStateOf<String?>(null)}
 var commandsOpen by remember{mutableStateOf(false)}
 var silenceMs by remember{mutableStateOf(1000L)}
 var selectTimesOpen by remember{mutableStateOf(false)}
 var selStartMs by remember{mutableStateOf(0L)}
 var selEndMs by remember{mutableStateOf(1000L)}
 val hub=remember{MultitrackCommands.Hub()}
 fun hubEdges()=hub.loopEdges()
 var preview by remember{mutableStateOf<File?>(null)}
 var previewPlain by remember{mutableStateOf<File?>(null)}
 var abPlain by remember{mutableStateOf(false)}
 var resumeMs by remember{mutableStateOf(0L)}
 var previewLabel by remember{mutableStateOf("mixed, with filters")}
 var bypassPick by remember{mutableStateOf(false)}
 var relinkId by remember{mutableStateOf<String?>(null)}
 var relinkProposal by remember{mutableStateOf<MultitrackRelink.Proposal?>(null)}
 var removeDecision by remember{mutableStateOf<Pair<String,String>?>(null)}
 var eqAudition by remember{mutableStateOf<Triple<MultitrackProject,MultitrackEffectsRender.Target,EqSnapshot>?>(null)}
 var filterAudition by remember{mutableStateOf<Triple<MultitrackProject,MultitrackEffectsRender.Target,OrderedAudioEffects>?>(null)}
 var filterInitial by remember{mutableStateOf<OrderedAudioEffects.Kind?>(null)}
 var addEffectFor by remember{mutableStateOf<Pair<String,String?>?>(null)}
 var customizeTrack by remember{mutableStateOf<String?>(null)}
 val quickStore=remember{QuickFiltersStore(context)}
 var filterEdit by remember{mutableStateOf<Pair<String,String?>?>(null)}
 var eqEdit by remember{mutableStateOf<Triple<String,String?,EqEngine>?>(null)}
 var exportTarget by remember{mutableStateOf<File?>(null)}
 var renderOpen by remember{mutableStateOf(false)}
 var saveOpen by remember{mutableStateOf(false)}
 var folderList by remember{mutableStateOf<List<File>?>(null)}
 var autoSpec by remember{mutableStateOf<Pair<String,ProjectSaveOptions.Choice>?>(null)}
 val latestProject by rememberUpdatedState(project)
 var recoveryEntries by remember{mutableStateOf<ProjectDraftRecovery.Inspection?>(null)}
 var saved by remember{mutableStateOf<List<MultitrackProjectLibrary.Entry>?>(null)}
 var sourceStatus by remember{mutableStateOf<List<MultitrackSources.Inspection>?>(null)}
 var choose by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 var issue by remember{mutableStateOf<String?>(null)}
 var status by remember{mutableStateOf("Choose a WAV recording to start a project. Sources stay in their original locations.")}
 var job by remember{mutableStateOf<Job?>(null)}
 val opener=remember(context){MultitrackSourceAccess.documents(context.contentResolver)}
 val resolver=remember(opener){MultitrackSourceAccess.resolver(opener)}
 val recovery=remember(context){ProjectDraftRecovery(File(context.filesDir,"multitrack_recovery"))}
 val operationOwner=remember{ProjectOperationOwner({DraftWorkspace.remove(directory)},{error->AppLog.error("Multitrack ownership cleanup failed",error)})}
 DisposableEffect(Unit){onDispose{operationOwner.dispose()}}
 fun update(value:MultitrackProject){redoStack=emptyList();history=(history+listOf(project)).takeLast(20);project=value;preview=null;previewPlain=null;abPlain=false;sourceStatus=null;status="Project changed. Render preview to hear current settings.";issue=null}
 /** Sets the line at the bottom of the window and says it. That line is not a live region, so a save, a render or an
  * opened project would otherwise finish in silence and he would only see it if he went looking for it. */
 fun sayStatus(text:String){status=text;accessibilityView.announceForAccessibility(text)}
 fun chooseSelection(value:MultitrackEdits.Selection){selection=value;movementReference=project?.durationFrames ?: 0L}
 fun moveSelection(value:MultitrackEdits.Selection,delta:Long,ripple:MultitrackEdits.Ripple,tolerance:Long?):TimelineMovement.Report? {
  return try{
   val p=requireNotNull(project);val moved=TimelineMovement.apply(p,value,delta,ripple,movementLocks,tolerance,movementReference,if(tolerance!=null)hubEdges() else emptyList())
   val report=moved.report
   if(report.deltaFrames!=0L)update(moved.project)
   status="Moved "+SpokenTime.positionFromMilliseconds(Math.round(report.deltaMilliseconds))+". New start "+SpokenTime.positionFromMilliseconds(Math.round(report.startMilliseconds))+". Ripple "+MultitrackEdits.spoken(ripple)+"."
   report
  }catch(e:Exception){issue=e.message ?: "Movement refused";accessibilityView.announceForAccessibility(issue);null}
 }
 fun dragTrack(id:String)=if(id in selection.tracks)selection else MultitrackEdits.Selection(tracks=setOf(id))
 fun dragClip(id:String)=if(id in selection.clips || project?.tracks?.any{it.id in selection.tracks && it.clips.any{c->c.id==id}}==true)selection else MultitrackEdits.Selection(clips=setOf(id))
 fun dragStep(value:MultitrackEdits.Selection,direction:Int){
  if(selection!=value)chooseSelection(value)
  val p=project ?: return;val frames=movementStep.frames(p.rate)
  moveSelection(value,if(direction<0)-frames else frames,movementRipple,null)?.let{r->accessibilityView.announceForAccessibility("Moved "+SpokenTime.positionFromMilliseconds(Math.round(r.deltaMilliseconds))+", "+Math.round(r.percentage ?: 0.0)+" percent of reference project. New position "+SpokenTime.positionFromMilliseconds(Math.round(r.startMilliseconds)))}
 }
 fun redo(){if(redoStack.isNotEmpty()){history=(history+listOf(project)).takeLast(20);project=redoStack.last();redoStack=redoStack.dropLast(1);preview=null;sourceStatus=null;issue=null;sayStatus("Change redone. Render preview again.")}}
 fun undo(){if(history.isNotEmpty()){redoStack=(redoStack+listOf(project)).takeLast(20);project=history.last();history=history.dropLast(1);preview=null;sourceStatus=null;issue=null;sayStatus("Previous project decisions restored. Render preview again.")}}
 LaunchedEffect(project){
  val p=project
  if(p==null){selection=MultitrackEdits.Selection();movementLocks=emptySet()}
  else {selection=selection.copy(tracks=selection.tracks.filter{a->p.tracks.any{it.id==a}}.toSet(),clips=selection.clips.filter{a->p.tracks.any{t->t.clips.any{it.id==a}}}.toSet());movementLocks=movementLocks.filter{a->p.tracks.any{it.id==a}}.toSet()}
 }
 LaunchedEffect(project,loopClipId){
  val id=loopClipId;val p=project
  if(id!=null && p!=null){
   val r=ClipLoop.rangeOrNull(p,id)
   if(r==null){hub.clipLoop(null,false);loopClipId=null;loopRange=null;accessibilityView.announceForAccessibility("Clip loop off, the clip is gone or too short")}
   else if(r!=loopRange){hub.clipLoop(r,false);loopRange=r;accessibilityView.announceForAccessibility("Loop now "+ClockFields.speak(Math.round(r.start.toDouble()*1000/p.rate))+" to "+ClockFields.speak(Math.round(r.end.toDouble()*1000/p.rate)))}
  }
 }
 // The conversion is explained out loud before a render: in full the first time in a session, one short line after.
 fun speakConversion(p:MultitrackProject){val text=ConversionPlan.projectSpokenBefore(MultitrackEffectsRender.conversionPlans(p),p.rate);if(text.isNotBlank())sayStatus(text)}
 fun perform(action:suspend ()->Unit) {
  val token=operationOwner.begin() ?: return
  busy=true;issue=null
  val launched=scope.launch(start=CoroutineStart.LAZY){
   try{action()}catch(e:CancellationException){throw e}catch(e:Exception){AppLog.error("Multitrack operation failed",e);if(operationOwner.current(token))issue=e.message ?: "Project operation failed"}
   finally{if(operationOwner.current(token))busy=false}
  }
  job=launched
  launched.invokeOnCompletion{operationOwner.complete(token)}
  operationOwner.attach(token){launched.cancel()}
  launched.start()
 }
 LaunchedEffect(initialLinked?.uri){
  val selected=initialLinked
  if(selected!=null)perform{
   val added=withContext(Dispatchers.IO){MultitrackAddSource.add(null,selected.uri.toString(),selected.name,resolver){!isActive}}
   currentCoroutineContext().ensureActive();update(added);sayStatus("Linked WAV opened in place. Existing file or folder read permission is used; no copy or move.")
  }
 }
 fun requestClose(){if(!busy){if(project!=savedBaseline)closeRequested=true else onDismiss()}}
 if(closeRequested)AlertDialog(onDismissRequest={closeRequested=false},title={Text("Close with unsaved project decisions?")},text={Text("Unsaved changes in this window will be lost. Saved project versions and original audio are not deleted. Return and save project decisions to keep the current edits.")},confirmButton={TextButton(onClick={closeRequested=false;onDismiss()}){Text("Discard unsaved decisions and close")}},dismissButton={TextButton(onClick={closeRequested=false}){Text("Return to project")}})
 val externalPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null && !busy)perform{
  val current=project
  val next=withContext(Dispatchers.IO){
   val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{cursor->
    if(cursor.moveToFirst())cursor.getString(0)else null
   } ?: "External WAV"
   val added=MultitrackAddSource.add(current,uri.toString(),name,resolver){!isActive}
   currentCoroutineContext().ensureActive()
   context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
   added
  }
  currentCoroutineContext().ensureActive();update(next)
  sayStatus("External WAV attached read-only in its original location. Keep its document permission and source available.")
 }}
 val multiPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty() && !busy)pendingUris=uris}
 val insertPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty() && !busy){
  insertOpen=false;val before=project
  if(before!=null){val sel=selection;val at=hub.cursor();val push=insertPush;perform{
   val names=ArrayList<String>()
   val next=withContext(Dispatchers.IO){
    var current:MultitrackProject?=before
    for(uri in uris){
     val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{cursor->if(cursor.moveToFirst())cursor.getString(0)else null} ?: "External file"
     current=MultitrackAddSource.add(current,uri.toString(),name,resolver){!isActive};names.add(MultitrackImport.clean(name))
     currentCoroutineContext().ensureActive()
     context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    current
   }
   currentCoroutineContext().ensureActive()
   val r=InsertFile.place(before,requireNotNull(next),InsertFile.targetTrack(before,sel),at,push,{"c"+UUID.randomUUID().toString().replace("-","")},movementLocks)
   update(r.project);chooseSelection(MultitrackEdits.Selection(clips=r.clipIds.toSet()));hub.moveCursor(r.end)
   sayStatus(InsertFile.speak(r,names,before.rate))
  }}
 }}
 fun importPicked(mode:MultitrackImport.Mode){
  val uris=pendingUris;val target=importTrack;pendingUris=emptyList()
  perform{
   val before=project
   val next=withContext(Dispatchers.IO){
    var current=before
    for(uri in uris){
     val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{cursor->if(cursor.moveToFirst())cursor.getString(0)else null} ?: "External WAV"
     current=MultitrackAddSource.add(current,uri.toString(),name,resolver){!isActive}
     currentCoroutineContext().ensureActive()
     context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    current
   }
   currentCoroutineContext().ensureActive()
   val arranged=if(before==null || next==null)next else MultitrackImport.arrange(before,next,mode,target)
   update(requireNotNull(arranged))
   sayStatus(clipCount(uris.size)+" added in place, no copy or move. "+(if(uris.size==1)(if(mode==MultitrackImport.Mode.OWN_TRACKS)"It is on its own new track." else "It stays on the same track.") else (if(mode==MultitrackImport.Mode.OWN_TRACKS)"Each is on its own new track." else "They follow one another on the same track.")))
  }
 }
 val relinkPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  val sourceId=relinkId;relinkId=null
  if(uri!=null && sourceId!=null && !busy){val snapshot=project;if(snapshot!=null)perform{
   relinkProposal=withContext(Dispatchers.IO){MultitrackRelink.prepare(snapshot,sourceId,uri.toString(),resolver){!isActive}}
  }}
 }
 relinkProposal?.let{proposal->AlertDialog(onDismissRequest={relinkProposal=null},title={Text("Relink checked source?")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
  Text("All clips using this source will use the selected document. Original files are not changed. A matching duration and format does not guarantee the same performance. Approve only the audio you intend.")
  Text("Source: "+MultitrackSources.nameOf(proposal.original.sources.single{it.id==proposal.sourceId}.reference))
  Text("Old file: "+MultitrackSources.nameOf(proposal.original.sources.single{it.id==proposal.sourceId}.reference))
  Text("New file: "+MultitrackSources.nameOf(proposal.reference))
  Text("Verified fingerprint: "+proposal.observed.identity.sha256, modifier = Modifier.clearAndSetSemantics {})
  Text("Length: "+SpokenTime.position(proposal.observed.frames,proposal.observed.rate)+", "+SpokenFormat.describe(proposal.observed.rate,proposal.observed.channels)+".")
 }},confirmButton={TextButton(onClick={relinkProposal=null;val current=project;if(current!=null)perform{
  val revised=withContext(Dispatchers.IO){
   val checked=MultitrackRelink.commit(current,proposal,resolver){!isActive}
   currentCoroutineContext().ensureActive()
   context.contentResolver.takePersistableUriPermission(android.net.Uri.parse(proposal.reference),Intent.FLAG_GRANT_READ_URI_PERMISSION)
   checked
  }
  currentCoroutineContext().ensureActive();update(revised);sayStatus("Source relinked to the approved checked document. Original audio unchanged.")
 }}){Text("Approve checked source relink")}},dismissButton={TextButton(onClick={relinkProposal=null}){Text("Cancel")}})}
 if(timeline)project?.let{MultitrackTimelineDialog(it,timelineClip,onTools={choice->filterInitial=choice;filterEdit=if(timelineClip==null)"master" to null else "clip" to timelineClip;timeline=false;timelineClip=null}){timeline=false;timelineClip=null}}
 removeDecision?.let{(kind,id)->AlertDialog(onDismissRequest={removeDecision=null},title={Text("Remove "+kind+" decisions?")},text={Text("This removes the selected "+kind+" from this project only. Original audio files and document permissions are never deleted. Undo is available in this window. Clip removal uses ripple "+MultitrackEdits.spoken(movementRipple)+". Ripple moves items starting at or after the removed end; overlapping clips keep their starts.")},confirmButton={TextButton(onClick={removeDecision=null;try{val current=requireNotNull(project);val next=if(kind=="track"){require(id !in movementLocks){"Track movement is locked"};current.removeTrack(id)}else MultitrackEdits.remove(current,id,movementRipple,movementLocks);update(next);accessibilityView.announceForAccessibility(if(kind=="track")"Track removed from this project. Original audio and its permission are unchanged. Undo is available." else "Removed. "+TrackRipple.speak(current,next))}catch(e:Exception){issue=e.message ?: "Removal failed"}}){Text("Remove project "+kind)}},dismissButton={TextButton(onClick={removeDecision=null}){Text("Cancel")}})}
 eqEdit?.let{(kind,id,engine)->androidx.compose.ui.window.Dialog(onDismissRequest={eqEdit=null},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
  Surface(Modifier.fillMaxSize()){Column{
   Text("EQ for this "+kind,modifier=Modifier.semantics{heading()})
   Text("Project "+kind+" EQ. Frozen stage audition is available before downstream filters and master output gain. No live audition. Region mute is not supported in multitrack.")
   TextButton(onClick={project?.let{speakConversion(it);eqAudition=Triple(it,MultitrackEffectsRender.Target(kind,id),EqSnapshot.capture(engine))}}){Text("Preview EQ input / result / removed")}
   Row{TextButton(onClick={try{
    val current=requireNotNull(project);val snapshot=EqSnapshot.capture(engine)
    val next=when(kind){"clip"->current.eq.copy(clips=current.eq.clips+(requireNotNull(id) to snapshot));"track"->current.eq.copy(tracks=current.eq.tracks+(requireNotNull(id) to snapshot));else->current.eq.copy(master=snapshot)}
    update(current.copy(eq=next));eqEdit=null
   }catch(e:Exception){issue=e.message ?: "EQ decisions rejected"}}){Text("Apply project EQ")};TextButton(onClick={eqEdit=null}){Text("Cancel EQ changes")}}
   SpokenNotice(issue)
   EqualizerScreen(engine,Modifier.weight(1f),allowFileEdits=false,allowRegionMute=false,onTools={choice->filterInitial=choice;filterEdit=kind to id})
  }}
 }}
 if(saveOpen)project?.let{p->ProjectSaveWindow(p,{text,name,c->status=text;savedBaseline=p;autoSpec=if(c.autoSave)name to c else null},{saveOpen=false})}
 LaunchedEffect(autoSpec){
  val spec=autoSpec ?: return@LaunchedEffect
  val store=ProjectSaveOptions.store(context)
  while(true){
   delay(spec.second.autoMinutes*60000L)
   val p=latestProject
   if(p!=null && p!=savedBaseline && !busy){
    try{val text=withContext(Dispatchers.IO){ProjectSaver.save(context,p,store.folder(),spec.first,spec.second)};savedBaseline=p;status="Auto-saved. "+text;accessibilityView.announceForAccessibility("Auto-saved")}
    catch(e:CancellationException){throw e}catch(e:Exception){AppLog.error("Auto-save failed",e);accessibilityView.announceForAccessibility("Auto-save failed")}
   }
  }
 }
 folderList?.let{files->AlertDialog(onDismissRequest={folderList=null},title={Text("Open project from the Project folder")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
  Text("ZIP projects extract their audio next to the ZIP. Nothing is replaced. Showing up to 200, newest first.")
  if(files.isEmpty())Text("No project files in the Project folder")
  for(f in files)TextButton(onClick={folderList=null;perform{
   val loaded=withContext(Dispatchers.IO){ProjectSaver.openFile(f){!isActive}}
   currentCoroutineContext().ensureActive();update(loaded);savedBaseline=loaded
   sayStatus("Opened "+f.name+". "+counted(loaded.tracks.size,"track")+". Check sources before preview.")
  }}){Text(f.name)}
 }},confirmButton={TextButton(onClick={folderList=null}){Text("Cancel")}})}
 if(renderOpen)project?.let{p->RenderWindow(p,opener,{status=it},{renderOpen=false})}
 exportTarget?.let{target->AlertDialog(onDismissRequest={exportTarget=null},title={Text("Save separate mixed master?")},text={Column{
  Text("Creates a new stereo 32-bit float WAV at the project rate. Only explicitly selected filter lists apply. There is no automatic normalization or limiter. Overrange samples remain in the file and may clip in players. Original sources are not replaced.")
  Text("Destination: "+target.absolutePath)
 }},confirmButton={TextButton(onClick={exportTarget=null;val snapshot=project;if(snapshot!=null)perform{
  // The same start and end as the Render window: the saved master begins at the start box and ends at the end box.
  val (mixFrom,mixTo)=snapshot.mixPair
  val report=withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,snapshot,target,opener,startFrame=mixFrom,endFrame=mixTo){!isActive}}
  val range=if(mixFrom>0L || mixTo<snapshot.durationFrames) " From "+ClockFields.speak(mixFrom*1000/snapshot.rate)+" to "+ClockFields.speak(mixTo*1000/snapshot.rate)+"." else ""
  sayStatus("Saved separate mixed master: "+target.name+", in the recordings folder."+range+" Peak "+SpokenLevel.peak(report.samplePeak)+", "+SpokenFormat.overrange(report.overrangeSamples)+".")
 }}){Text("Save new float WAV")}},dismissButton={TextButton(onClick={exportTarget=null}){Text("Cancel")}})}
 recoveryEntries?.let{inspection->AlertDialog(onDismissRequest={recoveryEntries=null},title={Text("Restore decision checkpoint")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
  Text("Restore replaces current window decisions, not source audio. Check sources afterward. Checkpoints are not explicit project saves. Up to three recent checkpoints are kept; future checkpoints can replace older ones.")
  if(inspection.entries.isEmpty())Text("No readable checkpoints")
  if(inspection.unreadable>0)Text("Unreadable checkpoints: "+inspection.unreadable+". They were not restored.")
  for(entry in inspection.entries)TextButton(onClick={recoveryEntries=null;perform{
   val restored=withContext(Dispatchers.IO){recovery.restore(entry.filename)}
   currentCoroutineContext().ensureActive();update(restored);savedBaseline=null
   sayStatus("Decision checkpoint restored. Check sources and save a project version to keep it permanently. Original audio unchanged.")
  }}){Text(entry.projectName+", "+entry.filename)}
 }},confirmButton={TextButton(onClick={recoveryEntries=null}){Text("Cancel restore")}})}
 saved?.let{entries->AlertDialog(onDismissRequest={saved=null},title={Text("Open saved project")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
  Text("Opening replaces the current unsaved window. It does not change sources. Showing up to 200 recent versions.")
  if(entries.isEmpty())Text("No saved projects")
  for(entry in entries)TextButton(onClick={saved=null;perform{
   val loaded=withContext(Dispatchers.IO){MultitrackProjectLibrary.load(File(context.filesDir,"multitrack_projects"),entry.filename)}
   currentCoroutineContext().ensureActive();update(loaded);savedBaseline=loaded
   sayStatus("Project opened. Check sources before preview. Missing or changed audio is never relinked automatically.")
  }}){Text(entry.filename)}
 }},confirmButton={TextButton(onClick={saved=null}){Text("Cancel")}})}
 if(choose)AlertDialog(onDismissRequest={choose=false},title={Text("Add recording as track")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
  val candidates=recordings.filter{it.ext=="wav"}
  if(candidates.isEmpty())Text("No WAV recordings. This first project window does not decode compressed sources.")
  for(recording in candidates)TextButton(onClick={choose=false;perform{
   val current=project
   val next=withContext(Dispatchers.IO){
    MultitrackAddSource.add(current,recording.file.absolutePath,recording.name,resolver){!isActive}
   }
   currentCoroutineContext().ensureActive();update(next)
  }}){Text(recording.name)}
 }},confirmButton={TextButton(onClick={choose=false}){Text("Close")}})
 LaunchedEffect(busy,project){
  if(!busy){ProjectSession.take()?.let{recording->perform{
   val current=project
   val next=withContext(Dispatchers.IO){MultitrackAddSource.add(current,recording.file.absolutePath,recording.name,resolver){!isActive}}
   currentCoroutineContext().ensureActive();update(next);accessibilityView.announceForAccessibility("Added "+recording.name+" as a clean track")
  }}}
 }
 fun say(t:String){accessibilityView.announceForAccessibility(t)}
 SideEffect{
  fun guarded(c:MultitrackCommands.Cmd,action:()->Unit){hub.set(c){if(busy)say("Busy. Try again in a moment.") else if(project==null)say("No project is open") else action()}}
  guarded(MultitrackCommands.Cmd.UNDO){if(history.isEmpty())say("Nothing to undo") else {undo();say("Undone")}}
  guarded(MultitrackCommands.Cmd.REDO){if(redoStack.isEmpty())say("Nothing to redo") else {redo();say("Redone")}}
  guarded(MultitrackCommands.Cmd.SPLIT){val p=project!!;val t=MultitrackCommands.splitTarget(p,selection,hub.cursor())
   if(t==null)say("Select exactly one clip or a track with one clip under the cursor, and put the cursor inside it")
   else try{update(p.split(t.first,t.second,"c"+UUID.randomUUID().toString().replace("-","")));say("Split at the cursor")}catch(e:Exception){issue=e.message ?: "Split refused";say(issue ?: "Split refused")}}
  guarded(MultitrackCommands.Cmd.COPY){try{val n=ClipEditing.copy(project!!,selection);say(clipCount(n)+" copied")}catch(e:Exception){say(e.message ?: "Copy refused")}}
  guarded(MultitrackCommands.Cmd.CUT){try{val p=project!!;val n=ClipEditing.copy(p,selection);val (q,_)=ClipEditing.remove(p,selection,movementLocks);chooseSelection(MultitrackEdits.Selection());update(q);say(clipCount(n)+" cut. Paste puts "+(if(n==1)"it" else "them")+" at the cursor. The gap stays")}catch(e:Exception){say(e.message ?: "Cut refused")}}
  guarded(MultitrackCommands.Cmd.PASTE){try{val (q,n)=ClipEditing.paste(project!!,selection.tracks,hub.cursor(),{"c"+UUID.randomUUID().toString().replace("-","")},movementLocks);update(q);say(clipCount(n)+" pasted at the cursor")}catch(e:Exception){say(e.message ?: "Paste refused")}}
  guarded(MultitrackCommands.Cmd.DELETE_RIPPLE){try{val p=project!!;val (q,gap)=ClipEditing.deleteRipple(p,selection,movementLocks);chooseSelection(MultitrackEdits.Selection());update(q);say("Deleted. Later clips moved earlier by "+MultitrackStatus.clock(gap,p.rate)+". "+TrackRipple.speak(p,q)+". Undo is available")}catch(e:Exception){say(e.message ?: "Delete refused")}}
  guarded(MultitrackCommands.Cmd.SPLIT_ALL){try{val r=ClipEditing.splitAllAtCursor(project!!,selection,hub.cursor(),movementLocks,{"c"+UUID.randomUUID().toString().replace("-","")});if(r.split>0)update(r.project);say(ClipEditing.describeSplit(r))}catch(e:Exception){say(e.message ?: "Split refused")}}
  guarded(MultitrackCommands.Cmd.GO_TO_TIME){gotoOpen=true}
  guarded(MultitrackCommands.Cmd.NEXT_EDGE){try{val j=CursorJumps.next(project!!,selection,hub.cursor());hub.moveCursor(j.frame);say(j.spoken)}catch(e:Exception){say(e.message ?: "Jump refused")}}
  guarded(MultitrackCommands.Cmd.PREV_EDGE){try{val j=CursorJumps.previous(project!!,selection,hub.cursor());hub.moveCursor(j.frame);say(j.spoken)}catch(e:Exception){say(e.message ?: "Jump refused")}}
  guarded(MultitrackCommands.Cmd.MOVE_TO_CURSOR){try{val p=project!!;val r=SelectionMoves.moveToCursor(p,selection,hub.cursor(),movementRipple,movementLocks);chooseSelection(MultitrackEdits.Selection(clips=r.ids));update(r.project);val rip=TrackRipple.speak(p,r.project,r.ids);say(SelectionMoves.speak(r.project,r,"Moved to the cursor")+(if(rip=="Ripple moved nothing")"" else ". "+rip))}catch(e:Exception){say(e.message ?: "Move refused")}}
  guarded(MultitrackCommands.Cmd.TRACK_NEXT){try{val p=project!!;val r=SelectionMoves.shiftTracks(p,selection,1,movementLocks);chooseSelection(MultitrackEdits.Selection(clips=r.ids));update(r.project);say(SelectionMoves.speak(r.project,r,"Moved one track down"))}catch(e:Exception){say(e.message ?: "Move refused")}}
  guarded(MultitrackCommands.Cmd.TRACK_PREV){try{val p=project!!;val r=SelectionMoves.shiftTracks(p,selection,-1,movementLocks);chooseSelection(MultitrackEdits.Selection(clips=r.ids));update(r.project);say(SelectionMoves.speak(r.project,r,"Moved one track up"))}catch(e:Exception){say(e.message ?: "Move refused")}}
  guarded(MultitrackCommands.Cmd.TRACK_SHIFT){if(selection.tracks.isEmpty() && selection.clips.isEmpty())say("Select a clip or track first") else shiftOpen=true}
  guarded(MultitrackCommands.Cmd.SELECT_FROM_CURSOR){try{val s=SelectionMoves.selectFromCursor(project!!,selection,hub.cursor());chooseSelection(s);say(s.clips.size.toString()+(if(s.clips.size==1)" clip" else " clips")+" selected from the cursor onward")}catch(e:Exception){say(e.message ?: "Nothing to select")}}
  guarded(MultitrackCommands.Cmd.INSERT_FILE){val p=project!!;insertPush=InsertFile.defaultPush(p,InsertFile.targetTrack(p,selection));insertOpen=true}
  guarded(MultitrackCommands.Cmd.LOOP_CLIP){
   val p=project!!
   if(loopClipId!=null){hub.clipLoop(null,false);loopClipId=null;loopRange=null;say(ClipLoop.spokenOff())}
   else {
    val id=ClipLoop.target(panelClip,selection)
    if(id==null)say("Open the clip panel or select one clip first")
    else try{
     val r=ClipLoop.range(p,id);val m=hub.clipLoop(r,true)
     if(m=="Clip loop on"){loopClipId=id;loopRange=r;say(ClipLoop.spokenOn(p,id,r))} else say(m)
    }catch(e:Exception){say(e.message ?: "Loop refused")}
   }
  }
  guarded(MultitrackCommands.Cmd.WHERE_AM_I){say(MultitrackStatus.whereAmI(project!!,selection,hub.cursor(),hub.loopEdges()))}
  guarded(MultitrackCommands.Cmd.INSERT_SILENCE){silenceOpen=true}
  guarded(MultitrackCommands.Cmd.DUPLICATE_CLIP){dupOpen=true}
  guarded(MultitrackCommands.Cmd.RIPPLE_STATUS){try{say(RipplePreview.status(project!!,selection))}catch(e:Exception){say(e.message ?: "Ripple status unavailable")}}
  guarded(MultitrackCommands.Cmd.PREVIEW_DELETE){say(RipplePreview.deleteAndClose(project!!,selection,movementLocks))}
  guarded(MultitrackCommands.Cmd.CROSSFADE_JOINT){joinOpen=true}
  guarded(MultitrackCommands.Cmd.SET_GAP){gapOpen=true}
  guarded(MultitrackCommands.Cmd.REPAIR_CLICK){try{val r=ClickFix.repair(project!!,selection,hub.cursor(),Settings(context).clickWindowMs.toLong(),{"c"+UUID.randomUUID().toString().replace("-","")},ClickFix.SETTINGS.copy(thresholdDb=Settings(context).clickThresholdDb.toDouble()));update(r.project);say("Click repair added around "+MultitrackStatus.clockMs(hub.cursor(),project!!.rate)+": a "+ClickFix.DEFAULT_WINDOW_MS+" millisecond piece now has the click repair filter. Remove that filter to undo")}catch(e:Exception){say(e.message ?: "Could not repair here")}}
  guarded(MultitrackCommands.Cmd.PAUSE_SPLIT){try{pauseClipId=ClipBounce.pick(project!!,selection)}catch(e:Exception){say(e.message ?: "Select one clip to split")}}
  guarded(MultitrackCommands.Cmd.BOUNCE_CLIP){try{bounceId=ClipBounce.pick(project!!,selection)}catch(e:Exception){say(e.message ?: "Select one clip to bounce")}}
  guarded(MultitrackCommands.Cmd.NUDGE){if(selection.tracks.isEmpty() && selection.clips.isEmpty())say("Select a clip or track first") else nudgeOpen=true}
  guarded(MultitrackCommands.Cmd.GROUPS){groupsOpen=true}
  guarded(MultitrackCommands.Cmd.DUCKING){duckingOpen=true}
  guarded(MultitrackCommands.Cmd.SENDS){sendsOpen=true}
  guarded(MultitrackCommands.Cmd.CLIP_PANEL){val c=selection.clips.singleOrNull();if(c==null)say("Select exactly one clip first") else panelClip=c}
  guarded(MultitrackCommands.Cmd.CLIP_EDGES){val c=selection.clips.singleOrNull();if(c==null)say("Select exactly one clip first") else edgesClip=c}
  guarded(MultitrackCommands.Cmd.CLIP_DETAILS){val c=selection.clips.singleOrNull();if(c==null)say("Select exactly one clip first") else detailsClip=c}
  guarded(MultitrackCommands.Cmd.SELECT_TIMES){selectTimesOpen=true}
  guarded(MultitrackCommands.Cmd.CLEAR_SELECTION){chooseSelection(MultitrackEdits.Selection());say("Selection cleared")}
  guarded(MultitrackCommands.Cmd.ADD_WAV){choose=true}
  guarded(MultitrackCommands.Cmd.ADD_EMPTY){val p=project!!;update(MultitrackImport.addEmptyTrack(p));say("Track added. "+counted(project?.tracks?.size ?: 0,"track")+" in the project")}
  guarded(MultitrackCommands.Cmd.ADD_EXTERNAL){externalPicker.launch(arrayOf("audio/*","application/octet-stream"))}
  guarded(MultitrackCommands.Cmd.MASTER_FILTERS){filterInitial=null;filterEdit="master" to null}
  guarded(MultitrackCommands.Cmd.MASTER_ADD){addEffectFor="master" to null}
  guarded(MultitrackCommands.Cmd.MASTER_EQ){val p=project!!;eqEdit=Triple("master",null,EqEngine().also{engine->p.eq.master?.applyTo(engine)})}
  guarded(MultitrackCommands.Cmd.TIMELINE){timelineClip=null;timeline=true}
  guarded(MultitrackCommands.Cmd.BYPASS){if(MultitrackStatus.filters(project!!).isEmpty())say("There are no filters to bypass") else bypassPick=true}
  guarded(MultitrackCommands.Cmd.SAVE){saveOpen=true}
  guarded(MultitrackCommands.Cmd.RENDER){renderOpen=true}
  guarded(MultitrackCommands.Cmd.OPEN_FOLDER){perform{folderList=withContext(Dispatchers.IO){ProjectSaver.list(ProjectSaveOptions.store(context).folder())}}}
  guarded(MultitrackCommands.Cmd.OPEN_SAVED){perform{saved=withContext(Dispatchers.IO){MultitrackProjectLibrary.list(File(context.filesDir,"multitrack_projects")).take(200)}}}
  guarded(MultitrackCommands.Cmd.SAVE_MASTER){exportTarget=File(RecorderService.recordingsDir(),"Multitrack_"+System.currentTimeMillis()+"_"+UUID.randomUUID()+".wav")}
  hub.set(MultitrackCommands.Cmd.CLOSE){requestClose()}
  hub.set(MultitrackCommands.Cmd.RECORD){say("Closing the project. The Record tab is on the main screen.");requestClose()}
  hub.set(MultitrackCommands.Cmd.HELP){helpOpen=true}
  hub.set(MultitrackCommands.Cmd.FIND_COMMAND){commandsOpen=true}
 }
 fun runCommand(c:MultitrackCommands.Cmd){if(!hub.run(c))say(c.label+" is not available right now")}

 trackPanel?.let{tid->project?.let{p->TrackPanelDialog(p,tid,tid in movementLocks,selection.tracks-tid,copied=copiedTrack,onCopied={copiedTrack=it},onUpdate={update(it)},
  onToggleLock={movementLocks=if(tid in movementLocks)movementLocks-tid else movementLocks+tid;say(if(tid in movementLocks)"Movement locked" else "Movement unlocked")},
  onRename={renameFor=tid;renameText=p.tracks.firstOrNull{it.id==tid}?.name ?: ""},onRemove={removeDecision="track" to tid},
  onEffects={e->project?.let{q->update(q.copy(effects=q.effects.copy(tracks=if(e.items.isEmpty())q.effects.tracks-tid else q.effects.tracks+(tid to e))))}},
  onFilters={filterInitial=null;filterEdit="track" to tid},onEq={eqEdit=Triple("track",tid,EqEngine().also{engine->p.eq.tracks[tid]?.applyTo(engine)})},
  listening=trackListen==tid,onListenToggle={trackListen=if(trackListen==tid)null else tid;say(if(trackListen==tid)"Live listening to this track alone. Press Play in the live player. Volume, pan and filter changes are heard after the short edit pause" else "Live listening to this track alone is off, the full mix is back")},
  onHearAlone={perform{
   val out=File(directory,"track_"+UUID.randomUUID()+".wav");val solo=TrackPanel.alone(project!!,tid)
   withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,solo,out,opener){!isActive}}
   currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;resumeMs=0;previewLabel="track "+tid+" alone";preview=out;sayStatus("Track alone is ready in the player below.")}},
  onSelect={chooseSelection(MultitrackEdits.Selection(tracks=setOf(tid)))},say={say(it)},onDismiss={trackPanel=null})}}
 panelClip?.let{cid->project?.let{p->ClipPanelDialog(p,cid,loopOn=(loopClipId==cid),cursor={hub.cursor()},moveSizeFrames=movementStep.frames(p.rate),
  onMove={delta->moveSelection(MultitrackEdits.Selection(clips=setOf(cid)),delta,movementRipple,null)?.startFrame},
  onCommand={c->if(!hub.run(c))say(c.label+" is not available right now")},onEdges={edgesClip=cid},
  onGain={db->project?.let{q->update(q.copy(tracks=q.tracks.map{t->t.copy(clips=t.clips.map{c->if(c.id==cid)c.copy(gainDb=db) else c})}))};project?.let{q->say(SpokenRefs.clip(q,cid)+" gain "+com.fathi.voicerecorder.SpokenLevel.db(db,"decibels"))}},
  onEffects={e->project?.let{q->update(q.copy(effects=q.effects.copy(clips=if(e.items.isEmpty())q.effects.clips-cid else q.effects.clips+(cid to e))))}},
  onMoveLater={ids,delta->moveSelection(MultitrackEdits.Selection(clips=ids.toSet()),delta,movementRipple,null)!=null},
  onFades={fi,fo,cv->try{project?.let{q->update(ClipFades.set(q,cid,fi,fo,cv))}}catch(e:Exception){say(e.message ?: "Fade refused")}},
  onMute={project?.let{q->
   val nowMuted=q.tracks.flatMap{t->t.clips}.firstOrNull{c->c.id==cid}?.muted!=true
   update(q.copy(tracks=q.tracks.map{t->t.copy(clips=t.clips.map{c->if(c.id==cid)c.copy(muted=!c.muted) else c})}))
   say(ClipMoves.muteLine(SpokenRefs.clip(q,cid),nowMuted))}},
  onTransfer={target,atCursor->try{project?.let{q->val r=SelectionMoves.transfer(q,MultitrackEdits.Selection(clips=setOf(cid)),target,if(atCursor)hub.cursor() else null,movementLocks);update(r.project);say(SelectionMoves.speak(r.project,r,if(atCursor)"Clip moved to the other track, starting at the cursor" else "Clip moved to the other track, same start"))}}catch(e:Exception){say(e.message ?: "Clip transfer failed")}},
  onEq={project?.let{q->eqEdit=Triple("clip",cid,EqEngine().also{engine->q.eq.clips[cid]?.applyTo(engine)})}},
  onFilters={filterInitial=null;filterEdit="clip" to cid},onRemoveDecisions={removeDecision="clip" to cid},
  onHearAlone={project?.let{q->speakConversion(q);perform{
   val out=File(directory,"clip_"+UUID.randomUUID()+".wav");val solo=MultitrackStatus.clipAlone(q,cid)
   withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,solo,out,opener){!isActive}}
   currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;resumeMs=0;previewLabel=SpokenRefs.clip(q,cid)+" alone";preview=out;status=SpokenRefs.clip(q,cid)+" alone is ready in the player below."}}},
  say={say(it)},onDismiss={panelClip=null})}}
 edgesClip?.let{cid->project?.let{p->ClipEdgesDialog(p,cid,onApply={update(it)},onHear={solo,label->speakConversion(p);perform{
  val out=File(directory,"clip_"+UUID.randomUUID()+".wav")
  withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,solo,out,opener){!isActive}}
  currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;resumeMs=0;previewLabel=label;preview=out;sayStatus("Preview of "+label+" is ready in the player below.")}},say={say(it)},onDismiss={edgesClip=null})}}
 detailsClip?.let{cid->project?.let{p->ClipDetailsDialog(p,cid,movementRipple,movementLocks,onApply={update(it)},say={say(it)},onDismiss={detailsClip=null})}}
 if(sendsOpen)project?.let{p->SendsDialog(p,selection,onUpdate={update(it)},say={say(it)},onDismiss={sendsOpen=false})}
 if(duckingOpen)project?.let{p->DuckingDialog(p,selection,opener,onUpdate={update(it)},say={say(it)},onDismiss={duckingOpen=false},onCursor={hub.moveCursor(it)},cursor={hub.cursor()})}
 if(groupsOpen)project?.let{p->AlertDialog(onDismissRequest={groupsOpen=false},title={Text("Track groups")},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
  Text(TrackGroups.describe(p))
  Text("Select tracks first, type a name, then make the group. A group can be selected, muted, soloed or moved in gain as one.")
  OutlinedTextField(value=groupName,onValueChange={groupName=it},singleLine=true,label={Text("Group name")})
  TextButton(enabled=!busy,onClick={try{update(TrackGroups.create(p,groupName,selection.tracks,"g"+UUID.randomUUID().toString().replace("-","")));say("Group "+groupName.trim()+" made");groupName=""}catch(e:Exception){say(e.message ?: "Group refused")}}){Text("Make group from selected tracks")}
  for(g in p.groups){
   Text(g.name+", "+counted(g.trackIds.size,"track"))
   Row(Modifier.horizontalScroll(rememberScrollState())){
    TextButton(onClick={chooseSelection(TrackGroups.select(p,g.id));say(g.name+" selected")}){Text("Select "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.setMute(p,g.id,true));say(g.name+" muted")}){Text("Mute "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.setMute(p,g.id,false));say(g.name+" unmuted")}){Text("Unmute "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.setSolo(p,g.id,true));say(g.name+" soloed")}){Text("Solo "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.setSolo(p,g.id,false));say(g.name+" solo off")}){Text("Solo off "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.nudgeGain(p,g.id,1.0));say(g.name+" up 1 decibel")}){Text("Gain up 1 dB "+g.name)}
    TextButton(enabled=!busy,onClick={update(TrackGroups.nudgeGain(p,g.id,-1.0));say(g.name+" down 1 decibel")}){Text("Gain down 1 dB "+g.name)}
    TextButton(enabled=!busy && selection.tracks.isNotEmpty(),onClick={update(TrackGroups.addTracks(p,g.id,selection.tracks));say("Selected tracks added to "+g.name)}){Text("Add selected tracks to "+g.name)}
    TextButton(enabled=!busy && selection.tracks.isNotEmpty(),onClick={update(TrackGroups.removeTracks(p,g.id,selection.tracks));say("Selected tracks removed from "+g.name)}){Text("Remove selected tracks from "+g.name)}
    TextButton(enabled=!busy && groupName.isNotBlank(),onClick={try{update(TrackGroups.rename(p,g.id,groupName));say("Renamed to "+groupName.trim());groupName=""}catch(e:Exception){say(e.message ?: "Rename refused")}}){Text("Rename "+g.name+" to the typed name")}
    TextButton(enabled=!busy,onClick={update(TrackGroups.delete(p,g.id));say(g.name+" deleted. Tracks are unchanged")}){Text("Delete group "+g.name)}
   }
  }}},confirmButton={TextButton(onClick={groupsOpen=false}){Text("Close")}})}
 if(commandsOpen)CommandListDialog(hub,say={say(it)},onDismiss={commandsOpen=false})
 pauseClipId?.let{cid->val pp=project;if(pp!=null)PauseSplitDialog(pp,cid,opener,{update(it)},{pauseClipId=null})}
 bounceId?.let{cid->val bp=project;if(bp!=null)AlertDialog(onDismissRequest={bounceId=null},title={Text("Bounce clip to a new file?")},text={Column{
  Text("Saves "+ClipBounce.describe(bp,cid)+" as a new stereo 32-bit float WAV at the project rate. It keeps the clip gain, fades and filters and the track gain, pan and filters. It leaves out the master gain and filters, sends and ducking. The project and the original file are not changed.")
 }},confirmButton={TextButton(onClick={bounceId=null;speakConversion(bp);val solo=try{ClipBounce.solo(bp,cid)}catch(e:Exception){say(e.message ?: "Cannot bounce this clip");null}
  if(solo!=null){val target=File(RecorderService.recordingsDir(),ClipBounce.fileName(bp,cid,System.currentTimeMillis()))
   perform{val report=withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,solo,target,opener){!isActive}}
    sayStatus("Bounced "+ClipBounce.describe(bp,cid)+" to "+target.name+", in the recordings folder. Peak "+SpokenLevel.peak(report.samplePeak)+", "+SpokenFormat.overrange(report.overrangeSamples)+".")}}
 }){Text("Bounce to new WAV")}},dismissButton={TextButton(onClick={bounceId=null}){Text("Cancel")}})}
 if(silenceOpen)AlertDialog(onDismissRequest={silenceOpen=false},title={Text("Insert silence at the cursor")},text={Column{
  Text("Type the length as hours, minutes, seconds and hundredths. The hundredths place runs 0 to 99. Later clips move later by that length. Which tracks move follows the ripple setting. A clip under the cursor is split there.")
  HundredthsField("Length of silence",silenceMs,{v->if(v<=0L)"The silence must be longer than nothing." else null},{silenceMs=it},{accessibilityView.announceForAccessibility(it)})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val d=TrimPlan.msToFrames(silenceMs,p.rate);val q=ClipEditing.insertSilence(p,selection,hub.cursor(),d,{"c"+UUID.randomUUID().toString().replace("-","")},movementLocks);silenceOpen=false;update(q);say("Inserted "+MultitrackStatus.clockMs(d,p.rate)+" of silence at "+MultitrackStatus.clockMs(hub.cursor(),p.rate)+". "+TrackRipple.speak(p,q))}catch(e:Exception){say(e.message ?: "Not a valid length")}}}){Text("Insert silence")}},
  dismissButton={Row{TextButton(onClick={val p=project;if(p!=null){try{val d=TrimPlan.msToFrames(silenceMs,p.rate);say(RipplePreview.insertSilence(p,selection,hub.cursor(),d,movementLocks))}catch(e:Exception){say(e.message ?: "Not a valid length")}}}){Text("Preview this change")};TextButton(onClick={silenceOpen=false}){Text("Cancel")}}})
 if(dupOpen)AlertDialog(onDismissRequest={dupOpen=false},title={Text("Duplicate the selected clip")},text={Text("Select one clip first. Choose where the copy goes. Fades, gain and mute are copied. Nothing else moves. If the copy overlaps another clip it says so.")},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val r=ClipJoints.duplicate(p,selection,hub.cursor(),false,{"c"+UUID.randomUUID().toString().replace("-","")},movementLocks);dupOpen=false;chooseSelection(MultitrackEdits.Selection(clips=r.clips));update(r.project);say(r.spoken)}catch(e:Exception){say(e.message ?: "Duplicate refused")}}}){Text("Right after it")}},
  dismissButton={Row{TextButton(onClick={val p=project;if(p!=null){try{val r=ClipJoints.duplicate(p,selection,hub.cursor(),true,{"c"+UUID.randomUUID().toString().replace("-","")},movementLocks);dupOpen=false;chooseSelection(MultitrackEdits.Selection(clips=r.clips));update(r.project);say(r.spoken)}catch(e:Exception){say(e.message ?: "Duplicate refused")}}}){Text("At the cursor")};TextButton(onClick={dupOpen=false}){Text("Cancel")}}})
 if(joinOpen)AlertDialog(onDismissRequest={joinOpen=false},title={Text("Fade across a joint")},text={Column{
  Text("Select one clip to use the clip after it, or select two clips on the same track. Type the fade time as hours, minutes, seconds and hundredths. The first clip fades out and the second fades in. Clips do not move.")
  HundredthsField("Fade time",joinMs,{v->if(v<=0L)"The fade must be longer than nothing." else null},{joinMs=it},{accessibilityView.announceForAccessibility(it)})
  Row(Modifier.semantics{contentDescription="Equal power curve, "+(if(joinEqual)"on" else "off")}){Checkbox(checked=joinEqual,onCheckedChange={joinEqual=it});Text("Equal power curve")}}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val f=TrimPlan.msToFrames(joinMs,p.rate);val r=ClipJoints.crossfade(p,selection,f,if(joinEqual)ClipFades.Curve.EQUAL_POWER else ClipFades.Curve.LINEAR,movementLocks);joinOpen=false;update(r.project);say(r.spoken)}catch(e:Exception){say(e.message ?: "Not a valid time")}}}){Text("Apply fades")}},
  dismissButton={TextButton(onClick={joinOpen=false}){Text("Cancel")}})
 if(gapOpen)AlertDialog(onDismissRequest={gapOpen=false},title={Text("Set the gap between two clips")},text={Column{
  Text("Select one clip to use the clip after it, or select two clips on the same track. Type the silent gap as hours, minutes, seconds and hundredths; all four places at zero makes them touch. The second clip moves. Later clips follow the ripple setting and it says what moved.")
  HundredthsField("Gap",gapMs,{v->if(v<0L)"A gap cannot be negative." else null},{gapMs=it},{accessibilityView.announceForAccessibility(it)})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val g=TrimPlan.msToFrames(gapMs,p.rate);val r=ClipJoints.setGap(p,selection,g,movementRipple,movementLocks);gapOpen=false;if(r.project!==p)update(r.project);say(r.spoken)}catch(e:Exception){say(e.message ?: "Not a valid gap")}}}){Text("Set gap")}},
  dismissButton={Row{TextButton(onClick={val p=project;if(p!=null){try{val g=TrimPlan.msToFrames(gapMs,p.rate);say(RipplePreview.setGap(p,selection,g,movementRipple,movementLocks))}catch(e:Exception){say(e.message ?: "Not a valid gap")}}}){Text("Preview this change")};TextButton(onClick={gapOpen=false}){Text("Cancel")}}})
 if(nudgeOpen)AlertDialog(onDismissRequest={nudgeOpen=false},title={Text("Nudge by exact amount")},text={Column{
  Text("Type an amount. Use a minus for earlier. Examples: 250ms, -1.5s, 0:02.250. Snap is not applied. The selected clips keep their order and spacing.")
  OutlinedTextField(value=nudgeText,onValueChange={nudgeText=it},singleLine=true,label={Text("Amount")})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val d=TypedTimes.parseFrames(nudgeText,p.rate,true);require(d!=0L){"Amount is zero"};nudgeOpen=false;moveSelection(selection,d,movementRipple,null)?.let{r->say("Moved "+SpokenTime.positionFromMilliseconds(Math.round(r.deltaMilliseconds))+". New start "+SpokenTime.position(r.startFrame,p.rate)+".")}}catch(e:Exception){say(e.message ?: "Not a valid amount")}}}){Text("Nudge")}},
  dismissButton={Row{TextButton(onClick={val p=project;if(p!=null){try{val d=TypedTimes.parseFrames(nudgeText,p.rate,true);say(RipplePreview.nudge(p,selection,d,movementRipple,movementLocks))}catch(e:Exception){say(e.message ?: "Not a valid amount")}}}){Text("Preview this change")};TextButton(onClick={nudgeOpen=false}){Text("Cancel")}}})
 if(selectTimesOpen)AlertDialog(onDismissRequest={selectTimesOpen=false},title={Text("Select by times")},text={Column{
  Text("Selects every clip that overlaps the range, on all tracks, or only on the selected tracks if any track is selected. Both times are typed as hours, minutes, seconds and hundredths; the hundredths place runs 0 to 99.")
  HundredthsField("Start time",selStartMs,{v->if(v<0L)"A time cannot be negative." else if(v>=selEndMs)"The start must come before the end, "+SpokenTime.positionFromMilliseconds(selEndMs)+"." else null},{selStartMs=it},{accessibilityView.announceForAccessibility(it)})
  HundredthsField("End time",selEndMs,{v->if(v<=selStartMs)"The end must come after the start, "+SpokenTime.positionFromMilliseconds(selStartMs)+"." else null},{selEndMs=it},{accessibilityView.announceForAccessibility(it)})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val a=TrimPlan.msToFrames(selStartMs,p.rate);val b=TrimPlan.msToFrames(selEndMs,p.rate);val s=TypedTimes.selectOverlapping(p,a,b,selection.tracks);selectTimesOpen=false;chooseSelection(s);say(clipCount(s.clips.size)+" selected")}catch(e:Exception){say(e.message ?: "Not valid")}}}){Text("Select")}},
  dismissButton={TextButton(onClick={selectTimesOpen=false}){Text("Cancel")}})
 if(helpOpen)AlertDialog(onDismissRequest={helpOpen=false},title={Text("Menus and bars")},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){Text(MultitrackCommands.HELP_TEXT);for((title,items) in MultitrackCommands.MENUS){Text(title+": "+items.joinToString(", "){it.label})}}},confirmButton={TextButton(onClick={helpOpen=false}){Text("Close")}})
 androidx.compose.ui.window.Dialog(onDismissRequest={requestClose()},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){androidx.compose.material3.Surface(Modifier.fillMaxSize()){Column(Modifier.fillMaxSize().padding(8.dp)){
 Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
  Text(ProjectSession.title(project?.name),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f).semantics{heading()})
  TextButton(enabled=!busy,onClick={requestClose()},modifier=Modifier.semantics{contentDescription=ProjectSession.CLOSE_LABEL}){Text("X")}
 }
 MultitrackMenuBar{runCommand(it)}
 MultitrackToolbar{runCommand(it)}
 Column(Modifier.fillMaxWidth().weight(1f)){
 Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
  Text("WAV tracks, numeric positioning and mixed preview. Same-rate sources only. Originals are never moved or copied. This preview does not save a recording.")
  TextButton(enabled=!busy,onClick={choose=true}){Text("Add WAV track")}
  TextButton(enabled=!busy,onClick={project?.let{p->update(MultitrackImport.addEmptyTrack(p));accessibilityView.announceForAccessibility("Track added. "+counted(project?.tracks?.size ?: 0,"track")+" in the project")}}){Text("Add empty track")}
  TextButton(enabled=!busy,onClick={externalPicker.launch(arrayOf("audio/*","application/octet-stream"))}){Text("Add external WAV in place")}
  Text("External WAV documents must support seeking and a retained read permission. Nothing is imported, copied or moved. Unsupported files are rejected.")
  TextButton(enabled=!busy,onClick={perform{saved=withContext(Dispatchers.IO){MultitrackProjectLibrary.list(File(context.filesDir,"multitrack_projects")).take(200)}}}){Text("Open saved project") }
  TextButton(enabled=!busy,onClick={perform{recoveryEntries=withContext(Dispatchers.IO){recovery.inspect()}}}){Text("Restore private decision checkpoint")}
  Text("Recovery checkpoints are manual. Unsaved edits made after the last checkpoint can still be lost if the app stops.")
  TextButton(enabled=!busy && history.isNotEmpty(),onClick={undo()}){Text("Undo project change")}
  TextButton(enabled=!busy && redoStack.isNotEmpty(),onClick={redo()}){Text("Redo project change")}
  project?.let{p->
   OutlinedTextField(value=p.name,onValueChange={name->if(name.isNotBlank() && name.length<=100 && name.none{it.code<32})update(p.copy(name=name))},enabled=!busy,label={Text("Project name")},singleLine=true)
   Text("${p.rate} Hz, "+counted(p.tracks.size,"track"))
   TextButton(enabled=!busy,onClick={timelineClip=null;timeline=true}){Text("Audio-first timeline summary") }
   EffectsEntryStrip("project master",!busy,quickStore.load(),rate=p.rate,channels=p.sources.maxOfOrNull{it.channels} ?: 1){choice->filterInitial=choice;filterEdit="master" to null}
   TextButton(enabled=!busy,onClick={filterInitial=null;filterEdit="master" to null}){Text("Master filter list")}
   TextButton(enabled=!busy,onClick={addEffectFor="master" to null}){Text("Add effect to the master")}
   TextButton(enabled=!busy,onClick={eqEdit=Triple("master",null,EqEngine().also{engine->p.eq.master?.applyTo(engine)})}){Text("Edit master EQ") }
   TextButton(enabled=!busy,onClick={perform{
    val checked=withContext(Dispatchers.IO){MultitrackSources.inspect(p,resolver){!isActive}}
    currentCoroutineContext().ensureActive();sourceStatus=checked
    status=MultitrackSources.summary(p,checked) ?: "All project sources match."
   }}){Text("Check source status")}
   sourceStatus?.let{list->MultitrackSources.summary(p,list)?.let{Text(it)}}
   sourceStatus?.forEach{item->Text("Source "+MultitrackSources.nameOf(p.sources.first{it.id==item.sourceId}.reference)+": "+MultitrackSources.spoken(item.status))}
   for(source in p.sources){
    Text("Source "+MultitrackSources.nameOf(source.reference))
    TextButton(enabled=!busy,onClick={relinkId=source.id;relinkPicker.launch(arrayOf("audio/*","application/octet-stream"))}){Text("Choose relink document for "+MultitrackSources.nameOf(source.reference))}
   }
   for(track in p.tracks)key(track.id){
    HorizontalDivider();Text(track.name,style=MaterialTheme.typography.titleSmall)
    ClipCursorButtons(p,track,selection,hub.cursor(),!busy,onCursor={hub.moveCursor(it)},say={say(it)})
    fun changeT(value:MultitrackProject.Track){update(p.copy(tracks=p.tracks.map{if(it.id==track.id)value else it}))}
    TimelineDragHandle("track "+track.name,!busy,onSelect={chooseSelection(dragTrack(track.id))},onStep={dragStep(dragTrack(track.id),it)},
     extraActions=listOf("Open track panel" to {trackPanel=track.id},"Read track summary" to {say(TrackPanel.summary(p,track.id,track.id in movementLocks))},
      (if(track.muted)"Unmute track" else "Mute track") to {changeT(track.copy(muted=!track.muted));say(track.name+(if(track.muted)" unmuted" else " muted"))},
      (if(track.solo)"Solo off" else "Solo on") to {changeT(track.copy(solo=!track.solo));say(track.name+(if(track.solo)" solo off" else " solo on"))},
      "Track volume up 1 dB" to {val g=minOf(12.0,track.gainDb+1.0);changeT(track.copy(gainDb=g));say(track.name+" volume "+com.fathi.voicerecorder.SpokenLevel.db(g,"decibels"))},
      "Track volume down 1 dB" to {val g=maxOf(-60.0,track.gainDb-1.0);changeT(track.copy(gainDb=g));say(track.name+" volume "+com.fathi.voicerecorder.SpokenLevel.db(g,"decibels"))},
      "Pan left 10 percent" to {val v=maxOf(-1.0,track.pan-0.1);changeT(track.copy(pan=v));say(track.name+" pan "+TrackPanel.panText(v))},
      "Pan right 10 percent" to {val v=minOf(1.0,track.pan+0.1);changeT(track.copy(pan=v));say(track.name+" pan "+TrackPanel.panText(v))},
      "Move track up" to {try{update(MultitrackEdits.reorderTrack(p,track.id,-1));say(track.name+" moved up")}catch(e:Exception){say(e.message ?: "Cannot move")}},
      "Move track down" to {try{update(MultitrackEdits.reorderTrack(p,track.id,1));say(track.name+" moved down")}catch(e:Exception){say(e.message ?: "Cannot move")}},
      "Rename track" to {renameFor=track.id;renameText=track.name},"Open track filters" to {filterInitial=null;filterEdit="track" to track.id},
      "Open track EQ" to {eqEdit=Triple("track",track.id,EqEngine().also{engine->p.eq.tracks[track.id]?.applyTo(engine)})},"Remove track" to {removeDecision="track" to track.id}))
    TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Track panel, "+track.name},onClick={chooseSelection(MultitrackEdits.Selection(tracks=setOf(track.id)));trackPanel=track.id}){Text("Track panel: "+track.name)}
    FilterChip(selected=track.id in selection.tracks,enabled=!busy,onClick={chooseSelection(selection.copy(tracks=if(track.id in selection.tracks)selection.tracks-track.id else selection.tracks+track.id))},label={Text("Select track "+track.name)})
    EffectsEntryStrip("track "+track.name,!busy,track.quick ?: quickStore.load(),onCustomize={customizeTrack=track.id},rate=p.rate,channels=p.sources.maxOfOrNull{it.channels} ?: 1){choice->filterInitial=choice;filterEdit="track" to track.id}
    TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Track options and add effect, "+track.name},onClick={addEffectFor="track" to track.id}){Text("Track options: add effect to "+track.name)}
    TextButton(enabled=!busy,onClick={filterInitial=null;filterEdit="track" to track.id}){Text("Filters: "+track.name)}
    TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Import clips into "+track.name+", pick one or many"},onClick={importTrack=track.id;multiPicker.launch(arrayOf("audio/*","application/octet-stream"))}){Text("Import clips: "+track.name)}
    TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Rename track "+track.name},onClick={renameFor=track.id;renameText=track.name}){Text("Rename track: "+track.name)}
    TextButton(enabled=!busy,onClick={removeDecision="track" to track.id}){Text("Remove track decisions: "+track.name)}
    TextButton(enabled=!busy,onClick={eqEdit=Triple("track",track.id,EqEngine().also{engine->p.eq.tracks[track.id]?.applyTo(engine)})}){Text("Edit track EQ: "+track.name)}
    fun change(value:MultitrackProject.Track){update(p.copy(tracks=p.tracks.map{if(it.id==track.id)value else it}))}
    Row{FilterChip(selected=track.muted,onClick={change(track.copy(muted=!track.muted))},enabled=!busy,label={Text("Mute "+track.name)});Spacer(Modifier.width(8.dp));FilterChip(selected=track.solo,onClick={change(track.copy(solo=!track.solo))},enabled=!busy,label={Text("Solo "+track.name)})}
    EffectValueControl("Track gain, "+track.name,Math.round(track.gainDb).toInt().coerceIn(-60,12),-60..12," dB",!busy){change(track.copy(gainDb=it.toDouble()))}
    EffectValueControl("Track balance, "+track.name+", "+BalanceAudio.describe(Math.round(track.pan*100).toInt())+", negative is left",Math.round(track.pan*100).toInt(),-100..100," percent",!busy){change(track.copy(pan=it/100.0))}
    for(clip in track.clips)key(clip.id){
     val cname=SpokenRefs.clipOn(track,clip.id)
     TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Delete "+cname+" from "+track.name+", ripple "+MultitrackEdits.spoken(movementRipple)},onClick={try{update(MultitrackEdits.remove(p,clip.id,movementRipple,movementLocks));accessibilityView.announceForAccessibility("Clip deleted. Ripple "+MultitrackEdits.spoken(movementRipple))}catch(e:Exception){issue=e.message}}){Text("Delete clip "+clip.id+" (ripple "+MultitrackEdits.spoken(movementRipple)+")")}
     TextButton(enabled=!busy,modifier=Modifier.semantics{contentDescription="Hear "+cname+" alone"},onClick={speakConversion(p);perform{
      val out=File(directory,"clip_"+UUID.randomUUID()+".wav");val solo=MultitrackStatus.clipAlone(p,clip.id)
      withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,solo,out,opener){!isActive}}
      currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;resumeMs=0;previewLabel=cname+" alone";preview=out;sayStatus(cname+" alone is ready in the player below.")}}){Text("Hear clip alone: "+cname)}
     TimelineDragHandle(cname,!busy,onSelect={chooseSelection(dragClip(clip.id))},onStep={dragStep(dragClip(clip.id),it)},
      extraActions=listOf("Open clip panel" to {chooseSelection(MultitrackEdits.Selection(clips=setOf(clip.id)));panelClip=clip.id},"Edit clip edges" to {edgesClip=clip.id},
       "Move clip to cursor" to {moveSelection(MultitrackEdits.Selection(clips=setOf(clip.id)),hub.cursor()-clip.position,movementRipple,null)?.let{r->say("Clip start "+ClockFields.speak(Math.round(r.startFrame.toDouble()*1000/p.rate)))}}),
      onLongPress={chooseSelection(MultitrackEdits.Selection(clips=setOf(clip.id)));panelClip=clip.id})
     TextButton(enabled=!busy,onClick={chooseSelection(MultitrackEdits.Selection(clips=setOf(clip.id)));panelClip=clip.id}){Text("Clip panel: "+cname)}
     FilterChip(selected=clip.id in selection.clips,enabled=!busy,onClick={chooseSelection(selection.copy(clips=if(clip.id in selection.clips)selection.clips-clip.id else selection.clips+clip.id))},label={Text("Select "+cname)})
     TextButton(enabled=!busy,onClick={timelineClip=clip.id;timeline=true}){Text("Describe timeline at "+cname)}
     TextButton(enabled=!busy,onClick={edgesClip=clip.id}){Text("Edit clip edges: "+cname)}
     var positionMs by remember(clip.position){mutableStateOf(Math.round(clip.position*1000.0/p.rate))}
     HundredthsField("Clip start, "+track.name,positionMs,{v->if(v<0L)"A clip start cannot be negative." else null},{positionMs=it},{accessibilityView.announceForAccessibility(it)})
     TextButton(enabled=!busy,onClick={try{update(MultitrackEdits.move(p,MultitrackEdits.Selection(clips=setOf(clip.id)),Math.subtractExact(positionMs*p.rate/1000,clip.position),movementRipple,movementLocks).project)}catch(e:Exception){issue="Enter a clip start of 0 or more"}}){Text("Apply position")}
     var editing by remember{mutableStateOf(false)}
     TextButton(enabled=!busy,onClick={editing=!editing}){Text(if(editing)"Hide clip edits" else "Trim or split clip")}
     if(editing){
      EffectsEntryStrip(cname,!busy,quickStore.load(),rate=p.rate,channels=p.sources.maxOfOrNull{it.channels} ?: 1){choice->filterInitial=choice;filterEdit="clip" to clip.id}
      TextButton(enabled=!busy,onClick={filterInitial=null;filterEdit="clip" to clip.id}){Text("Clip filter list: "+cname)}
      TextButton(enabled=!busy,onClick={removeDecision="clip" to clip.id}){Text("Remove clip decisions: "+cname)}
      Text(cname+": "+MultitrackStatus.clockMs(clip.frames,p.rate)+" long. Offsets are relative to this clip, not the whole source. Original audio stays unchanged.")
      TextButton(enabled=!busy,onClick={eqEdit=Triple("clip",clip.id,EqEngine().also{engine->p.eq.clips[clip.id]?.applyTo(engine)})}){Text("Edit clip EQ: "+cname)}
      fun changeClip(value:MultitrackProject.Clip){change(track.copy(clips=track.clips.map{if(it.id==clip.id)value else it}))}
      FilterChip(selected=clip.muted,onClick={changeClip(clip.copy(muted=!clip.muted))},enabled=!busy,label={Text("Mute "+cname)})
      Text("Clip gain: "+clip.gainDb.toInt()+" dB")
      Slider(modifier=Modifier.semantics{contentDescription="Clip gain, "+cname;stateDescription=com.fathi.voicerecorder.SpokenLevel.db(clip.gainDb,"dB")}.valueActions("Clip gain, "+cname,clip.gainDb,com.fathi.voicerecorder.ValueSpec(-60.0,12.0,1.0,6.0,0.0,false){com.fathi.voicerecorder.SpokenLevel.db(it,"dB")},!busy){changeClip(clip.copy(gainDb=it))},value=clip.gainDb.toFloat().coerceIn(-60f,12f),onValueChange={changeClip(clip.copy(gainDb=it.toDouble()))},valueRange=-60f..12f,enabled=!busy)
      var fadeInMs by remember(clip.fadeInFrames){mutableStateOf(Math.round(clip.fadeInFrames*1000.0/p.rate))}
      var fadeOutMs by remember(clip.fadeOutFrames){mutableStateOf(Math.round(clip.fadeOutFrames*1000.0/p.rate))}
      Text("Clip fades: ${MultitrackStatus.clockMs(clip.fadeInFrames,p.rate)} in, ${MultitrackStatus.clockMs(clip.fadeOutFrames,p.rate)} out, ${ClipFades.spoken(clip.fadeCurve)}. Linked channels. Applied after clip effects/EQ before track processing. No automatic overlap or gain normalization.")
      HundredthsField("Fade in, "+cname,fadeInMs,{v->if(v<0L)"A fade cannot be negative." else null},{fadeInMs=it},{accessibilityView.announceForAccessibility(it)})
      HundredthsField("Fade out, "+cname,fadeOutMs,{v->if(v<0L)"A fade cannot be negative." else null},{fadeOutMs=it},{accessibilityView.announceForAccessibility(it)})
      ClipFades.Curve.values().forEach{curve->TextButton(enabled=!busy,onClick={try{update(ClipFades.set(p,clip.id,TrimPlan.msToFrames(fadeInMs,p.rate),TrimPlan.msToFrames(fadeOutMs,p.rate),curve));issue="Clip fade decisions applied: "+cname+", "+SpokenTime.length(fadeInMs)+" in, "+SpokenTime.length(fadeOutMs)+" out, "+ClipFades.spoken(curve);accessibilityView.announceForAccessibility(issue)}catch(e:Exception){issue=e.message ?: "Invalid fade lengths"}}){Text("Apply "+ClipFades.spoken(curve)+" fades to "+cname)}}
      TextButton(enabled=!busy,onClick={update(ClipFades.set(p,clip.id,0,0,ClipFades.Curve.LINEAR))}){Text("Clear clip fades")}
      val incoming=track.clips.filter{it.id!=clip.id && it.position>clip.position && it.position<clip.position+clip.frames && it.position+it.frames>=clip.position+clip.frames}
      incoming.forEach{next->
       val overlap=clip.position+clip.frames-next.position
       Text("Crossfade candidate: outgoing ${SpokenRefs.clip(p,clip.id)}, incoming ${SpokenRefs.clip(p,next.id)}, overlap ${MultitrackStatus.clockMs(overlap,p.rate)}. No clip moves. Existing outgoing fade-out/incoming fade-in are replaced. Other edge fades must still fit. Linear preserves unity for identical aligned sources; equal-power can boost correlated sound. Listen before saving.")
       ClipFades.Curve.values().forEach{curve->TextButton(enabled=!busy,onClick={try{update(ClipFades.crossfade(p,clip.id,next.id,curve));issue="Crossfade applied: "+cname+" to "+SpokenRefs.clip(p,next.id)+", "+MultitrackStatus.clockMs(overlap,p.rate)+", "+ClipFades.spoken(curve);accessibilityView.announceForAccessibility(issue)}catch(e:Exception){issue=e.message ?: "Invalid crossfade"}}){Text("Crossfade to "+SpokenRefs.clip(p,next.id)+", "+ClipFades.spoken(curve))}}
      }
      Text("Transfer keeps this clip's current timeline position and moves only its edit decisions.")
      for(target in p.tracks.filter{it.id!=track.id})TextButton(enabled=!busy,onClick={try{update(MultitrackEdits.transfer(p,MultitrackEdits.Selection(clips=setOf(clip.id)),target.id,movementLocks))}catch(e:Exception){issue=e.message ?: "Clip transfer failed"}}){Text("Move clip to track: "+target.name)}
      val clipLengthMs=Math.round(clip.frames*1000.0/p.rate)
      var trimFromMs by remember(clip.sourceStart,clip.frames){mutableStateOf(0L)}
      var trimUntilMs by remember(clip.sourceStart,clip.frames){mutableStateOf(clipLengthMs)}
      var splitAtMs by remember(clip.sourceStart,clip.frames){mutableStateOf(clipLengthMs/2)}
      HundredthsField("Trim start offset, "+cname,trimFromMs,{v->when{v<0L->"An offset cannot be negative.";v>=clipLengthMs->"The clip is only "+SpokenTime.length(clipLengthMs)+" long.";else->null}},{trimFromMs=it},{accessibilityView.announceForAccessibility(it)})
      HundredthsField("Trim end offset, "+cname,trimUntilMs,{v->when{v<=0L->"The end offset must be more than nothing.";v>clipLengthMs->"The clip is only "+SpokenTime.length(clipLengthMs)+" long.";else->null}},{trimUntilMs=it},{accessibilityView.announceForAccessibility(it)})
      Text("Trimming preserves the kept audio's existing timeline position. The trim end is where the kept audio stops.")
      TextButton(enabled=!busy,onClick={try{require(track.id !in movementLocks){"Track movement is locked"};update(p.trim(clip.id,TrimPlan.msToFrames(trimFromMs,p.rate),TrimPlan.msToFrames(trimUntilMs,p.rate)))}catch(e:Exception){issue="Trim needs a start before the end, inside the clip, which is "+MultitrackStatus.clockMs(clip.frames,p.rate)+" long."}}){Text("Apply trim decisions")}
      HundredthsField("Split offset, "+cname,splitAtMs,{v->when{v<=0L->"The split must be after the start.";v>=clipLengthMs->"The split must be before the end.";else->null}},{splitAtMs=it},{accessibilityView.announceForAccessibility(it)})
      TextButton(enabled=!busy,onClick={try{require(track.id !in movementLocks){"Track movement is locked"};update(p.split(clip.id,TrimPlan.msToFrames(splitAtMs,p.rate),"c"+UUID.randomUUID().toString().replace("-","")))}catch(e:Exception){issue="Split offset must be greater than zero and less than "+MultitrackStatus.clockMs(clip.frames,p.rate)}}){Text("Split clip decisions")}
     }
    }
   }
   TextButton(enabled=!busy,onClick={renderOpen=true}){Text("Render")}
   TextButton(enabled=!busy,onClick={saveOpen=true}){Text("Save project")}
   TextButton(enabled=!busy,onClick={perform{folderList=withContext(Dispatchers.IO){ProjectSaver.list(ProjectSaveOptions.store(context).folder())}}}){Text("Open project from the Project folder")}
   TextButton(enabled=!busy,onClick={speakConversion(p);exportTarget=File(RecorderService.recordingsDir(),"Multitrack_"+System.currentTimeMillis()+"_"+UUID.randomUUID()+".wav")}){Text("Save separate mixed master")}
   TextButton(enabled=!busy && MultitrackStatus.filters(p).isNotEmpty(),onClick={speakConversion(p);bypassPick=true}){Text("Hear with one filter bypassed")}
   TextButton(enabled=!busy,onClick={speakConversion(p);preview=null;perform{
    val snapshot=p;val output=File(directory,"preview_"+UUID.randomUUID()+".wav")
    val report=withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,snapshot,output,opener){!isActive}}
    currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;previewLabel="mixed, with filters";resumeMs=0;preview=output;sayStatus("Mixed preview ready. Peak ${SpokenLevel.peak(report.samplePeak)}, ${SpokenFormat.overrange(report.overrangeSamples)}. Playback clamps overrange; no limiter applies unless you added one.")
   }}){Text("Render mixed preview")}
   TextButton(enabled=!busy,onClick={perform{
    val entry=withContext(Dispatchers.IO){recovery.save(p)}
    sayStatus("Private decision checkpoint written: "+entry.filename+". This does not mark the project saved.")
   }}){Text("Write private recovery checkpoint")}
   TextButton(enabled=!busy,onClick={perform{
    val output=withContext(Dispatchers.IO){val folder=File(context.filesDir,"multitrack_projects").apply{check(isDirectory || mkdirs())};File(folder,"project_"+System.currentTimeMillis()+"_"+UUID.randomUUID()+".vrm").also{MultitrackProjectFile.saveNew(p,it)}}
    savedBaseline=p
    sayStatus("Project saved privately: "+output.name+". Source references only, no audio embedded.")
   }}){Text("Save project decisions")}
  }
  Text(status);SpokenNotice(issue)
  if(busy){Text("Working");TextButton(onClick={job?.cancel()}){Text("Cancel operation")}}
 }
 project?.let{p->TrackNavAndRegionBar(p,selection,movementStep.frames(p.rate),!busy,onSelectTrack={chooseSelection(MultitrackEdits.Selection(tracks=setOf(it)))},onRegion={ds,de->hub.adjustRegion(ds,de)},say={say(it)})
 TimelineMovementBar(p,selection,movementLocks,!busy,history.isNotEmpty(),step=movementStep,onStep={movementStep=it},ripple=movementRipple,onRipple={r->project=project?.copy(ripple=r)},onMove={delta,ripple,tolerance->
  moveSelection(selection,delta,ripple,tolerance)
 },onClear={chooseSelection(MultitrackEdits.Selection())},onUndo={undo()},onCommands={selectedCommands=true},onFilters={
  if(selection.clips.size==1 && selection.tracks.isEmpty()){filterInitial=null;filterEdit="clip" to selection.clips.single()}
  else if(selection.tracks.size==1 && selection.clips.isEmpty()){filterInitial=null;filterEdit="track" to selection.tracks.single()}
  else issue="Select one track or one clip for its filter settings"
 },onDescribe={timelineClip=selection.clips.singleOrNull();timeline=true},onLock={
  val ids=p.tracks.filter{it.id in selection.tracks || it.clips.any{c->c.id in selection.clips}}.map{it.id}.toSet()
  movementLocks=if(ids.all{it in movementLocks})movementLocks-ids else movementLocks+ids
 },onReorder={direction->try{val id=selection.tracks.single();require(id !in movementLocks){"Track movement is locked"};update(MultitrackEdits.reorderTrack(p,id,direction))}catch(e:Exception){issue=e.message}},onTransfer={target,atCursor->try{val r=SelectionMoves.transfer(p,selection,target,if(atCursor)hub.cursor() else null,movementLocks);chooseSelection(MultitrackEdits.Selection(clips=r.ids));update(r.project);accessibilityView.announceForAccessibility(SelectionMoves.speak(r.project,r,if(atCursor)"Transferred, starting at the cursor" else "Transferred, same start"))}catch(e:Exception){issue=e.message;accessibilityView.announceForAccessibility(e.message ?: "Transfer refused")}})}
 // The start and the end of the mix are on screen in every state. While a rendered preview is showing they sit on the player
 // bar; before that, and with no project open, this row carries the same pair so they are never missing.
 if(project?.let{p->!((p.effects.isEmpty || TrackPrerender.liveSupported(p.effects)) && preview==null)} != true)
  MixPairRow(project,{next->update(next)}){say(it)}
 LaunchedEffect(Unit){HearWithFilter.enabled=true;HearWithFilter.bypassed=emptySet()}
 project?.let{p->if((p.effects.isEmpty || TrackPrerender.liveSupported(p.effects)) && preview==null)key("live"){LiveMixBar(trackListen?.let{id->if(p.tracks.any{it.id==id})TrackPanel.alone(p,id) else null} ?: p,opener,resumeMs,busy,onPosition={resumeMs=it},hub=hub)}}
 project?.let{p->if(!((p.effects.isEmpty || TrackPrerender.liveSupported(p.effects)) && preview==null))(if(abPlain)previewPlain else preview)?.let{shown->key(shown.absolutePath){MultitrackPlayerBar(p,shown,resumeMs,previewLabel+(if(abPlain)" (A/B: filters off)" else ""),busy,onPosition={resumeMs=it},
   onUnmuteAll={update(MultitrackStatus.unmuteAll(p))},onUnsoloAll={update(MultitrackStatus.unsoloAll(p))},
   onMixPair={s,e->project?.let{cur->update(cur.copy(mixStartFrame=s,mixEndFrame=e))}},
   onToggleAb={if(abPlain){abPlain=false}else if(previewPlain!=null){abPlain=true}else perform{
    val out=File(directory,"plain_"+UUID.randomUUID()+".wav");val plainProject=p.copy(effects=MultitrackEffects())
    withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,plainProject,out,opener){!isActive}}
    currentCoroutineContext().ensureActive();previewPlain=out;abPlain=true;sayStatus("Without filters rendered. A/B switches between with and without at the same position.")}})}}}
 MultitrackQuickBar{runCommand(it)}
 }}}}
 if(selectedCommands)project?.let{p->SelectedTargetCommands(p,selection,movementLocks,onUpdate={update(it)},onEq={kind,id->
  selectedCommands=false
  val engine=EqEngine();(if(kind=="track")p.eq.tracks[id] else p.eq.clips[id])?.applyTo(engine)
  eqEdit=Triple(kind,id,engine)
 },onRemove={kind,id->selectedCommands=false;removeDecision=kind to id},onDismiss={selectedCommands=false})}
 if(gotoOpen)AlertDialog(onDismissRequest={gotoOpen=false},title={Text("Go to time")},text={Column{
  Text("Type the time from the start of the project as hours, minutes, seconds and hundredths. The hundredths place runs 0 to 99. The cursor goes there and it says which clip is under it on each track.")
  HundredthsField("Time from the project start",gotoMs,{v->if(v<0L)"A time cannot be negative." else null},{gotoMs=it},{accessibilityView.announceForAccessibility(it)})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val j=CursorJumps.goTo(p,TrimPlan.msToFrames(gotoMs,p.rate));gotoOpen=false;hub.moveCursor(j.frame);say(j.spoken)}catch(e:Exception){say(e.message ?: "Not a time")}}}){Text("Go")}},
  dismissButton={TextButton(onClick={gotoOpen=false}){Text("Cancel")}})
 if(shiftOpen)AlertDialog(onDismissRequest={shiftOpen=false},title={Text("Shift selection by tracks")},text={Column{
  Text("Type how many tracks to move. 1 is one track down, -1 is one track up. Every selected clip keeps its start time and its place relative to the others. A track that does not exist or is locked stops the move. Clips may overlap; it tells you.")
  OutlinedTextField(value=shiftText,onValueChange={shiftText=it},singleLine=true,label={Text("Number of tracks, minus for up")})}},
  confirmButton={TextButton(onClick={val p=project;if(p!=null){try{val n=requireNotNull(shiftText.trim().toIntOrNull()){"Type a whole number such as 1 or -2"};val r=SelectionMoves.shiftTracks(p,selection,n,movementLocks);shiftOpen=false;chooseSelection(MultitrackEdits.Selection(clips=r.ids));update(r.project);say(SelectionMoves.speak(r.project,r,"Moved "+Math.abs(n)+(if(Math.abs(n)==1)" track " else " tracks ")+(if(n>0)"down" else "up")))}catch(e:Exception){say(e.message ?: "Move refused")}}}){Text("Move")}},
  dismissButton={TextButton(onClick={shiftOpen=false}){Text("Cancel")}})
 if(insertOpen)project?.let{p->
  val tid=InsertFile.targetTrack(p,selection);val tname=tid?.let{id->p.tracks.first{it.id==id}.name}
  AlertDialog(onDismissRequest={insertOpen=false},title={Text("Insert a file at the cursor")},
   text={Column(Modifier.verticalScroll(rememberScrollState())){
    Text("Cursor: "+MultitrackStatus.clockMs(hub.cursor(),p.rate)+". The first file starts exactly there.")
    Text(if(tname!=null)"Track: "+tname+" (the selected track)" else "Track: a new track named after the first file. Select one track first to use it instead.")
    TextButton(onClick={insertPush=!insertPush},modifier=Modifier.semantics{contentDescription="Mode, now "+(if(insertPush)"push later" else "overlay")+". Tap to switch"}){Text("Mode: "+(if(insertPush)"Push later" else "Overlay"))}
    Text(if(insertPush)"Push later: a clip under the cursor is split, and later clips move later to make room. Clips with fades under the cursor stop it." else "Overlay: nothing moves. The file sits over whatever is there.")
    Text("Several files go one after another from the cursor, in the order picked. The files stay where they are. The sample rate must match the project.")
   }},
   confirmButton={TextButton(onClick={insertPicker.launch(arrayOf("audio/*","application/octet-stream"))}){Text("Pick file or files")}},
   dismissButton={TextButton(onClick={insertOpen=false}){Text("Cancel")}})
 }
 if(pendingUris.isNotEmpty())AlertDialog(onDismissRequest={pendingUris=emptyList()},title={Text(clipCount(pendingUris.size)+" picked")},
  text={Column(Modifier.verticalScroll(rememberScrollState())){
   Text("Placing them "+(if(importMode==MultitrackImport.Mode.OWN_TRACKS)"each on its own new track" else "one after another on the same track")+". This is the saved choice; you can switch it below before adding.")
   Text(if(importMode==MultitrackImport.Mode.OWN_TRACKS)"Separate tracks play at the same time, so clips that follow one another will overlap." else "One after another never overlaps: each clip starts where the previous one ends, in the order they were picked.")
   Text("Nothing is copied or moved; the files stay where they are.")
  }},
  confirmButton={Column{
   TextButton(onClick={importPicked(importMode)}){Text("Add them "+(if(importMode==MultitrackImport.Mode.OWN_TRACKS)"each on its own new track" else "one after another on the same track"))}
   TextButton(onClick={
    importMode=if(importMode==MultitrackImport.Mode.OWN_TRACKS)MultitrackImport.Mode.ONE_AFTER_ANOTHER else MultitrackImport.Mode.OWN_TRACKS
    Settings(context).multitrackImportOwnTracks=importMode==MultitrackImport.Mode.OWN_TRACKS
    sayStatus("Now placing them "+(if(importMode==MultitrackImport.Mode.OWN_TRACKS)"each on its own new track" else "one after another on the same track")+". This is remembered.")
   }){Text("Switch to "+(if(importMode==MultitrackImport.Mode.OWN_TRACKS)"each on its own new track" else "one after another on the same track"))}
  }},
  dismissButton={TextButton(onClick={pendingUris=emptyList()}){Text("Cancel")}})
 renameFor?.let{tid->AlertDialog(onDismissRequest={renameFor=null},title={Text("Rename track")},text={OutlinedTextField(value=renameText,onValueChange={renameText=it},singleLine=true,label={Text("Track name")})},
  confirmButton={TextButton(onClick={try{project?.let{p->update(MultitrackImport.rename(p,tid,renameText))};renameFor=null}catch(e:Exception){issue=e.message}}){Text("Save name")}},dismissButton={TextButton(onClick={renameFor=null}){Text("Cancel")}})}
 if(bypassPick)project?.let{p->AlertDialog(onDismissRequest={bypassPick=false},title={Text("Bypass which filter?")},text={Column(Modifier.verticalScroll(rememberScrollState())){Text("Only for listening. The project is not changed.");if(p.effects.isEmpty || TrackPrerender.liveSupported(p.effects))TextButton(onClick={bypassPick=false;HearWithFilter.bypassed=emptySet();sayStatus("All filters are heard again.")}){Text("Hear all filters again")};MultitrackStatus.filters(p).forEach{ref->TextButton(onClick={bypassPick=false;if(preview==null && (p.effects.isEmpty || TrackPrerender.liveSupported(p.effects))){HearWithFilter.bypassed=HearWithFilter.bypassed+ref.itemId;sayStatus("Live: "+ref.label+" is bypassed for listening only. Choose Hear all filters again to go back.")} else perform{
    val out=File(directory,"bypass_"+UUID.randomUUID()+".wav");val variant=p.copy(effects=MultitrackStatus.bypassOne(p.effects,ref))
    withContext(Dispatchers.IO){MultitrackEffectsRender.render(context,variant,out,opener){!isActive}}
    currentCoroutineContext().ensureActive();previewPlain=null;abPlain=false;previewLabel="without "+ref.label;preview=out;sayStatus("Rendered with that filter bypassed, same position kept. Use Render mixed preview to go back.")}}){Text(ref.label)}}}},confirmButton={TextButton(onClick={bypassPick=false}){Text("Cancel")}})}
 addEffectFor?.let{(kind,id)->AddEffectDialog(if(kind=="track")"track "+(project?.tracks?.firstOrNull{it.id==id}?.name ?: "") else if(kind=="clip")"clip "+id else "the master",quickStore.load(),{k->filterInitial=k;filterEdit=kind to id;addEffectFor=null},{addEffectFor=null})}
 customizeTrack?.let{tid->project?.let{p->p.tracks.firstOrNull{it.id==tid}?.let{track->
  QuickFiltersDialog(track.name,track.quick ?: quickStore.load(),track.quick==null,quickStore,
   onSave={list->try{update(p.copy(tracks=p.tracks.map{if(it.id==tid)it.copy(quick=list)else it}));customizeTrack=null}catch(e:Exception){issue=e.message}},
   onFollowDefault={try{update(p.copy(tracks=p.tracks.map{if(it.id==tid)it.copy(quick=null)else it}));customizeTrack=null}catch(e:Exception){issue=e.message}},
   onDismiss={customizeTrack=null})}}}
 filterEdit?.let{(kind,id)->project?.let{p->
  val chain=when(kind){"clip"->p.effects.clips[id] ?: OrderedAudioEffects();"track"->p.effects.tracks[id] ?: OrderedAudioEffects();else->p.effects.master}
  val channels=if(kind=="clip")p.sources.single{source->source.id==p.tracks.flatMap{it.clips}.single{it.id==id}.sourceId}.channels else 2
  val initial=remember(kind,id,filterInitial){filterInitial?.let{chain.addInPlace(listOf(it))} ?: chain}
  OrderedEffectsEditor("$kind filter list",initial,hearBox=true,initialSelected=if(filterInitial!=null)initial.items.lastOrNull()?.id else null,onApply={value->
   try{val fx=when(kind){"clip"->p.effects.copy(clips=p.effects.clips+(requireNotNull(id) to value));"track"->p.effects.copy(tracks=p.effects.tracks+(requireNotNull(id) to value));else->p.effects.copy(master=value)};update(p.copy(effects=fx));filterEdit=null}catch(e:Exception){issue=e.message}
  },onDismiss={filterEdit=null},rate=p.rate,channels=channels,onAudition={speakConversion(p);filterAudition=Triple(p,MultitrackEffectsRender.Target(kind,id),it)})
 }}

 eqAudition?.let{(p,target,eq)->FilterAuditionDialog(render={root,cancel->MultitrackEffectsRender.auditionEq(context,root,p,target,eq,opener,cancel)},onDismiss={eqAudition=null})}
 filterAudition?.let{(p,target,chain)->FilterAuditionDialog(render={root,cancel->MultitrackEffectsRender.audition(context,root,p,target,chain,opener,cancel)},onDismiss={filterAudition=null})}
}
