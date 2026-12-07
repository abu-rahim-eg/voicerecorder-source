package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedAudioTest {
    @Test fun onlyTheTwoShareActionsAreAccepted() {
        assertTrue(SharedAudio.accepts("android.intent.action.SEND"))
        assertTrue(SharedAudio.accepts("android.intent.action.SEND_MULTIPLE"))
        assertFalse(SharedAudio.accepts("android.intent.action.VIEW"))
        assertFalse(SharedAudio.accepts(null))
    }

    @Test fun oneStreamAListAndClipDataArriveInTheSharingOrder() {
        val files = SharedAudio.order(
            "content://p/one.wav",
            listOf("content://p/two.wav", "content://p/three.wav"),
            listOf("file:///sdcard/four.wav")
        )
        assertEquals(listOf("content://p/one.wav", "content://p/two.wav", "content://p/three.wav", "file:///sdcard/four.wav"), files)
    }

    @Test fun theSameFileIsNotImportedTwice() {
        assertEquals(listOf("content://p/one.wav"), SharedAudio.order("content://p/one.wav", listOf("content://p/one.wav"), listOf("content://p/one.wav")))
    }

    @Test fun addressesThatCannotBeOpenedAreDropped() {
        val files = SharedAudio.order("", listOf("https://example.invalid/a.wav", "content://p/ok.wav", "   "), listOf("file:"))
        assertEquals(listOf("content://p/ok.wav"), files)
    }

    @Test fun aHugeShareIsCapped() {
        val many = (1..200).map { "content://p/$it.wav" }
        assertEquals(SharedAudio.MAX_FILES, SharedAudio.order(null, many, emptyList()).size)
    }

    @Test fun anEmptyShareIsNoFiles() {
        assertTrue(SharedAudio.order(null, emptyList(), emptyList()).isEmpty())
    }
}
