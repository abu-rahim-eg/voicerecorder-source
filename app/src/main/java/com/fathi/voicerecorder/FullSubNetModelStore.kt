package com.fathi.voicerecorder

import android.os.Environment
import android.os.Build
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Explicit download only. Reuses exact pins; never repairs or overwrites an existing invalid file. */
internal object FullSubNetModelStore {
 private fun root():File{
  val base=LargeModelStore.modelRoot();val models=File(base,PersistentModelStore.MODELS);val folder=File(models,"FullSubNet-58-v1")
  for(f in listOf(base,models,folder))check(!Files.isSymbolicLink(f.toPath())){"Model folder must not be a symbolic link"}
  return folder
 }
 fun open():Pair<File,File>{try{return checked(root())}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){return checked(legacyFolder())}}
 /** Where an earlier version of the app installed these files. Read-only fallback, never moved. */
 fun legacyFolder():File=File(File(LargeModelStore.appPrivateRoot(),PersistentModelStore.LEGACY_MODELS),"FullSubNet-58-v1")
 /** Both pinned files read straight out of the folder he chose. No copy is written anywhere. */
 fun openBytesFromFolder(context:android.content.Context,cancelled:()->Boolean={false}):Pair<ByteArray,ByteArray>?{
  if(ModelFolder.selected(context)==null)return null
  val a=ModelFolder.read(context,FullSubNetModels.fullband.name,FullSubNetModels.fullband.bytes,FullSubNetModels.fullband.sha256,cancelled) ?: return null
  val b=ModelFolder.read(context,FullSubNetModels.subband.name,FullSubNetModels.subband.bytes,FullSubNetModels.subband.sha256,cancelled) ?: return null
  return a to b
 }
 /** Folder first, then a copy an earlier version installed in app storage, then a download that is saved into the folder. */
 fun openOrInstallBytes(context:android.content.Context,cancelled:()->Boolean={false}):Pair<ByteArray,ByteArray>{
  openBytesFromFolder(context,cancelled)?.let{return it}
  try{
   val files=open()
   return FullSubNetModels.fullband.read(files.first) to FullSubNetModels.subband.read(files.second)
  }catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){}
  return downloadBytes(context,cancelled)
 }
 /** Downloads both pins, saves them into the chosen folder when there is one, and returns the verified bytes. */
 fun downloadBytes(context:android.content.Context,cancelled:()->Boolean={false}):Pair<ByteArray,ByteArray>{
  val source=FullSubNetModels.downloadSource
  fun fetch(artifact:FullSubNetModels.Artifact,primary:String,fallback:String):ByteArray{
   fun read(url:String)=PinnedModelDownload.read(url,artifact.bytes,artifact.sha256,cancelled)
   val bytes=try{read(primary)}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){read(fallback)}
   if(ModelFolder.selected(context)!=null)ModelFolder.save(context,artifact.name,bytes,artifact.sha256,cancelled)
   return bytes
  }
  val a=fetch(FullSubNetModels.fullband,source.fullbandUrl,source.fullbandFallback)
  val b=fetch(FullSubNetModels.subband,source.subbandUrl,source.subbandFallback)
  return a to b
 }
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
