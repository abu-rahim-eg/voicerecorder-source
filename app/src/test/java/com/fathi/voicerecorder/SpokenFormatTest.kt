package com.fathi.voicerecorder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A rate and a channel count are said in words. "48000 Hz" is read out as digits and letters, and a bare "2" does not
 * say stereo. */
class SpokenFormatTest {
    @Test
    fun aRateIsSaidAsSamplesPerSecond() {
        assertEquals("48 thousand samples per second", SpokenFormat.rate(48000))
        assertEquals("16 thousand samples per second", SpokenFormat.rate(16000))
        assertEquals("44 thousand 100 samples per second", SpokenFormat.rate(44100))
        assertEquals("the project rate", SpokenFormat.rate(0))
    }

    @Test
    fun aChannelCountSaysMonoOrStereo() {
        assertEquals("one channel, mono", SpokenFormat.channels(1))
        assertEquals("two channels, stereo", SpokenFormat.channels(2))
        assertEquals("6 channels", SpokenFormat.channels(6))
        assertEquals("an unknown number of channels", SpokenFormat.channels(0))
    }

    @Test
    fun aFormatIsOneSentence() {
        assertEquals("rate 48 thousand samples per second, two channels, stereo", SpokenFormat.describe(48000, 2))
    }

    @Test
    fun anOverrangeCountHasTheRightSingular() {
        assertEquals("no sample over full scale", SpokenFormat.overrange(0))
        assertEquals("1 sample over full scale", SpokenFormat.overrange(1))
        assertEquals("4 samples over full scale", SpokenFormat.overrange(4))
    }

    @Test
    fun noSpokenLineSaysARateWithARateLabel() {
        val dirs = listOf(File("src/main/java/com/fathi/voicerecorder"), File("app/src/main/java/com/fathi/voicerecorder"))
        val dir = dirs.firstOrNull { it.isDirectory } ?: error("sources not found")
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }!! +
            File(dir, "ui").listFiles { f -> f.isFile && f.name.endsWith(".kt") }!!.toList()
        for (file in files) for (line in file.readLines()) {
            if (!line.contains("rateLabel(")) continue
            assertFalse(file.name + " speaks a rate as a rate label: " + line.trim(),
                line.contains("say(RenderOptions.rateLabel(") || line.contains("say( rateLabel("))
        }
    }
}
