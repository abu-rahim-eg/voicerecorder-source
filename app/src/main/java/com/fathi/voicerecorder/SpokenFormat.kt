package com.fathi.voicerecorder

/** A rate, a channel count and an overrange count said in words. "48000 Hz" is read out as digits and letters, and a
 * bare "2" does not say stereo, so every sentence about a file's format goes through here. */
internal object SpokenFormat {
    /** 48000 becomes "48 thousand samples per second", 44100 "44 thousand 100 samples per second". */
    fun rate(hz: Int): String = when {
        hz <= 0 -> "the project rate"
        hz % 1000 == 0 -> (hz / 1000).toString() + " thousand samples per second"
        else -> (hz / 1000).toString() + " thousand " + (hz % 1000) + " samples per second"
    }

    fun channels(count: Int): String = when {
        count <= 0 -> "an unknown number of channels"
        count == 1 -> "one channel, mono"
        count == 2 -> "two channels, stereo"
        else -> count.toString() + " channels"
    }

    fun describe(hz: Int, count: Int): String = "rate " + rate(hz) + ", " + channels(count)

    /** How many samples went past full scale, said as a count with the right singular. */
    fun overrange(count: Long): String =
        if (count == 0L) "no sample over full scale" else count.toString() + (if (count == 1L) " sample over full scale" else " samples over full scale")
}
