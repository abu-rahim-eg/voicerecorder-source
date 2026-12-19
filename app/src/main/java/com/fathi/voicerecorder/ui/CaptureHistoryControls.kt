package com.fathi.voicerecorder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.fathi.voicerecorder.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Explicit local file actions. Imported claims and subjective review never upgrade declarations. */
@Composable
internal fun CaptureHistoryControls(){
 val ctx=LocalContext.current;val scope=rememberCoroutineScope()
 var busy by remember{mutableStateOf(false)};var status by remember{mutableStateOf<String?>(null)}
 var pending by remember{mutableStateOf<List<CaptureEvidenceHistory.Entry>?>(null)}
 var review by remember{mutableStateOf<CaptureEvidenceHistory.Entry?>(null)}
 var candidates by remember{mutableStateOf<List<CaptureEvidenceHistory.Entry>?>(null)}
 var note by remember{mutableStateOf("")}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null){busy=true;scope.launch{try{val count=withContext(Dispatchers.IO){val page=CaptureEvidence.history(ctx).list(1000);check(!page.truncated && page.corruptFiles==0){"Full readable history required for backup. No partial backup created."};ctx.contentResolver.openOutputStream(uri,"wt")?.use{CaptureEvidenceBackup.export(page.entries,it)} ?: error("Cannot open backup output");page.entries.size};status="Exported $count evidence entries. Backup contains private device signatures, settings and notes, not audio."}catch(e:Exception){status="Backup failed. A partial output may remain: "+e.message}finally{busy=false}}}}
 val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){busy=true;scope.launch{try{pending=withContext(Dispatchers.IO){ctx.contentResolver.openInputStream(uri)?.use{CaptureEvidenceBackup.read(it)} ?: error("Cannot open evidence backup")}}catch(e:Exception){status="Import not started: "+e.message}finally{busy=false}}}}
 Text("Evidence backups contain private device signatures, capture settings and notes, but no recordings. Choose a private location. Imports copy entries and keep their original evidence type, date and environment. They do not verify this device.")
 TextButton(enabled=!busy,onClick={export.launch("capture-evidence.vre")}){Text("Export capture evidence backup")}
 TextButton(enabled=!busy,onClick={import.launch(arrayOf("application/octet-stream","*/*"))}){Text("Import capture evidence backup")}
 TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{candidates=withContext(Dispatchers.IO){CaptureEvidence.history(ctx).list(200).entries.filter{it.kind==CaptureEvidenceHistory.Kind.CAPTURE_OBSERVATION && !it.summary.startsWith("Imported evidence")}};note=""}catch(e:Exception){status=e.message}finally{busy=false}}}){Text("Add listening review to a capture observation")}
 status?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
 pending?.let{entries->AlertDialog(onDismissRequest={if(!busy)pending=null},title={Text("Import evidence copies?")},text={Text(counted(entries.size,"entry","entries")+" validated. Original file is retained. Exact duplicates are skipped. All imported claims are labeled as not reverified. An I/O failure can leave a partial import; retry skips saved duplicates.")},confirmButton={TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{val count=withContext(Dispatchers.IO){CaptureEvidenceBackup.restore(CaptureEvidence.history(ctx),entries)};status="Imported $count entries; existing duplicates skipped.";pending=null}catch(e:Exception){status="Import failed or partially saved: "+e.message;pending=null}finally{busy=false}}}){Text("Import copies")}},dismissButton={TextButton(enabled=!busy,onClick={pending=null}){Text("Cancel")}})}
 candidates?.let{entries->AlertDialog(onDismissRequest={candidates=null},title={Text("Choose original capture observation")},text={Column(Modifier.verticalScroll(rememberScrollState())){Text("Latest 200 entries only. Play the actual saved recording in the library first. This screen does not play or verify it. Imported observations are excluded.");if(entries.isEmpty())Text("No eligible capture observations in this page.");entries.forEach{e->TextButton(onClick={review=e;candidates=null;note=""}){Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(e.time))+"\n"+e.configuration+"\n"+e.summary)}}}},confirmButton={TextButton(onClick={candidates=null}){Text("Close")}})}
 review?.let{entry->AlertDialog(onDismissRequest={if(!busy)review=null},title={Text("Your listening review")},text={Column(Modifier.verticalScroll(rememberScrollState())){Text("User report only, not an automatic test. Describe which actual file you played, what you heard and any route checks. This review refers to the observation at "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.time))+" and retains its environment signature.");OutlinedTextField(value=note,onValueChange={note=it.take(4000)},label={Text("File and listening findings")});Text("No pass result is inferred. Do not include secrets in notes.")}},confirmButton={TextButton(enabled=!busy && note.isNotBlank(),onClick={val text=note;busy=true;scope.launch{try{withContext(Dispatchers.IO){CaptureEvidence.history(ctx).append(CaptureEvidenceHistory.Entry(System.currentTimeMillis(),CaptureEvidenceHistory.Kind.USER_LISTENING_REVIEW,entry.environment,entry.configuration,"User-entered listening report for capture observation time ${entry.time}. Not automatically verified.\n"+text))};status="Listening report saved as user evidence, not device approval.";review=null}catch(e:Exception){status="Review save failed: "+e.message}finally{busy=false}}}){Text("Save my listening report")}},dismissButton={TextButton(enabled=!busy,onClick={review=null}){Text("Cancel")}})}
}
