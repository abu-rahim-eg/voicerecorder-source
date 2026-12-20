package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.*
import java.security.MessageDigest

@Composable
internal fun ModelsDialog(onDismiss: ()->Unit) {
 var showRoomInfo by remember{mutableStateOf(false)}
 if(showRoomInfo)RoomDownloadNoticeDialog(onCancel={showRoomInfo=false})
 val persistent by com.fathi.voicerecorder.LargeModelStore.status.collectAsState()
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val models=com.fathi.voicerecorder.InstalledModelCatalog.models
 var results by remember { mutableStateOf(mapOf<String,String>()) };var busy by remember { mutableStateOf(false) };var job by remember { mutableStateOf<Job?>(null) }
 var inventory by remember { mutableStateOf<com.fathi.voicerecorder.ModelPlacementInventory.Report?>(null) }
 var inventorySnapshot by remember { mutableStateOf<com.fathi.voicerecorder.ModelInventoryHistory.Snapshot?>(null) }
 var historyStatus by remember { mutableStateOf("No historical comparison loaded") }
 var confirmHistorySave by remember { mutableStateOf(false) }
 var inventoryStatus by remember { mutableStateOf("Inventory not run in this window") }
 val inventoryOwner=remember { com.fathi.voicerecorder.ProjectOperationOwner({}, { com.fathi.voicerecorder.AppLog.error("Model inventory ownership failed",it) }) }
 DisposableEffect(inventoryOwner) { onDispose { inventoryOwner.dispose() } }
 var licenseText by remember { mutableStateOf<String?>(null) };var licenseTitle by remember { mutableStateOf("") };var licenseJob by remember { mutableStateOf<Job?>(null) }
 val currentJob=rememberUpdatedState(job);val currentLicenseJob=rememberUpdatedState(licenseJob)
 DisposableEffect(Unit) { onDispose { currentJob.value?.cancel();currentLicenseJob.value?.cancel() } }
 fun historyOperation(save:Boolean) {
  val snapshot=inventorySnapshot ?: return
  val token=inventoryOwner.begin() ?: return
  busy=true;historyStatus=if(save)"Saving historical baseline" else "Loading historical baseline for comparison"
  com.fathi.voicerecorder.AppLog.log(if(save)"Model inventory baseline save requested" else "Model inventory historical comparison requested")
  val operation=scope.launch(start=CoroutineStart.LAZY) {
   try {
    val text=withContext(Dispatchers.IO) {
     ensureActive()
     val store=com.fathi.voicerecorder.ModelInventoryHistoryStore(java.io.File(context.filesDir,"model-inventory-history"))
     if(save){
      val coroutine=kotlin.coroutines.coroutineContext
      store.save(snapshot) { !coroutine.isActive }
      "Historical baseline saved from inventory captured at "+java.util.Date(snapshot.capturedAtMillis)+". This does not verify model bytes now."
     }else{
      val previous=store.load()
      if(previous==null)"No saved baseline. Run an inventory and explicitly save it first."
      else {
       val compared=com.fathi.voicerecorder.ModelInventoryHistory.compare(previous,snapshot)
       "Historical comparison: saved "+java.util.Date(compared.previousAtMillis)+"; current scan "+java.util.Date(compared.currentAtMillis)+". Not observed means not checked in this scan, not deleted.\n"+
        compared.changes.joinToString("\n"){change->change.artifact+" at "+change.location+": "+com.fathi.voicerecorder.ModelInventoryHistory.spoken(change.kind)+". Previous: "+(change.previous?.let{com.fathi.voicerecorder.ModelPlacementInventory.spoken(it.status)+", trusted copy "+(if(it.authoritative)"yes" else "no")} ?: "Not observed")+". Current: "+(change.current?.let{com.fathi.voicerecorder.ModelPlacementInventory.spoken(it.status)+", trusted copy "+(if(it.authoritative)"yes" else "no")} ?: "Not observed")}
      }
     }
    }
    com.fathi.voicerecorder.AppLog.log(if(save)"Historical inventory baseline saved" else "Historical inventory comparison finished")
    if(inventoryOwner.current(token))historyStatus=text
   }catch(e:CancellationException){
    com.fathi.voicerecorder.AppLog.log("Inventory history operation cancelled; recheck saved baseline before retry")
    if(inventoryOwner.current(token))historyStatus="History operation cancelled. A completed atomic save may still have landed; compare before retrying."
    throw e
   }catch(e:Exception){
    com.fathi.voicerecorder.AppLog.error("Inventory history operation failed",e)
    if(inventoryOwner.current(token))historyStatus=e.message ?: "History operation failed"
   }finally{if(inventoryOwner.current(token))busy=false}
  }
  job=operation
  operation.invokeOnCompletion { scope.launch(Dispatchers.Main.immediate){if(job===operation)busy=false};inventoryOwner.complete(token) }
  inventoryOwner.attach(token){operation.cancel()};operation.start()
 }
 if(confirmHistorySave)AlertDialog(onDismissRequest={confirmHistorySave=false},title={Text("Save historical inventory baseline?")},text={Text("Save the last completed inventory in private app storage, replacing any previous baseline. This does not change or verify model files. The saved scan may already be stale.")},confirmButton={TextButton(enabled=!busy,onClick={confirmHistorySave=false;historyOperation(true)}){Text("Save baseline")}},dismissButton={TextButton(onClick={confirmHistorySave=false}){Text("Cancel")}})
 val modelFolderPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){tree->if(tree!=null)try{com.fathi.voicerecorder.ModelFolder.choose(context,tree);results=results+("Models folder" to ("Models folder saved as "+com.fathi.voicerecorder.ModelFolder.describe(context)))}catch(e:Exception){results=results+("Models folder" to (e.message ?: "That folder could not be used"))}}
 AlertDialog(onDismissRequest=onDismiss,title={ Text("Models and licenses") },text={ Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())) {
  Text("Models folder",style=MaterialTheme.typography.titleMedium)
  Text("Large models live in the folder you choose, so they stay if the app is deleted. Right now it is "+com.fathi.voicerecorder.ModelFolder.describe(context)+".")
  TextButton(enabled=!busy,onClick={modelFolderPicker.launch(null)}){Text("Choose the models folder")}
  SpokenNotice(results["Models folder"])
  HorizontalDivider()
  Text("GTCRN and Silero use their bundled pins, or a verified private exact-pin recovery copy if the installed asset fails. Room uses its explicitly selected reusable folder, or its existing default reusable location if no folder is selected. Integrity verification reads exact pinned bytes; it does not run inference or prove device compatibility. Launch maintenance verifies current pins. External model downloads and network repairs require your explicit action. Existing exact local bytes may be reused or copied while preserving prior files. Daily upstream metadata checks only report candidates; they never download or install a new revision. No legacy inference fallback or automatic legacy deletion. Native libraries remain installed with the app and are not neural model files.")
  Text("Storage proposal: keep small authoritative bundled assets unchanged. Verify the selected Room model before use. Exact default Room bytes can be copied to a missing selected destination, without removing the default model. Any legacy duplicates must be inventoried, backed up and checked byte-for-byte before separate explicit cleanup approval. Unknown files are untouched. Corrupt regular model files are preserved before exact-pin repair. Check Diagnostics for maintenance results. The manual inventory below checks only known model locations, not the whole device.")
  HorizontalDivider()
  Text("DeepFilterNet3 standard",style=MaterialTheme.typography.titleMedium)
  Text("Optional external standard model,7,983,136 bytes. Not low-lookahead and not bundled. Fixed official source revision, no automatic downloads or updates. 48 kilohertz working rate offline; stereo is processed per channel. Android memory/speed/listening acceptance open. Default native attenuation 100 dB, post-filter off. Attenuation, post-filter beta, advanced local-SNR thresholds and reset are available in ordered-filter settings. Wet mix is separate.")
  TextButton(enabled=!busy,onClick={busy=true;results=results+("DeepFilter" to "Downloading or verifying fixed standard model");job=scope.launch{
   try{withContext(Dispatchers.IO){val c=currentCoroutineContext();com.fathi.voicerecorder.DeepFilterModel.download{!c.isActive}};results=results+("DeepFilter" to "Exact standard model verified; available in ordered filter lists.")}
   catch(e:CancellationException){throw e}catch(e:Exception){results=results+("DeepFilter" to (e.message ?: "Download failed"))}finally{busy=false}
  }}){Text("Download or verify standard DeepFilterNet3")}
  SpokenNotice(results["DeepFilter"])
  TextButton(enabled=!busy,onClick={licenseTitle="DeepFilterNet MIT";licenseJob=scope.launch{licenseText=withContext(Dispatchers.IO){context.assets.open("licenses/DeepFilterNet-MIT.txt").bufferedReader().use{it.readText()}}}}){Text("Read DeepFilterNet license")}
  HorizontalDivider()
  Text("FullSubNet 58-epoch",style=MaterialTheme.typography.titleMedium)
  Text("External optional model, not bundled. 22,559,146 bytes total, two pinned stateful ONNX files. 16 kilohertz working rate, offline only; a working copy is converted there and back, stereo per channel. Host waveform parity passed; Android memory, speed and listening quality remain unqualified. No audio is uploaded. Drive primary, GitHub fallback. Download only starts with the button, never automatically. No auto-update. Existing invalid files are kept unchanged.")
  Text("MIT, copyright 2020 Xiang Hao. Derived from Audio-WestlakeU/FullSubNet official 58-epoch checkpoint, not an upstream Android release.")
  TextButton(enabled=!busy,onClick={licenseTitle="FullSubNet MIT";licenseJob=scope.launch{licenseText=withContext(Dispatchers.IO){context.assets.open("licenses/FullSubNet-MIT.txt").bufferedReader().use{it.readText()}}}}){Text("Read FullSubNet license")}
  TextButton(enabled=!busy,onClick={busy=true;results=results+("FullSubNet" to "Downloading fixed model files");job=scope.launch{
   try{withContext(Dispatchers.IO){val c=currentCoroutineContext();com.fathi.voicerecorder.FullSubNetModelStore.download{!c.isActive}};results=results+("FullSubNet" to "Both model pins verified. Available in ordered filter lists.")}
   catch(e:CancellationException){throw e}catch(e:Exception){results=results+("FullSubNet" to (e.message ?: "Download failed"))}finally{busy=false}
  }}){Text("Download or verify FullSubNet models")}
  SpokenNotice(results["FullSubNet"])
  HorizontalDivider()
  Text("Read-only model inventory",style=MaterialTheme.typography.titleMedium)
  Text("Checks bundled assets and only the known reusable model locations. Does not search the whole device, request access, download, migrate or delete. Provider reads can take time; cancellation waits for the current provider call to return. Results describe bytes read during this check, not a permanent guarantee.")
  Text(inventoryStatus)
  TextButton(enabled=!busy,onClick={
   val token=inventoryOwner.begin()
   if(token!=null) {
    busy=true;inventory=null;inventorySnapshot=null;historyStatus="No historical comparison loaded";inventoryStatus="Checking known model locations"
    com.fathi.voicerecorder.AppLog.log("Read-only model inventory requested; no migration or download")
    val operation=scope.launch(start=CoroutineStart.LAZY) {
     try {
      val report=withContext(Dispatchers.IO) {
       val coroutine=kotlin.coroutines.coroutineContext
       com.fathi.voicerecorder.AndroidModelInventory.scan(context.applicationContext) { !coroutine.isActive }
      }
      com.fathi.voicerecorder.AppLog.log("Read-only model inventory finished: "+report.report.rows.joinToString("; "))
      if(inventoryOwner.current(token)){inventory=report.report;inventorySnapshot=report.snapshot;inventoryStatus="Read-only inventory finished. No files changed."}
     } catch(e:CancellationException) {
      com.fathi.voicerecorder.AppLog.log("Read-only model inventory cancelled; no files changed")
      if(inventoryOwner.current(token))inventoryStatus="Inventory cancelled. No files changed."
      throw e
     } catch(e:Exception) {
      com.fathi.voicerecorder.AppLog.error("Read-only model inventory failed; no files changed",e)
      if(inventoryOwner.current(token))inventoryStatus=e.message ?: "Inventory unavailable. No files changed."
     } finally { if(inventoryOwner.current(token))busy=false }
    }
    job=operation
    operation.invokeOnCompletion {
     scope.launch(Dispatchers.Main.immediate) { if(job===operation)busy=false }
     inventoryOwner.complete(token)
    }
    inventoryOwner.attach(token) { operation.cancel() }
    operation.start()
   }
  }) { Text("Run read-only model inventory") }
  inventory?.let { report ->
   for(row in report.rows)Text(row)
   for(action in report.actions)Text(action)
  }
  inventorySnapshot?.let { snapshot ->
   Text("Last scan captured: "+java.util.Date(snapshot.capturedAtMillis)+". Historical data, not a live guarantee.")
   TextButton(enabled=!busy,onClick={confirmHistorySave=true}){Text("Save historical inventory baseline")}
   TextButton(enabled=!busy,onClick={historyOperation(false)}){Text("Compare scan with saved baseline")}
  }
  Text(historyStatus)
  for(model in models) {
   HorizontalDivider();Text(model.name,style=MaterialTheme.typography.titleMedium)
   Text("Required input: "+model.requirement);Text("Pinned size: "+model.bytes+" bytes");Text(model.provenance);Text("SHA256: "+model.sha)
   if(model.bytes>5_000_000) Text("Persistent folder status: " + (persistent[model.asset]?.let{com.fathi.voicerecorder.PersistentModelStore.spoken(it)} ?: "Not checked"))
   SpokenNotice(results[model.asset] ?: "Not checked in this window")
   TextButton(enabled=!busy,onClick={ busy=true;results=results+(model.asset to "Checking installed asset")
    job=scope.launch { try {
     val result=withContext(Dispatchers.IO) {
      val coroutine=kotlin.coroutines.coroutineContext
      com.fathi.voicerecorder.LargeModelStore.read(context,model.asset,model.bytes,model.sha) { !coroutine.isActive }
      "Verified exact size and SHA256. Inference/device acceptance remains unverified."
     };results=results+(model.asset to result)
    } catch(e: CancellationException) { throw e } catch(e: Exception) { results=results+(model.asset to (e.message ?: "Cannot verify installed model")) } finally { busy=false } }
   }) { Text(if(model.bytes>5_000_000) "Prepare or verify reusable model" else "Verify installed model") }
   if(model.bytes>5_000_000) TextButton(enabled=!busy,onClick={busy=true;results=results+(model.asset to "Downloading or verifying reusable model");job=scope.launch {
    try { withContext(Dispatchers.IO) {val coroutine=kotlin.coroutines.coroutineContext;com.fathi.voicerecorder.LargeModelStore.download(model.asset) {!coroutine.isActive} };results=results+(model.asset to "Reusable model verified. Exact pinned bytes, no automatic update.") }
    catch(e: CancellationException) {throw e} catch(e:Exception) {results=results+(model.asset to (e.message ?: "Download failed; existing files unchanged"))} finally {busy=false}
   }}) {Text("Download or verify reusable model")}
   for(name in model.licenses) TextButton(onClick={ licenseTitle=name;licenseText="Loading license";licenseJob?.cancel();licenseJob=scope.launch {
    licenseText=try { withContext(Dispatchers.IO) { context.assets.open("licenses/"+name).bufferedReader(Charsets.UTF_8).use { it.readText() } } } catch(e: CancellationException) { throw e } catch(_: Exception) { "Cannot read bundled license" }
   } }) { Text("Read "+name) }
  }
  if(busy) TextButton(onClick={job?.cancel()}) {Text("Cancel model operation")}
  TextButton(onClick={showRoomInfo=true}){Text("Room model licence, pinned source and file details")}
  Text("Room dereverb weights use GPL-3.0 and are not bundled. Reading this license is not distribution clearance. Corresponding-source/license compatibility review remains open before redistribution.")
  Text("GTCRN and Silero remain bundled small assets; private exact-pin repair does not remove them from the APK. Their integrity checks do not remove model bytes from updates. Room is not bundled; NSNet2 models have been removed. These paths are intentionally not presented as a complete no-model-in-APK migration.")
  Text("libvorbis 1.3.7, libogg 1.3.6, SpeexDSP, pinned legacy WebRTC NSx and LAME are native libraries, not neural models. They remain local. ONNX Runtime 1.23.2 is the inference runtime; Android notice completeness still requires review.")
  for(name in listOf("WebRTC-NSx-LICENSE.txt","WebRTC-NSx-PATENTS.txt","WebRTC-NSx-AUTHORS.txt","DereverbRoom-GPL3.txt","libvorbis-1.3.7-COPYING.txt","libogg-1.3.6-COPYING.txt","SpeexDSP-COPYING.txt","LAME-LGPL2.txt","LAME-LICENSE.txt","ONNXRuntime-MIT.txt","ONNXRuntime-1.23.2-ThirdPartyNotices.txt")) TextButton(onClick={ licenseTitle=name;licenseText="Loading license";licenseJob?.cancel();licenseJob=scope.launch {
   licenseText=try { withContext(Dispatchers.IO) { context.assets.open("licenses/"+name).bufferedReader(Charsets.UTF_8).use { it.readText() } } } catch(e: CancellationException) { throw e } catch(_: Exception) { "Cannot read bundled license" }
  } }) { Text("Read "+name) }
 } },confirmButton={ TextButton(onClick=onDismiss) { Text("Close") } })
 licenseText?.let { text ->AlertDialog(onDismissRequest={ licenseJob?.cancel();licenseText=null },title={ Text(licenseTitle) },text={ Text(text,Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())) },confirmButton={ TextButton(onClick={ licenseJob?.cancel();licenseText=null }) { Text("Close license") } }) }
}
