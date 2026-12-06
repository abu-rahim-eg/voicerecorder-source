package com.fathi.voicerecorder

import java.util.Locale

/** Insert one or more files at the cursor. Pure project edit. The files are already attached as sources by
 * [MultitrackAddSource.add]; each one arrives in [after] as a new single-clip track, in pick order.
 * The first file starts exactly at the cursor and the next ones follow it. With push on, the clip under the cursor is split
 * and every later clip on the pushed tracks moves later by the total length. With push off, nothing moves (overlay).
 * Inserting past the last clip simply makes the project longer. */
internal object InsertFile {
 data class Result(val project:MultitrackProject,val trackId:String,val trackName:String,val start:Long,val end:Long,val clipIds:List<String>,val moved:Int,val overlaid:Int,val push:Boolean)
 /** The track an insert goes to: the one selected track (or the track holding the one selected clip), else null for a new track. */
 fun targetTrack(p:MultitrackProject,s:MultitrackEdits.Selection):String? {
  if(s.tracks.size==1 && s.clips.isEmpty())return s.tracks.single().takeIf{id->p.tracks.any{it.id==id}}
  if(s.tracks.isEmpty() && s.clips.isNotEmpty()){
   val owners=p.tracks.filter{t->t.clips.any{it.id in s.clips}}
   if(owners.size==1)return owners.single().id
  }
  return null
 }
 /** Whether the ripple rules say later clips should move: the track's own setting wins, then the project setting. */
 fun defaultPush(p:MultitrackProject,trackId:String?):Boolean {
  val t=trackId?.let{id->p.tracks.firstOrNull{it.id==id}}
  return t?.ripple ?: (p.ripple!=MultitrackEdits.Ripple.OFF)
 }
 fun place(before:MultitrackProject,after:MultitrackProject,targetId:String?,cursor:Long,push:Boolean,newId:()->String,locked:Set<String> = emptySet()):Result {
  require(cursor>=0){"Cursor is before the project"}
  val known=before.tracks.map{it.id}.toSet();val added=after.tracks.filter{it.id !in known}
  require(added.isNotEmpty() && added.all{it.clips.size==1}){"No file was added"}
  val clips=added.map{it.clips.single()};val total=clips.sumOf{it.frames}
  val target=targetId ?: added.first().id
  val newTrack=targetId==null
  require(after.tracks.any{it.id==target}){"Unknown track"}
  require(target !in locked){"The track is locked"}
  var q=after.copy(tracks=after.tracks.filter{it.id !in added.map{a->a.id}.toSet() || (newTrack && it.id==target)}.map{t->if(newTrack && t.id==target)t.copy(clips=emptyList()) else t})
  val old=before.tracks.flatMap{t->t.clips.map{it.id to it.position}}.toMap()
  var overlaid=0
  if(push){
   val pushing=q.tracks.filter{t->t.id==target || (t.ripple ?: (q.ripple==MultitrackEdits.Ripple.ALL))}.map{it.id}.toSet()
   require(pushing.none{it in locked}){"A locked track would be shifted"}
   for(t in q.tracks.filter{it.id in pushing})for(c in t.clips)if(c.position<cursor && cursor<c.position+c.frames)q=q.split(c.id,cursor-c.position,newId())
   q=q.copy(tracks=q.tracks.map{t->if(t.id in pushing)t.copy(clips=t.clips.map{c->if(c.position>=cursor)c.copy(position=Math.addExact(c.position,total)) else c}) else t})
  } else {
   overlaid=q.tracks.single{it.id==target}.clips.count{c->c.position<cursor+total && c.position+c.frames>cursor}
  }
  var at=cursor;val placed=ArrayList<MultitrackProject.Clip>()
  for(c in clips){placed.add(c.copy(position=at));at=Math.addExact(at,c.frames)}
  val name=if(newTrack)added.first().name else q.tracks.single{it.id==target}.name
  q=q.copy(tracks=q.tracks.map{t->if(t.id==target)t.copy(clips=t.clips+placed) else t})
  q.validate()
  val moved=q.tracks.flatMap{t->t.clips}.count{c->old[c.id]!=null && old[c.id]!=c.position}
  return Result(q,target,name,cursor,at,placed.map{it.id},moved,overlaid,push)
 }
 fun speak(r:Result,names:List<String>,rate:Int):String {
  fun sec(f:Long)=String.format(Locale.US,"%.3f",f/rate.toDouble())
  val what=if(names.size==1)"Inserted "+names.single() else "Inserted "+names.size+" files"
  val tail=if(r.push)(if(r.moved==0)". Nothing was after it to push" else ". "+r.moved+(if(r.moved==1)" later clip" else " later clips")+" pushed later")
   else if(r.overlaid>0)". Overlay: it now overlaps "+r.overlaid+(if(r.overlaid==1)" clip" else " clips") else ". Overlay: nothing moved"
  return what+", "+sec(r.end-r.start)+" seconds, on "+r.trackName+", from "+sec(r.start)+" to "+sec(r.end)+tail+". The cursor is at its end. Undo is available"
 }
}
