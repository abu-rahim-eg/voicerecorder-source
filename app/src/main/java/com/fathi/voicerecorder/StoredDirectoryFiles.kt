package com.fathi.voicerecorder

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption

/** A never-created private store is empty; an existing unreadable store is an error. */
internal object StoredDirectoryFiles {
 fun list(directory: File, read: (File)->Array<File>? = { it.listFiles() }): Array<File> {
  if (Files.isSymbolicLink(directory.toPath())) throw IOException("Linked store directory is not supported")
  if (Files.notExists(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) return emptyArray()
  if (!directory.isDirectory) throw IOException("Store directory is unavailable")
  return read(directory) ?: throw IOException("Store directory could not be listed")
 }
}
