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
import androidx.compose.ui.platform.LocalContext
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** Explicit preparation is separate from denoising and always saves a new recording. */
@Composable
fun MonoPreparationDialog(recording: Recording,onDismiss: () -> Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var accepted by remember{mutableStateOf(false)}
    var sourceInfo by remember{mutableStateOf<String?>(null)}

    var rate by remember { mutableStateOf(16000) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(recording.file){try{sourceInfo=withContext(Dispatchers.IO){val i=WavIO.read(recording.file);"Source: ${i.sampleRate} Hz,${i.bits}-bit,${i.channels} channels."}}catch(e:CancellationException){throw e}catch(e:Exception){message=e.message}}
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
 val speechView=LocalView.current
 LaunchedEffect(message){message?.let{speechView.announceForAccessibility(it)}}
    AlertDialog(onDismissRequest={ job?.cancel();onDismiss() },title={ Text("Mono conversion, optional") },text={
        Column(Modifier.heightIn(max=600.dp)) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
            FileEffectsStrip(recording.file,!busy)
            Text("Optional mono conversion, not denoising. Every filter already works on a stereo file, so nothing here is needed for a filter. Saves a separate 32-bit float WAV. Original filename and audio stay unchanged.")
            Text("The two channels are averaged into one, so a stereo file loses its stereo and opposite-polarity channels can cancel each other. Sample-rate conversion uses a low-pass filter; it does not restore missing detail.")
            TextButton(enabled=!busy,onClick={ rate=16000;accepted=false }) { Text(if(rate==16000) "Selected: 16 kilohertz mono" else "16 kilohertz mono") }
            TextButton(enabled=!busy,onClick={ rate=48000;accepted=false }) { Text(if(rate==48000) "Selected: 48 kilohertz mono" else "48 kilohertz mono") }
            TextButton(enabled=!busy,onClick={rate=44100;accepted=false}) {Text(if(rate==44100) "Selected: 44100 hertz mono" else "44100 hertz mono")}
            sourceInfo?.let{Text(it)}
            Text("Output: $rate Hz, 32-bit float, mono. Channel averaging can change or cancel stereo content.")
            BypassControl("I explicitly accept mono averaging and sample-rate conversion",accepted,!busy){accepted=it}
            Text("After saving, choose the new recording to use it. No model is run by this conversion.")
            message?.let { Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
            if(busy) Text("Preparing locally. Close to cancel before publication.")
        }
        FilePreviewPlayer(recording.file)
        }
    },confirmButton={ TextButton(enabled=!busy && accepted && sourceInfo!=null,onClick={
        require(accepted);busy=true;message=null;val selectedRate=rate
        job=scope.launch {
            try {
                val saved=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext
                    val workspace=File(context.cacheDir,"mono_"+UUID.randomUUID()).apply { check(mkdirs()) }
                    try {
                        val output=File(workspace,"prepared.wav")
                        MonoPreparation.render(recording.file,output,selectedRate) { !coroutine.isActive }
                        val target=File(recording.file.parentFile,recording.file.nameWithoutExtension+"_mono_"+selectedRate+"_"+UUID.randomUUID().toString().take(8)+".wav")
                        VerifiedAudioCopy.save(output,DraftJournal.identity(output) { !coroutine.isActive },target,workspace) { !coroutine.isActive }
                        target.name
                    } finally { DraftWorkspace.remove(workspace) }
                }
                message="Saved separate recording: "+saved+". $selectedRate Hz, 32-bit float, mono. Stereo was explicitly averaged when present. Original unchanged."
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("Mono preparation failed",e);message=e.message ?: "Preparation failed. Original unchanged." }
            finally { busy=false }
        }
    }) { Text("Save prepared copy") } },dismissButton={ TextButton(onClick={ job?.cancel();onDismiss() }) { Text("Close") } })
}
