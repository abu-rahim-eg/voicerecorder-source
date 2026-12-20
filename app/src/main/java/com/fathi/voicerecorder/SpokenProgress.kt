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

    /** One line for each capture event that used to reach only the diagnostic log. */
    enum class CaptureNotice {
        CONTINUE_NOT_WAV, CONTINUE_UNSUPPORTED, CONTINUE_NEEDS_ANDROID_12,
        READ_ERROR_KEPT_AUDIO, NOTHING_CAPTURED, ENCODER_COULD_NOT_FINISH, ENHANCEMENT_SKIPPED_PRIMARY
    }

    fun notice(kind: CaptureNotice): String = when (kind) {
        CaptureNotice.CONTINUE_NOT_WAV -> "This file cannot be continued: only WAV files can be continued."
        CaptureNotice.CONTINUE_UNSUPPORTED -> "This file cannot be continued with the current source and settings."
        CaptureNotice.CONTINUE_NEEDS_ANDROID_12 -> "A 24-bit recording needs Android 12 or later, so this file was not continued."
        CaptureNotice.READ_ERROR_KEPT_AUDIO -> "Recording stopped early: the microphone returned a read error. Everything captured before the error is saved."
        CaptureNotice.NOTHING_CAPTURED -> "No audio was captured, so no file was saved. Check that no other app is using the microphone."
        CaptureNotice.ENCODER_COULD_NOT_FINISH -> "The encoder could not finish this recording because it was empty or too short, so no file was saved."
        CaptureNotice.ENHANCEMENT_SKIPPED_PRIMARY -> "The enhancement window was skipped because this recording was published as a primary copy."
    }

    /** Said on the Record screen whenever the chosen source is system audio, because the file is WAV then. */
    fun systemAudioNote(): String = "System audio is recorded as 16-bit WAV, whatever format is chosen."

    /** What to say when the capture state changes, so pressing record is never answered with silence. Null means
     * nothing to say: the change is either the same state or the end of a recording, which the saved line covers. */
    fun stateNotice(previous: String, current: String): String? = when {
        previous == current -> null
        current == "recording" && previous == "paused" -> "Recording resumed"
        current == "recording" -> "Recording started"
        current == "paused" -> "Recording paused"
        current == "waiting" -> "Automatic capture is waiting for sound"
        current == "encoding" -> "Recording stopped. Saving it now."
        else -> null
    }

    /** The capture service writes one line when a recording is saved, kept as WAV, or fails. It is said once, from
     * wherever he is in the app, not only while the record screen happens to be on. Null means nothing new to say. */
    fun captureNoticeDue(previous: String?, current: String?): String? =
        if (current != null && current != previous) current else null

    fun startFailure(error: Throwable): String {
        val raw = (error.message ?: "").replace(Regex("\\s+"), " ").trim().trimEnd('.', ' ')
        val reason = if (raw.isEmpty()) "No reason was reported" else raw.take(200)
        return "Recording could not start. $reason. The details are in the log."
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
