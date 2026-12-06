package com.fathi.voicerecorder

/** Positions in seconds with six decimals (exact to the sample); edit boundaries are never rounded. */
internal object AudioEditListReadout {
 data class Row(val index:Int,val sourceStart:Long,val sourceEnd:Long,val outputStart:Long,val outputEnd:Long,val duration:Long) {
  fun describe(rate:Int):String {
   require(rate>0)
   fun sec(frames:Long)=java.math.BigDecimal(frames).divide(java.math.BigDecimal(rate),6,java.math.RoundingMode.HALF_UP).toPlainString()
   return "Segment ${index+1}. Source from ${sec(sourceStart)} to ${sec(sourceEnd)} seconds. Arrangement from ${sec(outputStart)} to ${sec(outputEnd)} seconds. Duration ${sec(duration)} seconds."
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
