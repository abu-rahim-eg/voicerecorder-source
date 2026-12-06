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
 private fun folder()=File(LargeModelStore.root(),"DeepFilterNet3-pinned")
 private fun verify(f:File){check(f.isFile && !Files.isSymbolicLink(f.toPath()) && f.length()==BYTES.toLong()){"Download the exact standard DeepFilterNet3 model in Models first"};f.inputStream().use{PinnedModelBytes.read(it,BYTES,SHA256)}}
 fun open():File{val d=folder();check(!Files.isSymbolicLink(d.toPath()) && !Files.isSymbolicLink(d.parentFile.toPath()));return File(d,NAME).also{verify(it)}}
 @Synchronized fun download(cancelled:()->Boolean={false}):File{
  val d=folder();check(!Files.isSymbolicLink(d.toPath()) && !Files.isSymbolicLink(d.parentFile.toPath()))
  check(d.isDirectory || d.mkdirs()){"The DeepFilter model folder could not be created. Allow all-files access in Settings, then try again."}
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
