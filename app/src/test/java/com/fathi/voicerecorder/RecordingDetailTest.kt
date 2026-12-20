package com.fathi.voicerecorder

import com.fathi.voicerecorder.ui.recordingDetail
import com.fathi.voicerecorder.ui.searchResultLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** The name of a recording is a timestamp, so the list has to say how long it lasts and when it was recorded for him to
 * tell two of them apart by ear. */
class RecordingDetailTest {
    @Test
    fun aSearchSaysHowManyItLeaves() {
        assertEquals("No recording matches", searchResultLine(0))
        assertEquals("1 recording matches", searchResultLine(1))
        assertEquals("12 recordings match", searchResultLine(12))
    }

    @Test
    fun aRecordingIsItsLengthAndItsDate() {
        assertEquals("Lasts 3 minutes 20 seconds, recorded Thursday 2026-12-20 04:07", recordingDetail(200_000L, "Thursday 2026-12-20 04:07"))
        assertEquals("Lasts 10 hundredths, recorded Monday 2026-12-21 09:00", recordingDetail(100L, "Monday 2026-12-21 09:00"))
        assertEquals("Length not known, recorded Monday 2026-12-21 09:00", recordingDetail(0L, "Monday 2026-12-21 09:00"))
    }
}
