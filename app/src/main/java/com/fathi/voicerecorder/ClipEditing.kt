package com.fathi.voicerecorder

/** Clipboard, delete with ripple and split-all editing. Decisions only, audio is never changed. */
internal object ClipEditing {
 data class Piece(val trackId:String,val clip:MultitrackProject.Clip,val offset:Long)
 /** In memory only. It is lost when the app closes and is not saved in the project. */
 object Clipboard{
  @Volatile var pieces:List<Piece> = emptyList(); @Volatile var sources:List<MultitrackProject.Source> = emptyList()
  fun clear(){pieces=emptyList();sources=emptyList()}
  fun isEmpty()=pieces.isEmpty()
 }
 private fun selectedClips(p:MultitrackProject,s:MultitrackEdits.Selection):List<Pair<String,MultitrackProject.Clip>>{
  s.validate(p);return p.tracks.flatMap{t->t.clips.filter{t.id in s.tracks || it.id in s.clips}.map{t.id to it}}
 }
 fun copy(p:MultitrackProject,s:MultitrackEdits.Selection):Int{
  val sel=selectedClips(p,s);require(sel.isNotEmpty()){"Select a clip or a track with clips first"}
  val start=sel.minOf{it.second.position}
  Clipboard.pieces=sel.map{(t,c)->Piece(t,c,c.position-start)}
  Clipboard.sources=p.sources.filter{src->sel.any{it.second.sourceId==src.id}}
  return sel.size
 }
 /** Remove the clips, leave a gap. Returns the new project and how many were removed. */
 fun remove(p:MultitrackProject,s:MultitrackEdits.Selection,locked:Set<String> = emptySet()):Pair<MultitrackProject,Int>{
  val sel=selectedClips(p,s);require(sel.isNotEmpty()){"Select a clip or a track with clips first"}
  require(sel.none{it.first in locked}){"A locked track would be changed"}
  val ids=sel.map{it.second.id}.toSet()
  var q=p;for(id in ids)q=q.removeClip(id)
  return q to ids.size
 }
 /** Remove the clips and shift later clips earlier by the removed span. Ripple ALL shifts every track, otherwise only the tracks that lost clips. */
 fun deleteRipple(p:MultitrackProject,s:MultitrackEdits.Selection,locked:Set<String> = emptySet()):Pair<MultitrackProject,Long>{
  val sel=selectedClips(p,s);require(sel.isNotEmpty()){"Select a clip or a track with clips first"}
  require(sel.none{it.first in locked}){"A locked track would be changed"}
  val from=sel.minOf{it.second.position};val until=sel.maxOf{it.second.position+it.second.frames};val gap=until-from
  val touched=sel.map{it.first}.toSet();val ids=sel.map{it.second.id}.toSet()
  val shifting=p.tracks.filter{it.ripple ?: (p.ripple==MultitrackEdits.Ripple.ALL || it.id in touched)}
  require(shifting.none{t->t.id in locked && t.clips.any{it.id !in ids && it.position>=until}}){"A locked track would be shifted"}
  var q=p;for(id in ids)q=q.removeClip(id)
  val shiftIds=shifting.flatMap{t->t.clips.filter{it.id !in ids && it.position>=until}}.map{it.id}.toSet()
  q=q.copy(tracks=q.tracks.map{t->t.copy(clips=t.clips.map{c->if(c.id in shiftIds)c.copy(position=c.position-gap) else c})})
  return q to gap
 }
 /** Insert silence of a length at the cursor and shift later material. Ripple ALL shifts every track, otherwise only the selected tracks.
  * A clip that crosses the cursor is split there, so its right part moves. Clips with fades that cross the cursor must have their fades cleared first. */
 fun insertSilence(p:MultitrackProject,s:MultitrackEdits.Selection,at:Long,length:Long,newId:()->String,locked:Set<String> = emptySet()):MultitrackProject{
  require(length>0){"Silence length must be more than zero"};require(at>=0){"Cursor is before the project"}
  val shifting=p.tracks.filter{it.ripple ?: (p.ripple==MultitrackEdits.Ripple.ALL || it.id in s.tracks || it.clips.any{c->c.id in s.clips})}
  require(shifting.isNotEmpty()){"Select a track or clip first, or turn ripple to all tracks"}
  require(shifting.none{it.id in locked}){"A locked track would be shifted"}
  var q=p
  for(t in shifting)for(c in t.clips)if(c.position<at && at<c.position+c.frames)q=q.split(c.id,at-c.position,newId())
  val ids=shifting.map{it.id}.toSet()
  return q.copy(tracks=q.tracks.map{t->if(t.id in ids)t.copy(clips=t.clips.map{c->if(c.position>=at)c.copy(position=Math.addExact(c.position,length)) else c}) else t}).also{it.validate()}
 }
 /** Paste at the cursor. One selected track takes every piece, otherwise each piece returns to its own track. */
 fun paste(p:MultitrackProject,selectedTracks:Set<String>,cursor:Long,newId:()->String,locked:Set<String> = emptySet()):Pair<MultitrackProject,Int>{
  require(!Clipboard.isEmpty()){"The clipboard is empty"}
  require(cursor>=0){"Cursor is before the project"}
  val known=p.sources.map{it.id}.toSet()
  var q=p
  for(src in Clipboard.sources)if(src.id !in known){
   require(p.sources.none{it.reference==src.reference}){"A source with the same file has another id"}
   q=q.copy(sources=q.sources+src)
  }
  val single=selectedTracks.singleOrNull()
  val perTrack=LinkedHashMap<String,MutableList<MultitrackProject.Clip>>()
  for(piece in Clipboard.pieces){
   val target=single ?: piece.trackId
   require(q.tracks.any{it.id==target}){"The original track no longer exists. Select one track to paste into"}
   require(target !in locked){"The target track is locked"}
   perTrack.getOrPut(target){mutableListOf()}.add(piece.clip.copy(id=newId(),position=cursor+piece.offset))
  }
  q=q.copy(tracks=q.tracks.map{t->perTrack[t.id]?.let{t.copy(clips=t.clips+it)} ?: t})
  return q to Clipboard.pieces.size
 }
 data class SplitAll(val project:MultitrackProject,val split:Int,val skippedFades:Int,val skippedLocked:Int)
 /** Split every clip under the cursor on the selected tracks (and the tracks of selected clips). */
 fun splitAllAtCursor(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long,locked:Set<String> = emptySet(),newId:()->String):SplitAll{
  s.validate(p)
  val tracks=p.tracks.filter{t->t.id in s.tracks || t.clips.any{it.id in s.clips}}
  require(tracks.isNotEmpty()){"Select one or more tracks first"}
  var q=p;var n=0;var fades=0;var lockedSkips=0
  for(t in tracks)for(c in t.clips.filter{cursor>it.position && cursor<it.position+it.frames}){
   if(t.id in locked){lockedSkips++;continue}
   if(c.fadeInFrames!=0L || c.fadeOutFrames!=0L){fades++;continue}
   q=q.split(c.id,cursor-c.position,newId());n++
  }
  require(n+fades+lockedSkips>0){"No clip on the selected tracks is under the cursor"}
  return SplitAll(q,n,fades,lockedSkips)
 }
 fun describeSplit(r:SplitAll):String=r.split.toString()+" clips split"+(if(r.skippedFades>0)". "+r.skippedFades+" skipped because they have fades. Clear the fades first" else "")+(if(r.skippedLocked>0)". "+r.skippedLocked+" skipped on locked tracks" else "")
}
