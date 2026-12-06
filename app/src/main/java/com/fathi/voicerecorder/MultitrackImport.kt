package com.fathi.voicerecorder

import java.util.UUID

/** Track naming and multi-clip import arrangement. Pure project edits, no file copies or moves. */
internal object MultitrackImport {
 enum class Mode { OWN_TRACKS, ONE_AFTER_ANOTHER }
 private val DEFAULT=Regex("Track [0-9]+")
 fun isDefaultName(name:String)=DEFAULT.matches(name)
 /** "Track 1", "Track 2" ... the first number not already used. */
 fun nextDefaultName(p:MultitrackProject):String{var n=p.tracks.size+1;val used=p.tracks.map{it.name}.toSet();while("Track "+n in used)n++;return "Track "+n}
 fun addEmptyTrack(p:MultitrackProject,id:String="t"+UUID.randomUUID().toString().replace("-","")):MultitrackProject{
  require(p.tracks.size<256){"At most 256 tracks"};return p.copy(tracks=p.tracks+MultitrackProject.Track(id,nextDefaultName(p),emptyList()))
 }
 fun clean(name:String):String=name.filter{it.code>=32}.trim().take(1024)
 fun rename(p:MultitrackProject,trackId:String,name:String):MultitrackProject{
  val c=clean(name);require(c.isNotBlank()){"Type a track name"};require(p.tracks.any{it.id==trackId}){"Unknown track"}
  return p.copy(tracks=p.tracks.map{if(it.id==trackId)it.copy(name=c)else it})
 }
 /** A track that still has a default name takes the name of the first clip put on it. A name the user set is kept. */
 fun applyFirstClipName(p:MultitrackProject,trackId:String,clipName:String):MultitrackProject{
  val t=p.tracks.single{it.id==trackId};val c=clean(clipName)
  return if(isDefaultName(t.name) && c.isNotBlank())rename(p,trackId,c) else p
 }
 /** [after] is [before] plus one new single-clip track per imported file, in pick order.
  * OWN_TRACKS keeps them as separate tracks named after their files. ONE_AFTER_ANOTHER puts all clips on
  * [targetTrackId], each starting where the previous one ends, after anything already on that track. */
 fun arrange(before:MultitrackProject,after:MultitrackProject,mode:Mode,targetTrackId:String?):MultitrackProject{
  val known=before.tracks.map{it.id}.toSet();val added=after.tracks.filter{it.id !in known}
  require(added.isNotEmpty() && added.all{it.clips.size==1}){"Nothing to arrange"}
  if(mode==Mode.OWN_TRACKS)return after
  val target=requireNotNull(targetTrackId){"Choose the track for one after another"}
  require(after.tracks.any{it.id==target}){"Unknown track"}
  var end=after.tracks.single{it.id==target}.clips.maxOfOrNull{it.position+it.frames} ?: 0L
  val moved=added.map{t->val c=t.clips.single();val at=end;end=Math.addExact(end,c.frames);c.copy(position=at)}
  val tracks=after.tracks.filter{it.id !in added.map{a->a.id}.toSet()}.map{t->if(t.id==target)t.copy(clips=t.clips+moved)else t}
  val joined=after.copy(tracks=tracks)
  val first=if(after.tracks.single{it.id==target}.clips.isEmpty())added.first().name else ""
  return if(first.isNotEmpty())applyFirstClipName(joined,target,first) else joined
 }
}
