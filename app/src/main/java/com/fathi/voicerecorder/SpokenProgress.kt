package com.fathi.voicerecorder

/** Spoken wording and timing for recording progress and for start failures. Pure, so it can be unit tested. */
internal object SpokenProgress {
    const val INTERVAL_SECONDS = 30

    fun timeText(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val mm = s / 60; val ss = s % 60
        return (if (mm == 1) "1 minute " else "$mm minutes ") + (if (ss == 1) "1 second" else "$ss seconds") + " recorded"
    }

    /**
     * Returns the interval bucket to announce now, or null. [lastBucket] is -1 when nothing has been seen yet for this recording.
     * The first call of a recording only remembers its bucket, so nothing is spoken at the very start.
     */
    fun dueBucket(lastBucket: Long, elapsedSeconds: Long): Long? {
        val bucket = elapsedSeconds.coerceAtLeast(0) / INTERVAL_SECONDS
        if (lastBucket < 0) return null
        return if (bucket > lastBucket) bucket else null
    }

    fun startBucket(elapsedSeconds: Long): Long = elapsedSeconds.coerceAtLeast(0) / INTERVAL_SECONDS

    private fun db(v: Int) = if (v < 0) "minus " + (-v) + " decibels" else "$v decibels"

    /** One spoken line for the Record screen about the RMS capture range, so quiet sound being skipped is never a surprise. */
    fun rangeNote(enabled: Boolean, lowerDb: Int, upperDb: Int): String {
        if (!enabled) return "Capture range off. All sound is recorded."
        val louder = if (upperDb < 0) ", and louder than " + db(upperDb) else ""
        return "Capture range on. Sound quieter than " + db(lowerDb) + louder + " is skipped."
    }

    fun startFailure(error: Throwable): String {
        val raw = (error.message ?: "").replace(Regex("\\s+"), " ").trim().trimEnd('.', ' ')
        val reason = if (raw.isEmpty()) "No reason was reported" else raw.take(200)
        return "Recording could not start. $reason. See diagnostics for details."
    }

    /** One short spoken line after a recording is saved: name, length and folder. Pure, so it can be unit tested. */
    fun saveLine(name: String, durationMs: Long, folder: String): String {
        val total = (durationMs.coerceAtLeast(0) + 500) / 1000
        val h = (total / 3600).toInt(); val m = ((total % 3600) / 60).toInt(); val sec = (total % 60).toInt()
        fun unit(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"
        val parts = ArrayList<String>()
        if (h > 0) parts.add(unit(h, "hour"))
        if (h > 0 || m > 0) parts.add(unit(m, "minute"))
        parts.add(unit(sec, "second"))
        val len = if (durationMs <= 0) "length unknown" else parts.joinToString(" ")
        return "Saved $name, $len, in folder $folder."
    }
}
