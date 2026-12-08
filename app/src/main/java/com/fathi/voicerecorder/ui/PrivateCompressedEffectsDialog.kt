package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*

/** Automatic temporary decode, no WAV entry in the library and no Convert step. */
@Composable
internal fun PrivateCompressedEffectsDialog(recording:Recording,initialKinds:List<OrderedAudioEffects.Kind>,onDismiss:()->Unit){
 val context=LocalContext.current;val speechView=LocalView.current
 var session by remember{mutableStateOf<PrivateAudioEditing.Session?>(null)}
 var support by remember{mutableStateOf<CompressedEditExport.Support?>(null)}
 var failure by remember{mutableStateOf<String?>(null)}
 val owner=remember{ProjectOperationOwner({},{AppLog.error("Private editing cleanup failed",it)})}
 DisposableEffect(Unit){onDispose{owner.dispose()}}
 LaunchedEffect(recording.file){
  val token=owner.begin() ?: return@LaunchedEffect
  owner.attach(token){coroutineContext[Job]?.cancel()}
  var made:PrivateAudioEditing.Session?=null
  try{
   speechView.announceForAccessibility("Preparing private decoded working audio,32-bit float at decoded rate,mono/stereo preserved. Original encoded file unchanged. No visible conversion copy is added.")
   val result=withContext(Dispatchers.IO){val c=currentCoroutineContext();val cancel={!c.isActive}
    val opened=PrivateAudioEditing.open(recording.file,context.cacheDir,cancel);made=opened
    opened to CompressedEditExport.inspect(opened.compressedCopy)
   };ensureActive();session=result.first;support=result.second;made=null;speechView.announceForAccessibility(WorkingAudioNotice.decoded(WavIO.read(result.first.input)))
  }catch(e:CancellationException){throw e}catch(e:Exception){failure=e.message ?: "Cannot decode this audio for editing";speechView.announceForAccessibility(failure);AppLog.error("Private compressed editing failed",e)}finally{made?.close();owner.complete(token)}
 }
 val input=session
 if(input!=null && support!=null){
  val wave=input.input;val info=remember(wave){WavIO.read(wave)}
  OrderedFileEffectsDialog(Recording(wave,recording.name,wave.length(),wave.lastModified(),"wav",info.dataSize/info.frameSize*1000/info.sampleRate),initialKinds,onDismiss,compressedSession=input,compressedOriginal=recording,exportSupport=support)
 }else AlertDialog(onDismissRequest=onDismiss,title={Text("Open audio tools")},text={Column{
  Text(recording.name)
  Text("Preparing a private temporary audio copy locally. A private compressed disk copy and decoded cache are used; nothing is added to your recordings. The original stays unchanged. Editing/preview needs temporary storage; closing cancels preparation and removes this workspace.")
  Text(failure ?: "Decoding with this device's installed codec to 32-bit float at decoded rate, mono/stereo retained. Decoder may supply 16-bit precision. No restored detail or source-depth guarantee.")
 }},confirmButton={TextButton(onClick=onDismiss){Text(if(failure==null)"Cancel" else "Close")}})
}
