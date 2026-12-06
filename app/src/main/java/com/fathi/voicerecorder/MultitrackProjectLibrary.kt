package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files

/** Private decision files only. Listing never reads or mutates audio sources. */
internal object MultitrackProjectLibrary {
 data class Entry(val filename:String,val modified:Long)
 fun list(directory:File):List<Entry> {
  if(!directory.exists())return emptyList()
  require(directory.isDirectory && !Files.isSymbolicLink(directory.toPath())) {"Invalid project directory"}
  return requireNotNull(directory.listFiles()) {"Project listing unavailable"}.filter {
   it.name.endsWith(".vrm") && it.isFile && !Files.isSymbolicLink(it.toPath())
  }.map{Entry(it.name,it.lastModified())}.sortedWith(compareByDescending<Entry>{it.modified}.thenBy{it.filename})
 }
 fun load(directory:File,filename:String):MultitrackProject {
  require(filename.endsWith(".vrm") && filename.length<=255 && filename.none{it=='/' || it=='\\' || it.code<32}) {"Invalid project filename"}
  require(directory.isDirectory && !Files.isSymbolicLink(directory.toPath())) {"Invalid project directory"}
  val file=File(directory,filename)
  require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.canonicalFile.parentFile==directory.canonicalFile) {"Project unavailable"}
  return file.inputStream().use{MultitrackProjectFile.decode(it)}
 }
}
