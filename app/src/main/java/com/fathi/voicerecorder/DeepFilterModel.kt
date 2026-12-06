package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Standard DeepFilterNet3, never low-lookahead. No implicit network action or model updates. */
internal object DeepFilterModel {
 const val NAME="DeepFilterNet3_onnx.tar.gz"
 const val BYTES=7983136
 const val SHA256="c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616"
 const val URL="https://raw.githubusercontent.com/Rikorose/DeepFilterNet/7b14b895fe7fc42cab72b4a4c1e49c982bd6404b/models/DeepFilterNet3_onnx.tar.gz"
 private fun folder()=File(LargeModelStore.modelRoot(),"DeepFilterNet3-pinned")
 /** The chosen models folder is the home of this model. The native loader needs a real path, so the exact verified
  * bytes are copied into the app cache and checked there. Nothing is written outside the app. */
 private fun fromChosenFolder(cancelled:()->Boolean={false}):File?{
  val context=LargeModelStore.context() ?: return null
  if(ModelFolder.selected(context)==null)return null
  val cacheDir=File(context.cacheDir,"models");val cached=File(cacheDir,NAME)
  if(cached.isFile && cached.length()==BYTES.toLong() && runCatching{verify(cached)}.isSuccess)return cached
  val bytes=ModelFolder.read(context,NAME,BYTES,SHA256,cancelled) ?: return null
  check(cacheDir.isDirectory || cacheDir.mkdirs()){"The temporary model folder could not be created. Free some space and try again."}
  val temp=File.createTempFile(".deepfilter_cache_",".part",cacheDir)
  try{
   java.io.FileOutputStream(temp).use{it.write(bytes);it.fd.sync()};verify(temp)
   java.nio.file.Files.move(temp.toPath(),cached.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING)
   return cached
  }finally{temp.delete()}
 }
 private fun verify(f:File){check(f.isFile && !Files.isSymbolicLink(f.toPath()) && f.length()==BYTES.toLong()){"Download the exact standard DeepFilterNet3 model in Models first"};f.inputStream().use{PinnedModelBytes.read(it,BYTES,SHA256)}}
 fun open():File{fromChosenFolder()?.let{return it};val d=folder();check(!Files.isSymbolicLink(d.toPath()) && !Files.isSymbolicLink(d.parentFile.toPath()));return File(d,NAME).also{verify(it)}}
 @Synchronized fun download(cancelled:()->Boolean={false}):File{
  val context=LargeModelStore.context()
  if(context!=null && ModelFolder.selected(context)!=null){
   val bytes=PinnedModelDownload.read(URL,BYTES,SHA256,cancelled)
   ModelFolder.save(context,NAME,bytes,SHA256,cancelled)
   return fromChosenFolder(cancelled) ?: error("The model was saved into the folder but could not be reopened from it")
  }
  val d=folder();check(!Files.isSymbolicLink(d.toPath()) && !Files.isSymbolicLink(d.parentFile.toPath()))
  check(d.isDirectory || d.mkdirs()){"The DeepFilter model folder could not be created in app storage. Free some space and try again."}
  val target=File(d,NAME)
  // A damaged copy is replaced rather than left to block the filter for good.
  if(target.exists() || Files.isSymbolicLink(target.toPath())){try{verify(target);return target}catch(_:Exception){check(target.delete() || !target.exists()){"The damaged DeepFilter model could not be replaced"}}}
  val bytes=PinnedModelDownload.read(URL,BYTES,SHA256,cancelled);val temp=File.createTempFile(".deepfilter_",".part",d)
  try{java.io.FileOutputStream(temp).use{it.write(bytes);it.fd.sync()};verify(temp);if(cancelled())throw CancellationException("DeepFilter model download cancelled")
   try{Files.move(temp.toPath(),target.toPath())}catch(_:java.nio.file.FileAlreadyExistsException){verify(target)}
   return target
  }finally{temp.delete()}
 }
}
