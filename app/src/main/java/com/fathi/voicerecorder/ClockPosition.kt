package com.fathi.voicerecorder

/** The position as he hears it: counted from the start box, with the position from the start of the file kept beside it.
 * The start box and the end box define the file, so a number he hears is measured from the start box, and the same line
 * says where that is in the file so nothing has to be worked out. */
internal object ClockPosition {
 /** relativeMs is measured from the start box; spanMs is the distance between the boxes; absoluteMs is from the file start. */
 data class Reading(val relativeMs: Long, val spanMs: Long, val absoluteMs: Long)

 fun of(positionMs: Long, startMs: Long, endMs: Long, durationMs: Long): Reading {
  val total = durationMs.coerceAtLeast(0L)
  val start = startMs.coerceIn(0L, total)
  val end = if (endMs > start) endMs.coerceAtMost(maxOf(start + 1L, total)) else total
  val span = maxOf(1L, end - start)
  val absolute = positionMs.coerceIn(start, maxOf(start, end))
  return Reading((absolute - start).coerceIn(0L, span), span, absolute)
 }

 fun percent(reading: Reading): Int = if (reading.spanMs <= 0L) 0 else ((reading.relativeMs * 100) / reading.spanMs).toInt()

 /** Where in the file a relative number points, for a control that speaks and moves in the same numbers. */
 fun fileMs(startMs: Long, relativeMs: Long): Long = startMs.coerceAtLeast(0L) + relativeMs.coerceAtLeast(0L)

 fun spoken(reading: Reading): String =
  ClockFields.speak(reading.relativeMs) + " from the start box, that is " + ClockFields.speak(reading.absoluteMs) + " from the start of the file"

 fun spokenAt(reading: Reading, relativeMs: Long): String {
  val relative = relativeMs.coerceIn(0L, reading.spanMs)
  return ClockFields.speak(relative) + " from the start box, that is " +
   ClockFields.speak(reading.absoluteMs - reading.relativeMs + relative) + " from the start of the file"
 }
}
