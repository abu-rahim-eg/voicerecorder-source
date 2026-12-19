package com.fathi.voicerecorder

/** Three joint edits by ear: duplicate a clip, fade across a joint, set the gap between two clips. Decisions only, audio is never changed. */
internal object ClipJoints {
 data class Result(val project:MultitrackProject,val spoken:String,val clips:Set<String> = emptySet())
 private fun clock(p:MultitrackProject,frames:Long)=MultitrackStatus.clockMs(frames,p.rate)
 private fun trackOf(p:MultitrackProject,id:String)=p.tracks.single{t->t.clips.any{it.id==id}}

 /** One selected clip. Returns it, or refuses with a clear reason. */
 private fun single(p:MultitrackProject,s:MultitrackEdits.Selection):MultitrackProject.Clip{
  s.validate(p)
  val ids=s.clips.ifEmpty{s.tracks.flatMap{id->p.tracks.single{it.id==id}.clips.map{it.id}}.toSet()}
  require(ids.size==1){if(ids.isEmpty())"Select one clip first" else "Select just one clip to duplicate, you have "+ids.size}
  return p.tracks.flatMap{it.clips}.single{it.id==ids.single()}
 }
 /** The earlier clip and the next clip after it on the same track. One selected clip means its next neighbour. Two means those two. */
 fun pair(p:MultitrackProject,s:MultitrackEdits.Selection):Pair<MultitrackProject.Clip,MultitrackProject.Clip>{
  s.validate(p)
  require(s.clips.isNotEmpty() && s.clips.size<=2){"Select one clip, to use the clip after it, or two clips on the same track"}
  val tracks=s.clips.map{trackOf(p,it)}.distinct();require(tracks.size==1){"Choose two clips on the same track"}
  val sorted=tracks.single().clips.sortedWith(compareBy({it.position},{it.id}))
  val chosen=sorted.filter{it.id in s.clips}
  if(chosen.size==2)return chosen[0] to chosen[1]
  val i=sorted.indexOfFirst{it.id==chosen[0].id};require(i+1<sorted.size){"There is no clip after the selected one on this track"}
  return chosen[0] to sorted[i+1]
 }
 private fun overlapNote(p:MultitrackProject,trackId:String,c:MultitrackProject.Clip,ignore:Set<String>):String {
  val hit=p.tracks.single{it.id==trackId}.clips.filter{it.id !in ignore && it.id!=c.id && it.position<c.position+c.frames && c.position<it.position+it.frames}
  return if(hit.isEmpty())"" else ". Warning: it overlaps "+hit.size+(if(hit.size==1)" other clip" else " other clips")+" on the track"
 }

 /** Copy the selected clip right after itself, or at the cursor. Fades, gain and mute copy too. Overlap is allowed and spoken. */
 fun duplicate(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long,atCursor:Boolean,newId:()->String,locked:Set<String> = emptySet()):Result{
  val c=single(p,s);val track=trackOf(p,c.id)
  require(track.id !in locked){"The track is locked"}
  require(!atCursor || cursor>=0){"Cursor is before the project"}
  val at=if(atCursor)cursor else Math.addExact(c.position,c.frames)
  val copy=c.copy(id=newId(),position=at)
  val q=p.copy(tracks=p.tracks.map{t->if(t.id==track.id)t.copy(clips=t.clips+copy) else t}).also{it.validate()}
  return Result(q,"Duplicated "+SpokenRefs.clipOn(track,c.id)+" on "+track.name+(if(atCursor)" at the cursor, " else " right after it, ")+"starting at "+clock(p,at)+", length "+clock(p,c.frames)+overlapNote(q,track.id,copy,emptySet()),setOf(copy.id))
 }

 /** Fade the first clip out and the second in over the same typed time, using ClipFades.set. Clips do not move. A gap or a touch makes a dip, an overlap makes a crossfade. */
 fun crossfade(p:MultitrackProject,s:MultitrackEdits.Selection,frames:Long,curve:ClipFades.Curve,locked:Set<String> = emptySet()):Result{
  val (a,b)=pair(p,s);val track=trackOf(p,a.id)
  require(track.id !in locked){"The track is locked"}
  require(frames>=2){"Type a length in hours, minutes, seconds and hundredths, such as 00.00,00,50 for fifty hundredths"}
  require(!a.muted && !b.muted){"Unmute both clips first"}
  require(frames<=a.frames){"The first clip is only "+clock(p,a.frames)+" long. Type a shorter fade"}
  require(frames<=b.frames){"The second clip is only "+clock(p,b.frames)+" long. Type a shorter fade"}
  var q=ClipFades.set(p,a.id,a.fadeInFrames,frames,curve);q=ClipFades.set(q,b.id,frames,b.fadeOutFrames,curve)
  val gap=b.position-(a.position+a.frames)
  val state=when{gap>0->"There is a gap of "+clock(p,gap)+" between them, so the sound dips to silence there";gap==0L->"They touch, so the sound dips briefly at the joint";else->"They overlap by "+clock(p,-gap)}
  return Result(q.also{it.validate()},"Fade out of "+SpokenRefs.clip(p,a.id)+" and fade in of "+SpokenRefs.clip(p,b.id)+", each "+clock(p,frames)+(if(curve==ClipFades.Curve.EQUAL_POWER)", equal power" else ", linear")+". Clips did not move. "+state,setOf(a.id,b.id))
 }

 /** Set the silent gap between the two clips by moving the second clip and, by the ripple rules, the clips after it. Negative gap is refused here, use nudge for overlap. */
 fun setGap(p:MultitrackProject,s:MultitrackEdits.Selection,gapFrames:Long,ripple:MultitrackEdits.Ripple,locked:Set<String> = emptySet()):Result{
  val (a,b)=pair(p,s);val track=trackOf(p,a.id)
  require(gapFrames>=0){"The gap cannot be negative. Type 0 to make them touch"}
  require(track.id !in locked){"The track is locked"}
  val target=Math.addExact(a.position+a.frames,gapFrames);val delta=target-b.position
  val old=b.position-(a.position+a.frames)
  if(delta==0L)return Result(p,"The gap is already "+clock(p,gapFrames)+". Nothing changed",setOf(a.id,b.id))
  val moved=MultitrackEdits.move(p,MultitrackEdits.Selection(clips=setOf(b.id)),delta,ripple,locked)
  val rip=TrackRipple.speak(p,moved.project,setOf(b.id))
  val over=overlapNote(moved.project,track.id,moved.project.tracks.single{it.id==track.id}.clips.single{it.id==b.id},setOf(a.id))
  return Result(moved.project,"Gap between "+SpokenRefs.clip(p,a.id)+" and "+SpokenRefs.clip(p,b.id)+" is now "+clock(p,gapFrames)+" (was "+(if(old>=0)clock(p,old) else "an overlap of "+clock(p,-old))+"). Second clip moved "+(if(delta>0)"later" else "earlier")+" by "+clock(p,Math.abs(delta))+(if(rip=="Ripple moved nothing")"" else ". "+rip)+over,setOf(a.id,b.id))
 }
}
