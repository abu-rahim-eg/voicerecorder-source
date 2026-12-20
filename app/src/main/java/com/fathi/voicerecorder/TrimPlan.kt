package com.fathi.voicerecorder

/** Start and end of the kept part of a file, stored as sample frames of the original. Every shown value (the two time
 * boxes, the kept length, the loop range) is derived from the two frame numbers, so nothing drifts. */
data class TrimPlan(val totalFrames: Long, val rate: Int, val startFrame: Long = 0, val endFrame: Long = totalFrames, val last: Side? = null) {
    enum class Side { START, END }
    init {
        require(rate in 8000..192000 && totalFrames > 0)
        require(startFrame in 0..totalFrames && endFrame in 0..totalFrames && endFrame - startFrame >= minFrames(totalFrames, rate)) { "Kept part must be at least $MIN_KEPT_MS milliseconds" }
    }
    val keptFrames get() = endFrame - startFrame
    val cutStartMs get() = toMs(startFrame)
    /** Where the two edges sit in the original file, in milliseconds, for the time boxes. */
    val startMs get() = toMs(startFrame)
    val endMs get() = toMs(endFrame)
    val totalMs get() = toMs(totalFrames)
    val cutEndMs get() = toMs(totalFrames - endFrame)
    val keptMs get() = toMs(keptFrames)
    val startText get() = format(startFrame, rate)
    val endText get() = format(endFrame, rate)
    val isUntouched get() = startFrame == 0L && endFrame == totalFrames
    private fun toMs(f: Long) = (f * 1000 + rate / 2) / rate

    private fun minF() = minFrames(totalFrames, rate)
    fun withStart(frame: Long) = copy(startFrame = frame.coerceIn(0, endFrame - minF()), last = Side.START)
    fun withEnd(frame: Long) = copy(endFrame = frame.coerceIn(startFrame + minF(), totalFrames), last = Side.END)
    /** Positive delta cuts more from the start; negative gives audio back. */
    fun moveStart(deltaMs: Long) = withStart(startFrame + msToFrames(deltaMs, rate))
    /** Positive delta cuts more from the end; negative gives audio back. */
    fun moveEnd(deltaMs: Long) = withEnd(endFrame - msToFrames(deltaMs, rate))
    fun setCutStartMs(ms: Long) = withStart(msToFrames(ms, rate))
    fun setCutEndMs(ms: Long) = withEnd(totalFrames - msToFrames(ms, rate))
    /** Typed text in a time box. Null when the text is not a time. Out of range values snap to the nearest allowed one. Text equal to what is shown is a no-op, so leaving a box unchanged never moves the edge (frames are finer than the shown milliseconds). */
    fun setStartText(text: String): TrimPlan? = if (text.trim() == startText) copy(last = Side.START) else parseTime(text, rate)?.let { withStart(it) }
    fun setEndText(text: String): TrimPlan? = if (text.trim() == endText) copy(last = Side.END) else parseTime(text, rate)?.let { withEnd(it) }
    fun reset() = copy(startFrame = 0, endFrame = totalFrames, last = null)
    /** Loop piece around the last edited edge, half before and half after, clipped to the file. Null when nothing was edited. */
    fun loopRange(loopMs: Int = LOOP_MS): LongRange? {
        val side = last ?: return null
        val edge = if (side == Side.START) startFrame else endFrame
        val half = msToFrames(loopMs / 2L, rate)
        return maxOf(0L, edge - half) until minOf(totalFrames, edge + half)
    }
    val keptRange get() = startFrame until endFrame
    /** What was removed: the start piece and the end piece, empty ranges when nothing is cut there. */
    val deletedStart get() = 0L until startFrame
    val deletedEnd get() = endFrame until totalFrames

    companion object {
        const val MIN_KEPT_MS = 100
        const val LOOP_MS = 3000
        fun minFrames(total: Long, rate: Int) = minOf(total, msToFrames(MIN_KEPT_MS.toLong(), rate))
        fun msToFrames(ms: Long, rate: Int) = (ms * rate + (if (ms >= 0) 500 else -500)) / 1000
        /** The one written form the whole app shows: hours, minutes, seconds and hundredths, two digits each. */
        fun format(frame: Long, rate: Int): String {
            val ms = (frame * 1000 + rate / 2) / rate
            return ClockFields.written(ms)
        }
        /** Accepts the written four parts (00.00,05,50), and the older h:mm:ss.hh, mm:ss.hh, ss.hh and plain seconds.
         * Every part is checked: the seconds place runs 0 to 59, so "1:75" is refused instead of being quietly read as 2:15.
         * Returns a frame, or null when the text is not a time. */
        fun parseTime(text: String, rate: Int): Long? {
            val t = text.trim()
            if (t.isEmpty() || t.startsWith("-")) return null
            if (t.count { it == ',' } >= 2 || ClockFields.typedParts(t).size == 4) {
                val four = ClockFields.parseTyped(t) ?: return null
                return when (four) {
                    is ClockFields.Result.Ok -> (four.ms * rate + 500) / 1000
                    is ClockFields.Result.Refused -> null
                }
            }
            val parts = t.replace(',', '.').split(':')
            if (parts.size > 3 || parts.any { it.isEmpty() }) return null
            for ((i, part) in parts.withIndex()) {
                val last = i == parts.lastIndex
                if (!(if (last) Regex("\\d+(\\.\\d{0,2})?") else Regex("\\d+")).matches(part)) return null
                if (!last && i > 0 && part.toDouble() >= 60) return null
            }
            val n = parts.map { it.toDouble() }
            if (n.size > 1 && n.last() >= 60) return null
            val seconds = when (n.size) { 3 -> n[0] * 3600 + n[1] * 60 + n[2]; 2 -> n[0] * 60 + n[1]; else -> n[0] }
            val ms = Math.round(seconds * 1000)
            return (ms * rate + 500) / 1000
        }
    }
}
