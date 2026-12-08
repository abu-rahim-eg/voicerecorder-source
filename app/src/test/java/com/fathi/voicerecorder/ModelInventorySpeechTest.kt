package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The models window prints model folder states, placement states and what changed between two scans.
 * All three used to be enum names ("INVALID", "CORRUPT", "NOT_OBSERVED") inside sentences read out loud. */
class ModelInventorySpeechTest {
    @Test
    fun theFolderStateIsSaidInWords() {
        assertEquals("missing", PersistentModelStore.spoken(PersistentModelStore.Status.MISSING))
        assertEquals("verified", PersistentModelStore.spoken(PersistentModelStore.Status.VERIFIED))
        assertEquals("damaged", PersistentModelStore.spoken(PersistentModelStore.Status.INVALID))
        assertEquals("cannot be read", PersistentModelStore.spoken(PersistentModelStore.Status.UNAVAILABLE))
        for (s in PersistentModelStore.Status.values()) {
            assertFalse("A folder state must never be read as its enum name: " + s.name, PersistentModelStore.spoken(s).contains(s.name))
        }
    }

    @Test
    fun thePlacementStateIsSaidInWords() {
        assertEquals("verified", ModelPlacementInventory.spoken(ModelPlacementInventory.Status.VERIFIED))
        assertEquals("damaged", ModelPlacementInventory.spoken(ModelPlacementInventory.Status.CORRUPT))
        for (s in ModelPlacementInventory.Status.values()) {
            assertFalse("A placement state must never be read as its enum name: " + s.name, ModelPlacementInventory.spoken(s).contains(s.name))
        }
    }

    @Test
    fun whatChangedIsSaidInWords() {
        assertEquals("added", ModelInventoryHistory.spoken(ModelInventoryHistory.Kind.ADDED))
        assertEquals("not observed", ModelInventoryHistory.spoken(ModelInventoryHistory.Kind.NOT_OBSERVED))
        for (k in ModelInventoryHistory.Kind.values()) {
            assertFalse("A change kind must never be read as its enum name: " + k.name, ModelInventoryHistory.spoken(k).contains(k.name))
        }
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/ui/ModelsDialog.kt"),
            File("app/src/main/java/com/fathi/voicerecorder/ui/ModelsDialog.kt")
        )
        val text = (candidates.firstOrNull { it.isFile } ?: error("Source not found")).readText()
        assertFalse(text.contains("change.kind.name"))
        assertFalse(text.contains("it.status.name"))
        assertFalse(text.contains("NOT_OBSERVED means"))
    }
}
