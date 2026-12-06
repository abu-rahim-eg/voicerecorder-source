package com.fathi.voicerecorder

import java.util.Locale

/** Moves of a whole selection: to a track with a chosen start, to the cursor, up or down the track list, and
 * "select from the cursor onward". Pure project edits. Overlap is allowed and reported, never trimmed or refused. */
internal object SelectionMoves {
 data class Result(val project:MultitrackProject,val ids:Set<String>,val warning:String)
 fun ids(p:MultitrackProject,s:MultitrackEdits.Selection):Set<String>{
  s.validate(p);return p.tracks.flatMap{t->t.clips.filter{t.id in s.tracks || it.id in s.clips}}.map{it.id}.toSet()
 }
 private fun earliest(p:MultitrackProject,ids:Set<String>)=p.tracks.flatMap{it.clips}.filter{it.id in ids}.minOf{it.position}
 private fun requireUnlocked(p:MultitrackProject,ids:Set<String>,locked:Set<String>){
  require(p.tracks.none{t->t.id in locked && t.clips.any{it.id in ids}}){"A selected clip is on a locked track"}
 }
 /** Move to a track. startAt null keeps every start. Otherwise the earliest selected clip starts at startAt and the others keep their gaps. Ripple is not applied. */
 fun transfer(p:MultitrackProject,s:MultitrackEdits.Selection,target:String,startAt:Long?,locked:Set<String> = emptySet()):Result {
  val ids=ids(p,s);require(ids.isNotEmpty()){"Select a clip or a track with clips first"}
  require(startAt==null || startAt>=0){"The start is before the project"}
  requireUnlocked(p,ids,locked)
  var q=p
  if(startAt!=null){
   val delta=startAt-earliest(p,ids)
   q=p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.map{c->if(c.id in ids)c.copy(position=Math.addExact(c.position,delta)) else c})})
  }
  q=MultitrackEdits.transfer(q,MultitrackEdits.Selection(clips=ids),target,locked)
  return Result(q,ids,overlapWarning(q,ids))
 }
 /** The earliest selected clip lands on the cursor and the others keep their gaps. Later clips follow the ripple rules. */
 fun moveToCursor(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long,ripple:MultitrackEdits.Ripple,locked:Set<String> = emptySet()):Result {
  val ids=ids(p,s);require(ids.isNotEmpty()){"Select a clip or a track with clips first"};require(cursor>=0)
  val delta=cursor-earliest(p,ids)
  require(delta!=0L){"The selection already starts at the cursor"}
  val q=MultitrackEdits.move(p,MultitrackEdits.Selection(clips=ids),delta,ripple,locked).project
  return Result(q,ids,overlapWarning(q,ids))
 }
 /** Every selected clip moves by [steps] places in the track list, keeping its start. Positive is down. All targets must exist and be unlocked. */
 fun shiftTracks(p:MultitrackProject,s:MultitrackEdits.Selection,steps:Int,locked:Set<String> = emptySet()):Result {
  val ids=ids(p,s);require(ids.isNotEmpty()){"Select a clip or a track with clips first"};require(steps!=0){"Type a number of tracks other than zero"}
  requireUnlocked(p,ids,locked)
  val index=p.tracks.withIndex().associate{it.value.id to it.index}
  val moves=HashMap<String,String>()
  for(t in p.tracks)for(c in t.clips)if(c.id in ids){
   val to=index.getValue(t.id)+steps
   require(to in p.tracks.indices){"Track "+t.name+" cannot go "+Math.abs(steps)+(if(Math.abs(steps)==1)" track " else " tracks ")+(if(steps>0)"down" else "up")+": there is no track there"}
   val target=p.tracks[to];require(target.id !in locked){"Track "+target.name+" is locked"}
   moves[c.id]=target.id
  }
  val byTarget=HashMap<String,MutableList<MultitrackProject.Clip>>()
  for(t in p.tracks)for(c in t.clips)moves[c.id]?.let{byTarget.getOrPut(it){mutableListOf()}.add(c)}
  val q=p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.filterNot{it.id in ids}+(byTarget[t.id] ?: emptyList()))})
  q.validate()
  return Result(q,ids,overlapWarning(q,ids))
 }
 /** Every clip that starts at or after the cursor on the selected tracks, or on all tracks when none is selected. */
 fun selectFromCursor(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long):MultitrackEdits.Selection {
  s.validate(p)
  val tracks=(s.tracks+p.tracks.filter{t->t.clips.any{it.id in s.clips}}.map{it.id}).ifEmpty{p.tracks.map{it.id}.toSet()}
  val picked=p.tracks.filter{it.id in tracks}.flatMap{t->t.clips.filter{it.position>=cursor}}.map{it.id}.toSet()
  require(picked.isNotEmpty()){"No clip starts at or after the cursor"}
  return MultitrackEdits.Selection(clips=picked)
 }
 /** For each track, how many clips that were not moved overlap a moved clip. Empty when none. */
 fun overlapWarning(p:MultitrackProject,moved:Set<String>):String {
  val parts=ArrayList<String>()
  for(t in p.tracks){
   val mine=t.clips.filter{it.id in moved};if(mine.isEmpty())continue
   val hit=t.clips.filter{o->o.id !in moved && mine.any{m->o.position<m.position+m.frames && m.position<o.position+o.frames}}
   if(hit.isNotEmpty())parts.add("Now overlaps "+hit.size+(if(hit.size==1)" clip" else " clips")+" on "+t.name)
  }
  return parts.joinToString(". ")
 }
 fun speak(p:MultitrackProject,r:Result,what:String):String {
  val starts=p.tracks.flatMap{it.clips}.filter{it.id in r.ids}.minOf{it.position}
  val s=what+". "+r.ids.size+(if(r.ids.size==1)" clip" else " clips")+", first start "+String.format(Locale.US,"%.3f",starts/p.rate.toDouble())+" seconds"
  return s+(if(r.warning.isEmpty())"" else ". "+r.warning)+". Undo is available"
 }
}
