package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A playback failure is spoken as a whole sentence. The player's own code name used to be read out
 * ("Playback failed: ERROR_CODE_DECODER_INIT_FAILED"), which says nothing to someone listening. */
class PlaybackErrorTest {
    @Test
    fun theFailureIsSaidInWords() {
        assertEquals("the file was not found", PlaybackError.spoken("ERROR_CODE_IO_FILE_NOT_FOUND"))
        assertEquals("the audio could not be decoded", PlaybackError.spoken("ERROR_CODE_DECODER_INIT_FAILED"))
        assertEquals("the file is damaged", PlaybackError.spoken("ERROR_CODE_PARSING_CONTAINER_MALFORMED"))
        assertEquals("the audio output failed", PlaybackError.spoken("ERROR_CODE_AUDIO_TRACK_WRITE_FAILED"))
        assertEquals("it took too long", PlaybackError.spoken("ERROR_CODE_TIMEOUT"))
    }

    @Test
    fun anUnknownCodeNeverReadsAsItsConstantName() {
        val said = PlaybackError.spoken("ERROR_CODE_SOMETHING_NEW")
        assertEquals("the player reported something new", said)
        assertFalse(said.contains("ERROR_CODE"))
        assertFalse(said.contains("_"))
    }

    @Test
    fun thePlayerBarUsesTheWords() {
        val candidates = listOf(
            File("src/main/java/com/fathi/voicerecorder/ui/MultitrackPlayerBar.kt"),
            File("app/src/main/java/com/fathi/voicerecorder/ui/MultitrackPlayerBar.kt")
        )
        val text = (candidates.firstOrNull { it.isFile } ?: error("Source not found")).readText()
        assertFalse("The player must not read out the error code name", text.contains("Playback failed: \"+e.errorCodeName"))
        assertTrue(text.contains("PlaybackError.spoken(e.errorCodeName)"))
    }

    private fun assertTrue(b: Boolean) = org.junit.Assert.assertTrue(b)
}
