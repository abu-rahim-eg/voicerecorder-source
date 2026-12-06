package com.fathi.voicerecorder

import java.util.Locale

/** Per-track ripple. A track's own setting wins over the project setting.
 * Follow (null): the project setting decides, as before. On: the track always shifts with a ripple edit. Off: it never does.
 * New tracks follow the project setting. */
internal object TrackRipple {
 fun label(t:MultitrackProject.Track)=when(t.ripple){null->"follows the project setting";true->"on";false->"off"}
 fun projectLabel(r:MultitrackEdits.Ripple)=when(r){MultitrackEdits.Ripple.OFF->"off";MultitrackEdits.Ripple.TRACK->"the edited track only";MultitrackEdits.Ripple.ALL->"all tracks"}
 /** Follow, then on, then off, then follow again. */
 fun cycle(p:MultitrackProject,trackId:String):MultitrackProject {
  val t=requireNotNull(p.tracks.firstOrNull{it.id==trackId}){"Unknown track"}
  val next:Boolean?=when(t.ripple){null->true;true->false;false->null}
  return p.copy(tracks=p.tracks.map{if(it.id==trackId)it.copy(ripple=next) else it})
 }
 fun set(p:MultitrackProject,trackId:String,value:Boolean?):MultitrackProject {
  require(p.tracks.any{it.id==trackId}){"Unknown track"}
  return p.copy(tracks=p.tracks.map{if(it.id==trackId)it.copy(ripple=value) else it})
 }
 private fun sec(frames:Long,rate:Int)=String.format(Locale.US,"%.3f",Math.abs(frames)/rate.toDouble())
 /** What an edit moved, track by track, by comparing clip starts before and after. Clips in skip are the edit itself. */
 fun speak(before:MultitrackProject,after:MultitrackProject,skip:Set<String> = emptySet()):String {
  val old=before.tracks.flatMap{t->t.clips.map{it.id to it.position}}.toMap()
  val parts=ArrayList<String>()
  for(t in after.tracks){
   val moves=t.clips.filter{it.id !in skip && old[it.id]!=null && old[it.id]!=it.position}.map{it.position-old.getValue(it.id)}
   if(moves.isEmpty())continue
   val first=moves.first()
   val dir=if(first>0)"later" else "earlier"
   val same=moves.all{it==first}
   parts.add("Ripple on "+t.name+": "+moves.size+(if(moves.size==1)" clip" else " clips")+" moved "+dir+(if(same)" by "+sec(first,after.rate)+" seconds" else " by different amounts"))
  }
  return if(parts.isEmpty())"Ripple moved nothing" else parts.joinToString(". ")
 }
}
