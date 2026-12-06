package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.io.InputStream

/** A recovery override is used only when its exact current pin validates. No remote revision adoption. */
internal object BundledModelAccess {
 private fun directory(context:Context)=File(context.filesDir,"verified-model-repairs")
 private fun url(name:String)=when(name){
  "silero_vad.onnx"->"https://raw.githubusercontent.com/snakers4/silero-vad/066409f3d9db45a30d21dfcbf9147826ffdd7052/src/silero_vad/data/silero_vad.onnx"
  "gtcrn_simple.onnx"->"https://raw.githubusercontent.com/Xiaobin-Rong/gtcrn/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73/stream/onnx_models/gtcrn_simple.onnx"
  else->error("Unknown bundled model")
 }
 fun open(context:Context,name:String):InputStream {
  require(InstalledModelCatalog.models.any{it.asset==name})
  val root=directory(context);val file=File(root,name)
  check(!java.nio.file.Files.isSymbolicLink(root.toPath()) && !java.nio.file.Files.isSymbolicLink(file.toPath())){"Linked recovery model refused"}
  return if(file.exists())file.inputStream() else context.assets.open(name)
 }
 fun verifyOrRepair(context:Context,model:InstalledModelCatalog.Model,cancelled:()->Boolean):String {
  try{open(context,model.asset).use{PinnedModelBytes.read(it,model.bytes,model.sha,cancelled)};return model.name+": verified authoritative installed bytes"}
  catch(e:java.util.concurrent.CancellationException){throw e}
  catch(e:Exception){AppLog.error("Installed model verification failed: "+model.name,e)}
  // Prefer the bundled exact artifact before network; this also repairs an invalid private override.
  val result=ModelRepairStore(directory(context)).restore(model.asset,model.bytes,model.sha,{
   val bundled=try{context.assets.open(model.asset).use{PinnedModelBytes.read(it,model.bytes,model.sha,cancelled)}}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){null}
   (bundled ?: PinnedModelDownload.read(url(model.asset),model.bytes,model.sha,cancelled)).inputStream()
  },cancelled)
  return model.name+": verified private recovery pin"+(result.preserved?.let{"; previous bytes preserved: "+it.name} ?: "")
 }
}
