package com.fathi.voicerecorder

/** Positions are spoken in the same four places every other window uses, and the exact sample number is said beside
 * each one, so the spoken form obeys the time rule and nothing is rounded away. */
internal object AudioEditListReadout {
 data class Row(val index:Int,val sourceStart:Long,val sourceEnd:Long,val outputStart:Long,val outputEnd:Long,val duration:Long) {
  fun describe(rate:Int):String {
   require(rate>0)
   fun at(frames:Long)=SpokenTime.position(frames,rate)+", sample "+frames
   return "Segment ${index+1}. Source from ${at(sourceStart)} to ${at(sourceEnd)}. Arrangement from ${at(outputStart)} to ${at(outputEnd)}. Duration ${SpokenTime.position(duration,rate)}, "+duration+" samples."
  }
 }
 fun rows(plan:AudioEditList):List<Row> {
  var position=0L
  return plan.segments.mapIndexed { index,s ->
   val end=Math.addExact(position,s.frames)
   Row(index,s.from,Math.addExact(s.from,s.frames),position,end,s.frames).also{position=end}
  }
 }
}
