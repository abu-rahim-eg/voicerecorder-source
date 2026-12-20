package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

@Composable
internal fun FlacExportDialog(recording: Recording,onDismiss: () -> Unit) {
    var inputDescription by remember{mutableStateOf<String?>(null)}
    var preparePcm16 by remember{mutableStateOf(false)}
    var prepared by remember{mutableStateOf<Recording?>(null)}
    if(preparePcm16)Pcm16PreparationDialog(recording,onDismiss={preparePcm16=false},onPrepared={prepared=it;preparePcm16=false})
    prepared?.let{input->FlacExportDialog(input){prepared=null}}
    val scope=rememberCoroutineScope();var level by remember { mutableStateOf(5) };var busy by remember { mutableStateOf(false) };var message by remember { mutableStateOf<String?>(null) };var job by remember { mutableStateOf<Job?>(null) }
    val currentJob=rememberUpdatedState(job);DisposableEffect(Unit) { onDispose { currentJob.value?.cancel() } }
 LaunchedEffect(recording.file){try{inputDescription=withContext(Dispatchers.IO){val i=WavIO.read(recording.file);require(i.encoding==1 && i.bits in listOf(16,24)){"Needs PCM16 or PCM24 WAV. Prepare an explicit integer copy first; no silent conversion."};"${SettingsNormalization.rateText(i.sampleRate)},${i.bits}-bit integer,${i.channels} channels retained"}}catch(e:CancellationException){throw e}catch(e:Exception){message=e.message}}
 val speechView=LocalView.current
 LaunchedEffect(message){message?.let{speechView.announceForAccessibility(it)}}
    AlertDialog(onDismissRequest=onDismiss,title={ Text("Export FLAC copy") },text={ Column(Modifier.heightIn(max=600.dp)) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
        FileEffectsStrip(recording.file,!busy)
        TextButton(enabled=!busy,onClick={preparePcm16=true}){Text("Prepare separate PCM16 input / preview")}
        Text("PCM16/24 WAV only. FLAC preserves the selected integer PCM exactly. Original rate, depth and channels are retained. Compression level changes encoding work and size, not audio quality.")
        inputDescription?.let{Text("Output: FLAC, level $level, $it. No PCM conversion.")}
        EffectValueControl("FLAC compression level",level,0..8,"",!busy) { level=it }
        Text("Uses libFLAC with sample verification during encoding. Output metadata must match rate, depth, channels and length. No format fallback.")
        if(busy) Text("Encoding and checking lossless output locally. Close to cancel before publication.")
        message?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
        }
        FilePreviewPlayer(recording.file)
    } },confirmButton={ TextButton(enabled=!busy && inputDescription!=null,onClick={
        busy=true;val selected=level
        job=scope.launch {
            try {
                val name=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext
                    val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_FLAC_"+UUID.randomUUID().toString().take(8)+".flac")
                    LosslessFlacExport.render(recording.file,target,selected) { !coroutine.isActive };target.name
                };message="Saved lossless-verified FLAC: "+name+". Level $selected,$inputDescription. Original unchanged."
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("FLAC export failed",e);message=e.message ?: "FLAC export failed. Original unchanged." }
            finally { busy=false }
        }
    }) { Text("Save separate FLAC") } },dismissButton={ TextButton(onClick=onDismiss) { Text("Close") } })
}
