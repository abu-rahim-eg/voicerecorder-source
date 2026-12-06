package com.fathi.voicerecorder

import android.os.Environment
import android.os.Build
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Explicit download only. Reuses exact pins; never repairs or overwrites an existing invalid file. */
internal object FullSubNetModelStore {
 private fun root():File{
  val base=LargeModelStore.modelRoot();val models=File(base,"النمازج");val folder=File(models,"FullSubNet-58-v1")
  for(f in listOf(base,models,folder))check(!Files.isSymbolicLink(f.toPath())){"Model folder must not be a symbolic link"}
  return folder
 }
 fun open():Pair<File,File>{val folder=root();return checked(folder)}
 /** First use installs the two fixed files itself, once. A file that exists but fails its pin is never overwritten. */
 fun openOrInstall(cancelled:()->Boolean={false}):Pair<File,File>{
  try{return open()}catch(e:CancellationException){throw e}catch(_:Exception){}
  return download(cancelled)
 }
 private fun checked(folder:File):Pair<File,File>{val a=File(folder,FullSubNetModels.fullband.name);val b=File(folder,FullSubNetModels.subband.name);FullSubNetModels.fullband.verify(a);FullSubNetModels.subband.verify(b);return a to b}
 @Synchronized fun download(cancelled:()->Boolean={false}):Pair<File,File>{
  val folder=root();check(folder.isDirectory || folder.mkdirs()){"Model folder unavailable"}
  val source=FullSubNetModels.downloadSource
  fun obtain(artifact:FullSubNetModels.Artifact,primary:String,fallback:String){
   val target=File(folder,artifact.name)
   if(target.exists() || Files.isSymbolicLink(target.toPath())){artifact.verify(target);return}
   fun fetch(url:String)=PinnedModelDownload.read(url,artifact.bytes,artifact.sha256,cancelled)
   val bytes=try{fetch(primary)}catch(e:CancellationException){throw e}catch(_:Exception){fetch(fallback)}
   val temporary=File.createTempFile(".fullsubnet_",".part",folder)
   try{
    java.io.FileOutputStream(temporary).use{it.write(bytes);it.fd.sync()};artifact.verify(temporary)
    if(cancelled())throw CancellationException("FullSubNet download cancelled")
    try{Files.move(temporary.toPath(),target.toPath())}catch(_:java.nio.file.FileAlreadyExistsException){artifact.verify(target)}
   }finally{temporary.delete()}
  }
  obtain(FullSubNetModels.fullband,source.fullbandUrl,source.fullbandFallback)
  obtain(FullSubNetModels.subband,source.subbandUrl,source.subbandFallback)
  return checked(folder)
 }
}
