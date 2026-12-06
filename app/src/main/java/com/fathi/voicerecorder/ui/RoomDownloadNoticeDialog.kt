package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Local notice only. Opening/reading/canceling this dialog never starts network activity. */
@Composable internal fun RoomDownloadNoticeDialog(onCancel:()->Unit){
 val context=LocalContext.current
 var license by remember{mutableStateOf<String?>(null)}
 var failure by remember{mutableStateOf<String?>(null)}
 LaunchedEffect(Unit){try{license=withContext(Dispatchers.IO){context.assets.open("licenses/DereverbRoom-GPL3.txt").bufferedReader(Charsets.UTF_8).use{it.readText()}}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){failure="The bundled licence could not be read. The full licence remains unavailable in this view."}}
 AlertDialog(onDismissRequest=onCancel,title={Text("Room model licence and source",Modifier.semantics{heading()})},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
  Text("Model and licence",Modifier.semantics{heading()})
  Text("Room dereverb by anvuew, ONNX conversion by audiojs. Weights: GPL-3.0. Size: 60,241,089 bytes. Weights are not bundled with the app.")
  Text("Pinned source page",Modifier.semantics{heading()});Text(RoomDownloadNotice.SOURCE)
  Text("Download address",Modifier.semantics{heading()});Text(RoomModel.URL)
  Text("Expected SHA256: "+RoomModel.SHA)
  Text("My intended use",Modifier.semantics{heading()});Text(RoomDownloadNotice.PURPOSE)
  Text(RoomDownloadNotice.WARNING)
  Text("No recording is uploaded. This information screen does not download anything. The separate Download or verify button works directly. An existing exact model is verified and reused rather than downloaded again.")
  Text("Full GNU General Public License version 3",Modifier.semantics{heading()})
  Text(license ?: failure ?: "Loading the bundled licence. No download has started.")
  failure?.let{Text(it)}
 }},confirmButton={TextButton(onClick=onCancel){Text("Close")}})
}
