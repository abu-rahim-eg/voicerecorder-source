package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The Studio Pro folders must never be swapped for an older one without a reason a person can hear. */
class StudioProFolderTest {

 @Test fun aFolderThatCannotBeUsedIsReportedInWordsAndTriedAgainAfterRecheck() {
  val root = Files.createTempDirectory("studio-pro").toFile()
  StudioPro.rootOverride = root; StudioPro.recheck()
  try {
   File(root, "Projects").writeText("a file where the folder should be")
   val blocked = StudioPro.projects()
   assertNotNull("a folder that cannot be used must carry a reason", blocked.reason)
   assertEquals(1, StudioPro.notices().size)
   assertTrue(StudioPro.notices().first().contains("Projects"))
   assertNotNull("the answer stays cached until recheck", StudioPro.projects().reason)
   File(root, "Projects").delete()
   StudioPro.recheck()
   val fixed = StudioPro.projects()
   assertNull("a repaired folder must be used again after recheck", fixed.reason)
   assertTrue(fixed.dir.isDirectory)
   assertTrue("no notice may stay after the folder works", StudioPro.notices().isEmpty())
  } finally { StudioPro.rootOverride = null; StudioPro.recheck(); root.deleteRecursively() }
 }

 @Test fun theOlderFolderIsUsedWhenTheNewOneCannotAndTheReasonNamesIt() {
  val root = Files.createTempDirectory("studio-pro-fallback").toFile()
  val older = Files.createTempDirectory("older-recordings").toFile()
  StudioPro.rootOverride = root; StudioPro.recheck()
  try {
   File(root, "Recordings").writeText("a file where the folder should be")
   val place = StudioPro.place("Recordings", older)
   assertEquals(older, place.dir)
   val reason = place.reason
   assertNotNull("using the older folder must say why", reason)
   assertTrue(reason!!.contains(older.absolutePath))
   assertTrue(reason.contains("Recordings"))
  } finally { StudioPro.rootOverride = null; StudioPro.recheck(); root.deleteRecursively(); older.deleteRecursively() }
 }

 @Test fun theWriteTestLeavesNoFileBehind() {
  val root = Files.createTempDirectory("studio-pro-probe").toFile()
  StudioPro.rootOverride = root; StudioPro.recheck()
  try {
   val place = StudioPro.projects()
   assertNull(place.reason)
   val left = place.dir.listFiles()?.map { it.name }.orEmpty()
   assertTrue("the write test must remove its own file and touch nothing else", left.none { it.startsWith(".studio_pro_write_check") })
  } finally { StudioPro.rootOverride = null; StudioPro.recheck(); root.deleteRecursively() }
 }
}
