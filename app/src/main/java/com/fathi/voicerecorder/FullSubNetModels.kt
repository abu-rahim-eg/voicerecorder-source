package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files

/** Exact derived exports. Owner-approved Drive primary and GitHub fallback, exact fixed exports. */
internal object FullSubNetModels {
 data class Artifact(val name:String,val bytes:Int,val sha256:String){
  fun read(file:File):ByteArray{require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length()==bytes.toLong());return file.inputStream().use{PinnedModelBytes.read(it,bytes,sha256)}}
  fun verify(file:File){read(file)}
 }
 val fullband=Artifact("fullsubnet-58-fullband.onnx",15252743,"49d4296e5d831cc0d27d53b72310e549375fac586de2aa81da804f7cf7e9c9a7")
 val subband=Artifact("fullsubnet-58-subband.onnx",7306403,"cb284c828899ddcfb9b649918ca1fc1aed61eaf63f77de805cfc1a8180fe078e")
 const val SOURCE_COMMIT="e97448375cd1e883276ad583317b1828318910dc"
 const val CHECKPOINT_SHA256="482615e9709d2d6c10ee0d24f9844ad2da2dae3c0cf897f014839c365917a2e0"
 data class DownloadSource(val fullbandUrl:String,val subbandUrl:String,val fullbandFallback:String,val subbandFallback:String){init{
  for(value in listOf(fullbandUrl,subbandUrl,fullbandFallback,subbandFallback)){val u=java.net.URI(value);require(u.scheme=="https" && u.host!=null && u.userInfo==null && u.fragment==null)}
 }}
 // Fixed endpoints only; no discovery or automatic revision adoption.
 val downloadSource=DownloadSource(
  "https://drive.usercontent.google.com/uc?id=10Mvj5rT4WHVpKng2BbSNH5X3UeIhS3fG&export=download",
  "https://drive.usercontent.google.com/uc?id=1TV9xmIazWadnn_dv8dRAAu7LrJUDNSj4&export=download",
  "https://github.com/abu-rahim-eg/voicerecorder-models/releases/download/fullsubnet-58-stateful-v1/fullsubnet-58-fullband.onnx",
  "https://github.com/abu-rahim-eg/voicerecorder-models/releases/download/fullsubnet-58-stateful-v1/fullsubnet-58-subband.onnx")
}
