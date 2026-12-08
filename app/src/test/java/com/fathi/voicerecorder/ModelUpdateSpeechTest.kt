package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The inventory rows and the daily update check are shown and read out as text. Both printed enum names:
 * "VERIFIED", "UPSTREAM_CHANGE_REQUIRES_REVIEW" and the bare word UPDATE_CHECK_UNAVAILABLE. */
class ModelUpdateSpeechTest {
    private fun source(path: String): String {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/$path"),
            File("app/src/main/java/com/fathi/voicerecorder/$path")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("Source not found for $path")
        return file.readText()
    }

    @Test
    fun theUpdateComparisonIsSaidInWords() {
        assertEquals("same as the installed pin", ModelUpdatePolicy.spoken(ModelUpdatePolicy.Status.SAME_PINNED_OBJECT))
        assertEquals("the source changed, review needed", ModelUpdatePolicy.spoken(ModelUpdatePolicy.Status.UPSTREAM_CHANGE_REQUIRES_REVIEW))
        for (s in ModelUpdatePolicy.Status.values()) {
            assertFalse("A comparison must never be read as its enum name: " + s.name, ModelUpdatePolicy.spoken(s).contains(s.name))
        }
        val check = source("ModelUpdateCheck.kt")
        assertFalse(check.contains(".compare(watch,json.getString(watch.field),size).name"))
        assertFalse(check.contains("UPDATE_CHECK_UNAVAILABLE"))
        assertFalse(check.contains("ModelUpdatePolicy.compare(watch,json.getString(watch.field),size).name"))
    }

    @Test
    fun theInventoryRowSaysThePlacementInWords() {
        val inventory = source("ModelPlacementInventory.kt")
        assertFalse(inventory.contains("item.status.name"))
        assertEquals("damaged", ModelPlacementInventory.spoken(ModelPlacementInventory.Status.CORRUPT))
    }
}
