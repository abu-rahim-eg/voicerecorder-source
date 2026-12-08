package com.fathi.voicerecorder

import java.math.BigInteger

/** Exact movement arithmetic. Milliseconds round to the nearest project frame, half up.
 * Reports use the pre-move project/track end, not a changing denominator during a repeat. */
internal object TimelineMovement {
 enum class Unit { MILLISECONDS, FRAMES }
 data class Step(val value:Long,val unit:Unit) {
  init {require(value>0)}
  fun frames(rate:Int):Long {
   require(rate in 8000..192000)
   val number=if(unit==Unit.FRAMES)BigInteger.valueOf(value) else
    BigInteger.valueOf(value).multiply(BigInteger.valueOf(rate.toLong())).add(BigInteger.valueOf(500)).divide(BigInteger.valueOf(1000))
   require(number.signum()>0 && number<=BigInteger.valueOf(Long.MAX_VALUE)){"Movement step exceeds supported frame range"}
   return number.toLong()
  }
 }
 // Movement is counted in hundredths: ten milliseconds a step, 0 to 99 of them to a second. No one-millisecond
 // steps are offered, and a movement smaller than one hundredth is spoken as less than one hundredth.
 val millisecondPresets=listOf(10L,20L,30L,40L,50L,100L,250L,500L,1000L)
 val framePresets=listOf(1L,2L,5L,10L,25L,50L,100L,250L,500L,1000L,5000L,10000L)
 data class Report(val deltaFrames:Long,val startFrame:Long,val rate:Int,val referenceFrames:Long) {
  init {require(rate in 8000..192000 && startFrame>=0 && referenceFrames>=0)}
  val deltaMilliseconds:Double get()=deltaFrames.toDouble()*1000.0/rate
  val startMilliseconds:Double get()=startFrame.toDouble()*1000.0/rate
  val percentage:Double? get()=if(referenceFrames==0L)null else deltaFrames.toDouble()*100.0/referenceFrames
 }
 data class Applied(val project:MultitrackProject,val report:Report)
 fun apply(project:MultitrackProject,selection:MultitrackEdits.Selection,delta:Long,ripple:MultitrackEdits.Ripple,locked:Set<String> = emptySet(),snapTolerance:Long?=null,referenceFrames:Long=project.durationFrames,extraSnapTargets:List<Long> = emptyList()):Applied {
  selection.validate(project);require(referenceFrames>=0)
  val clips=project.tracks.flatMap{t->t.clips.filter{t.id in selection.tracks || it.id in selection.clips}}
  require(clips.isNotEmpty()) {"Select a clip or nonempty track"}
  val start=clips.minOf{it.position};val desired=Math.addExact(start,delta)
  require(desired>=0){"Movement would start before the project"}
  val snapped=if(snapTolerance==null)desired else MultitrackEdits.snap(project,selection,desired,snapTolerance,extraSnapTargets)
  // Never trap small repeated steps at an edge, or snap against the requested direction.
  val target=if((delta>0 && snapped<=start) || (delta<0 && snapped>=start))desired else snapped
  val actual=Math.subtractExact(target,start)
  val moved=MultitrackEdits.move(project,selection,actual,ripple,locked).project
  return Applied(moved,report(project,moved,selection).copy(referenceFrames=referenceFrames))
 }
 fun report(before:MultitrackProject,after:MultitrackProject,selection:MultitrackEdits.Selection,trackReference:String?=null):Report {
  require(before.rate==after.rate);selection.validate(before);selection.validate(after)
  fun selected(p:MultitrackProject)=p.tracks.flatMap{t->t.clips.filter{t.id in selection.tracks || it.id in selection.clips}}.associateBy{it.id}
  val old=selected(before);val next=selected(after);require(old.isNotEmpty() && old.keys==next.keys)
  val deltas=old.map{(id,c)->Math.subtractExact(next.getValue(id).position,c.position)}.distinct()
  require(deltas.size==1){"Selected items did not move as one group"}
  val reference=if(trackReference==null)before.durationFrames else before.tracks.single{it.id==trackReference}.clips.maxOfOrNull{it.position+it.frames} ?: 0L
  return Report(deltas.single(),next.values.minOf{it.position},before.rate,reference)
 }
}
