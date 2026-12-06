package com.fathi.voicerecorder

import java.io.File
import java.io.IOException
import java.util.Locale

/** Distinguishes an empty readable library from an unavailable listing. No directory creation. */
internal object RecordingLibraryFiles {
 private val extensions=setOf("flac","mp3","wav","m4a","amr","ogg","aac","opus")
 fun list(directory:File,read:(File)->Array<File>?={it.listFiles()}):List<File>{
  if(!directory.isDirectory)throw IOException("Recordings folder is unavailable")
  val files=read(directory) ?: throw IOException("Recordings folder could not be listed")
  return files.filter{it.isFile && it.extension.lowercase(Locale.ROOT) in extensions && !it.name.startsWith("temp_")}.sortedByDescending{it.lastModified()}
 }
}
