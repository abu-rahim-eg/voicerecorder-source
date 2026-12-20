package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every refusal in the saved filter settings says what happened and that the file was left alone. They used to be a
 * bare phrase with no field named, and one check had no message at all, so a damaged filter block was heard as the bare
 * failed-check line Kotlin gives. */
class OrderedEffectsFileRefusalTest {
 @Test fun everyRefusalIsASentenceThatSaysNothingWasChanged() {
  val call = "require" + 40.toChar()
  val refusals = File("src/main/java/com/fathi/voicerecorder/OrderedEffectsFile.kt").readLines().filter { it.contains(call) }
  assertTrue("the file has refusals to check", refusals.size >= 10)
  for (line in refusals) {
   assertTrue("this refusal says nothing about the file being left alone: " + line.trim(), line.contains("Nothing was changed."))
  }
 }
}
