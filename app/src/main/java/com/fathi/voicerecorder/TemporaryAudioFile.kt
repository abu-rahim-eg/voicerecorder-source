package com.fathi.voicerecorder
import java.io.File

/** Own a temporary entry before acquiring encoders or other fallible resources. */
internal object TemporaryAudioFile {
 fun <T> withFile(prefix:String,suffix:String,parent:File?,action:(File)->T):T {
  val file=File.createTempFile(prefix,suffix,parent)
  try {return action(file)} finally {file.delete()}
 }
}
