package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files

/** Refuse stale library actions and non-file targets. Metadata guard, not a filesystem lock. */
internal object RecordingDelete {
 fun verify(file:File,expectedSize:Long,expectedModified:Long) {
  require(expectedSize>=0 && expectedModified>=0)
  check(file.isFile && !Files.isSymbolicLink(file.toPath())){"Recording is unavailable or is not a regular file"}
  check(file.length()==expectedSize && file.lastModified()==expectedModified){"Recording changed since it was listed. Refresh before changing it."}
 }
 fun remove(file:File,expectedSize:Long,expectedModified:Long):Boolean {
  verify(file,expectedSize,expectedModified)
  return file.delete()
 }
}
