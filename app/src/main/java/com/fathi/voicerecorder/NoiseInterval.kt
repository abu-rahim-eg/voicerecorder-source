package com.fathi.voicerecorder

/** Millisecond interval editing without changing its length while shifting. */
internal object NoiseInterval {
 data class Selection(val startMs:Long,val durationMs:Int) {val endMs get()=startMs+durationMs}
 fun shift(s:Selection,delta:Long,totalMs:Long):Selection {
  require(s.durationMs in 20..10000 && totalMs>=s.durationMs)
  return s.copy(startMs=(s.startMs+delta).coerceIn(0,totalMs-s.durationMs))
 }
 fun startHere(s:Selection,position:Long,totalMs:Long)=shift(s,position-s.startMs,totalMs)
 fun endHere(s:Selection,position:Long,totalMs:Long):Selection {
  require(totalMs>=20 && s.startMs in 0..totalMs-20)
  return s.copy(durationMs=(position-s.startMs).coerceIn(20,minOf(10000,totalMs-s.startMs)).toInt())
 }
}
