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
internal fun Mp3ExportDialog(recording: Recording,onDismiss: () -> Unit) {
    var accepted by remember{mutableStateOf(false)}
    var channels by remember{mutableStateOf<Int?>(null)}
    var preparePcm16 by remember{mutableStateOf(false)}
    var prepared by remember{mutableStateOf<Recording?>(null)}
    if(preparePcm16)Pcm16PreparationDialog(recording,onDismiss={preparePcm16=false},onPrepared={prepared=it;preparePcm16=false})
    prepared?.let{input->Mp3ExportDialog(input){prepared=null}}
    val scope=rememberCoroutineScope();var bitrate by remember { mutableStateOf(128) }
    var busy by remember { mutableStateOf(false) };var message by remember { mutableStateOf<String?>(null) };var rate by remember { mutableStateOf<Int?>(null) };var job by remember { mutableStateOf<Job?>(null) }
    val currentJob=rememberUpdatedState(job)
    DisposableEffect(Unit) { onDispose { currentJob.value?.cancel() } }
    LaunchedEffect(Unit) {
        try { rate=withContext(Dispatchers.IO) { val info=WavIO.read(recording.file);require(info.bits==16 && info.encoding==1 && Mp3WavExport.bitrates(info.sampleRate).isNotEmpty()) { "Needs a 16-bit PCM WAV at 16 kilohertz, 44100 hertz or 48 kilohertz. Nothing is converted for you." };channels=info.channels;info.sampleRate } }
        catch(e: CancellationException) { throw e }
        catch(e: Exception) { message=e.message ?: "Cannot inspect WAV" }
    }
 val speechView=LocalView.current
 LaunchedEffect(message){message?.let{speechView.announceForAccessibility(it)}}
    AlertDialog(onDismissRequest=onDismiss,title={ Text("Export MP3 copy") },text={ Column(Modifier.heightIn(max=600.dp)) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
        FileEffectsStrip(recording.file,!busy)
        TextButton(enabled=!busy,onClick={preparePcm16=true}){Text("Prepare separate PCM16 input / preview")}
        Text("LAME 4.0, constant bitrate, original rate and channels. MP3 is lossy. Original WAV stays unchanged. This is file export, not MP3 recording.")
        rate?.let { r -> for(value in Mp3WavExport.bitrates(r)) TextButton(enabled=!busy,onClick={ bitrate=value;accepted=false }) { Text((if(value==bitrate) "Selected: " else "")+value+" kbps") } }
        rate?.let{Text("Output: MP3,$bitrate kbps,$it Hz,${channels ?: 0} channels preserved. Input:16-bit integer; MP3 has no PCM depth setting.")}
        BypassControl("I accept lossy MP3 re-encoding for this copy",accepted,!busy){accepted=it}
        Text("Gapless delay/padding tag is written; players may handle duration differently.")
        if(busy) Text("Encoding locally. Close to cancel before publication.")
        message?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
        }
        FilePreviewPlayer(recording.file)
    } },confirmButton={ TextButton(enabled=!busy && accepted && rate!=null,onClick={
        require(accepted);busy=true;val selected=bitrate
        job=scope.launch {
            try {
                val name=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext;val info=WavIO.read(recording.file)
                    val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_"+selected+"kbps_"+UUID.randomUUID().toString().take(8)+".mp3")
                    LameRuntime(info.sampleRate,info.channels,selected).use { encoder -> Mp3WavExport.render(recording.file,target,encoder) { !coroutine.isActive } };target.name
                };message="Saved separate MP3: "+name+". $selected kbps, ${rate} Hz, ${channels} channels preserved. Lossy re-encoding from 16-bit input. Original unchanged."
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("MP3 export failed",e);message=e.message ?: "MP3 export failed. Original unchanged." }
            finally { busy=false }
        }
    }) { Text("Save separate MP3") } },dismissButton={ TextButton(onClick=onDismiss) { Text("Close") } })
}
