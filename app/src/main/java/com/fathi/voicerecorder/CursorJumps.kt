package com.fathi.voicerecorder

import java.util.Locale

/** Cursor moves by ear: go to a typed time, jump to the next or previous clip edge. Pure, no audio. */
internal object CursorJumps {
 data class Jump(val frame:Long,val spoken:String)
 /** Parses the four places ("00.01,02,50"), and the older seconds and milliseconds forms. Negative is refused. The
  * cursor stops at the project end. */
 fun parse(text:String,p:MultitrackProject):Long {
  require(text.isNotBlank()){"Type a time in hours, minutes, seconds and hundredths, such as 00.01,02,50. Twelve seconds can also be typed as 12s"}
  val f=try{TypedTimes.parseFrames(text,p.rate,false)}catch(e:Exception){throw IllegalArgumentException(e.message ?: "Not a time. Try 00.01,02,50 for one minute, two seconds and fifty hundredths")}
  require(f>=0){"The time is before the start"}
  return f
 }
 fun goTo(p:MultitrackProject,frame:Long):Jump {
  val at=frame.coerceIn(0,p.durationFrames)
  val note=if(frame>p.durationFrames)". That is past the end, so the cursor is at the end" else ""
  return Jump(at,"Cursor at "+MultitrackStatus.clockMs(at,p.rate)+note+". "+under(p,at))
 }
 private fun under(p:MultitrackProject,at:Long):String {
  if(p.tracks.isEmpty())return "No tracks"
  return p.tracks.joinToString(". "){t->
   val i=t.clips.sortedBy{it.position}.indexOfFirst{at>=it.position && at<it.position+it.frames}
   if(i>=0){val c=t.clips.sortedBy{it.position}[i];t.name+": clip "+(i+1)+" of "+t.clips.size+", "+MultitrackStatus.clockMs(at-c.position,p.rate)+" into it"}
   else t.name+": silence"
  }
 }
 private data class Edge(val frame:Long,val start:Boolean,val clip:String,val track:String)
 private fun edges(p:MultitrackProject,s:MultitrackEdits.Selection):List<Edge> {
  s.validate(p)
  val scope=(s.tracks+p.tracks.filter{t->t.clips.any{it.id in s.clips}}.map{it.id}).ifEmpty{p.tracks.map{it.id}.toSet()}
  return p.tracks.filter{it.id in scope}.flatMap{t->t.clips.flatMap{c->listOf(Edge(c.position,true,c.id,t.name),Edge(c.position+c.frames,false,c.id,t.name))}}
 }
 private fun say(p:MultitrackProject,at:Long,all:List<Edge>):String {
  val here=all.filter{it.frame==at};val e=here.first()
  val more=if(here.size>1)", and "+(here.size-1)+(if(here.size==2)" more edge" else " more edges")+" at the same time" else ""
  return (if(e.start)"Clip start" else "Clip end")+" of "+e.clip+" on "+e.track+" at "+MultitrackStatus.clockMs(at,p.rate)+more
 }
 fun next(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long):Jump {
  val all=edges(p,s);val at=all.map{it.frame}.filter{it>cursor}.minOrNull() ?: return Jump(cursor,"No more clip edges after the cursor")
  return Jump(at,say(p,at,all))
 }
 fun previous(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long):Jump {
  val all=edges(p,s);val at=all.map{it.frame}.filter{it<cursor}.maxOrNull() ?: return Jump(cursor,"No clip edges before the cursor")
  return Jump(at,say(p,at,all))
 }
}
