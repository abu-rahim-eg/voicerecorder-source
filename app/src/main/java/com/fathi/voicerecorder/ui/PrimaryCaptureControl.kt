package com.fathi.voicerecorder.ui
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

@Composable internal fun PrimaryCaptureControl(){
 var verificationJob by remember{mutableStateOf<Job?>(null)}
 val latestVerification=rememberUpdatedState(verificationJob)
 DisposableEffect(Unit){onDispose{latestVerification.value?.cancel()}}
 val ctx=LocalContext.current;val scope=rememberCoroutineScope();var show by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)};var page by remember{mutableStateOf<PrimaryCaptureRegistry.Page?>(null)};var publications by remember{mutableStateOf<PrimaryPublicationJournal.Page?>(null)};var error by remember{mutableStateOf<String?>(null)}
 TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{page=withContext(Dispatchers.IO){PrimaryCaptureLibrary.registry(ctx).list()};publications=withContext(Dispatchers.IO){PrimaryCaptureLibrary.journal(ctx).list()};error=null;show=true}catch(e:Exception){error=e.message}finally{busy=false}}}){Text("Primary destination recordings")}
 error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
 if(show)AlertDialog(onDismissRequest={verificationJob?.cancel();show=false},title={Text("Primary destination recordings")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
  if(busy && verificationJob?.isActive==true)TextButton(onClick={verificationJob?.cancel()}){Text("Cancel content verification")}
  error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  Text("Only new captures explicitly designated primary are registered here. No existing files were migrated. Last saved verification is not a current availability guarantee. Provider grants/offline state may prevent opening. Local recovery is retained in the local list. Editing a local recovery never updates this primary document. Rename/delete/continuation/provider editing are not supported here.")
  TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{val result=withContext(Dispatchers.IO){PrimaryRegistryReconciliation.repair(PrimaryCaptureLibrary.registry(ctx),PrimaryCaptureLibrary.journal(ctx))};page=withContext(Dispatchers.IO){PrimaryCaptureLibrary.registry(ctx).list()};publications=withContext(Dispatchers.IO){PrimaryCaptureLibrary.journal(ctx).list()};error="Local phase records reconciled: ${result.registeredJournalIds.size}; unresolved: ${result.unresolved.size}. Provider availability was not verified. No provider files changed."}catch(e:Exception){error="Local reconciliation refused: "+e.message}finally{busy=false}}}){Text("Reconcile local primary metadata only")}
  publications?.let{j->Text("Publication records unreadable: ${j.unreadable}");j.entries.filter{it.phase!=PrimaryPublicationJournal.Phase.REGISTERED}.forEach{e->Text("Unresolved publication: ${e.name}, ${PrimaryPublicationJournal.spoken(e.phase)}. Local recovery: ${e.source}. Provider object: ${e.uri.ifEmpty{"unknown, inspect selected folder"}}. Do not retry automatically or delete an uncertain provider object.")}}
  page?.let{p->Text("Registered: "+counted(p.entries.size,"capture")+"; unreadable registry entries: ${p.unreadable}");if(p.entries.isEmpty())Text("No registered primary captures.");p.entries.forEach{e->HorizontalDivider();Text(e.name);Text("Verified bytes: ${e.bytes}\nSaved: "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(e.created))+"\nLocal recovery: "+e.recoveryPath)
   fun mime()=when(e.name.substringAfterLast('.').lowercase(java.util.Locale.ROOT)){"wav"->"audio/wav";"mp3"->"audio/mpeg";"flac"->"audio/flac";"m4a"->"audio/mp4";"amr"->"audio/amr";else->"audio/ogg"}
   fun launch(action:String){busy=true;scope.launch{try{withContext(Dispatchers.IO){PrimaryCaptureAvailability.check(ctx,e)};val uri=Uri.parse(e.uri);val intent=Intent(action).apply{if(action==Intent.ACTION_VIEW)setDataAndType(uri,mime()) else {type=mime();putExtra(Intent.EXTRA_STREAM,uri)};clipData=android.content.ClipData.newRawUri(e.name,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)};ctx.startActivity(Intent.createChooser(intent,if(action==Intent.ACTION_VIEW)"Open primary recording" else "Share primary recording"));error="Provider name/size matched. Contents were not rehashed; availability may change."}catch(ex:kotlinx.coroutines.CancellationException){throw ex}catch(ex:Exception){error="Primary document not opened: "+ex.message}finally{busy=false}}}
   TextButton(enabled=!busy,onClick={busy=true;verificationJob=scope.launch{try{withContext(Dispatchers.IO){PrimaryCaptureAvailability.check(ctx,e);val job=kotlin.coroutines.coroutineContext;ctx.contentResolver.openInputStream(Uri.parse(e.uri))?.use{PrimaryCaptureContentCheck.verify(e,it){!job.isActive}} ?: throw IllegalStateException("Cannot read primary document")};error="Full current contents match saved byte count and SHA256. No files changed."}catch(ex:kotlinx.coroutines.CancellationException){error="Content verification canceled; no match result recorded.";throw ex}catch(ex:Exception){error="Primary content check failed: "+ex.message}finally{busy=false}}}){Text("Verify current primary contents, read-only")}
   TextButton(enabled=!busy,onClick={launch(Intent.ACTION_VIEW)}){Text("Open primary recording")};TextButton(enabled=!busy,onClick={launch(Intent.ACTION_SEND)}){Text("Share primary recording")}

  }}
 }},confirmButton={TextButton(onClick={verificationJob?.cancel();show=false}){Text("Close")}})
}
