package com.fathi.voicerecorder

/** Non-destructive timeline edits shared by gestures, numeric controls and accessibility actions.
 * OFF changes only the selection. TRACK/ALL ripple later item starts by the same frame delta.
 * Intersections are preserved, never silently flattened. All bounds/locks validate atomically. */
internal object MultitrackEdits {
 enum class Ripple { OFF, TRACK, ALL }
 /** The ripple choice said in words, so the raw enum name never reaches the user. */
 fun spoken(ripple:Ripple):String=when(ripple){Ripple.OFF->"off, nothing else moves";Ripple.TRACK->"this track only";Ripple.ALL->"every track"}
 data class Selection(val tracks:Set<String> = emptySet(),val clips:Set<String> = emptySet()) {
  fun validate(p:MultitrackProject){require(tracks.all{id->p.tracks.any{it.id==id}} && clips.all{id->p.tracks.any{t->t.clips.any{it.id==id}}}){"Selection no longer exists"}}
 }
 data class Move(val project:MultitrackProject,val movedIds:Set<String>,val delta:Long)
 private fun add(value:Long,delta:Long):Long=Math.addExact(value,delta).also{require(it>=0){"Movement would start before the project"}}
 private fun selected(p:MultitrackProject,s:Selection):Set<String>{s.validate(p);return p.tracks.flatMap{t->t.clips.filter{t.id in s.tracks || it.id in s.clips}}.map{it.id}.toSet()}
 fun move(p:MultitrackProject,s:Selection,delta:Long,ripple:Ripple=Ripple.OFF,locked:Set<String> = emptySet()):Move {
  p.validate();val ids=selected(p,s);require(ids.isNotEmpty()){"Select a clip or nonempty track"}
  val direct=p.tracks.flatMap{it.clips}.filter{it.id in ids};val earliest=direct.minOf{it.position}
  val touched=p.tracks.filter{t->t.clips.any{it.id in ids}}.map{it.id}.toSet()
  val moved=p.tracks.flatMap{track->track.clips.filter{clip->clip.id in ids || (clip.position>=earliest && (track.ripple ?: (ripple!=Ripple.OFF && (ripple==Ripple.ALL || track.id in touched))))}.map{it.id}}.toSet()
  require(p.tracks.none{t->t.id in locked && t.clips.any{it.id in moved}}){"A locked track would be changed"}
  val changed=p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.map{c->if(c.id in moved)c.copy(position=add(c.position,delta))else c})})
  return Move(changed,moved,delta)
 }
 fun reorderTrack(p:MultitrackProject,id:String,direction:Int):MultitrackProject {
  require(direction in listOf(-1,1));val index=p.tracks.indexOfFirst{it.id==id};require(index>=0){"Unknown track"}
  val next=index+direction;require(next in p.tracks.indices){"Track is already at the edge"}
  val tracks=p.tracks.toMutableList();java.util.Collections.swap(tracks,index,next);return p.copy(tracks=tracks)
 }
 fun transfer(p:MultitrackProject,s:Selection,target:String,locked:Set<String> = emptySet()):MultitrackProject {
  require(p.tracks.any{it.id==target} && target !in locked){"Target track unavailable or locked"};val ids=selected(p,s);require(ids.isNotEmpty())
  require(p.tracks.none{it.id in locked && it.clips.any{c->c.id in ids}}){"Selected source track is locked"}
  val clips=p.tracks.flatMap{it.clips}.filter{it.id in ids}
  return p.copy(tracks=p.tracks.map{t->t.copy(clips=t.clips.filterNot{it.id in ids}+if(t.id==target)clips else emptyList())})
 }
 /** Remove one clip's time range. Ripple shifts only items starting at/after its old end.
  * Overlapping clips remain at their prior starts. No source audio is removed. */
 fun remove(p:MultitrackProject,id:String,ripple:Ripple,locked:Set<String> = emptySet()):MultitrackProject {
  val track=p.tracks.single{t->t.clips.any{it.id==id}};val clip=track.clips.single{it.id==id}
  require(track.id !in locked){"Track is locked"}
  val remaining=p.removeClip(id)
  val ids=remaining.tracks.flatMap{t->if(t.ripple ?: (ripple!=Ripple.OFF && (ripple==Ripple.ALL || t.id==track.id)))t.clips.filter{it.position>=clip.position+clip.frames}.map{it.id}else emptyList()}.toSet()
  return if(ids.isEmpty())remaining else move(remaining,Selection(clips=ids),-clip.frames,Ripple.OFF,locked).project
 }
 fun snap(p:MultitrackProject,s:Selection,desiredStart:Long,tolerance:Long,extraTargets:List<Long> = emptyList()):Long {
  require(desiredStart>=0 && tolerance>=0);val ids=selected(p,s);require(ids.isNotEmpty())
  val clips=p.tracks.flatMap{it.clips}
  val targets=(listOf(0L)+clips.filterNot{it.id in ids}.flatMap{listOf(it.position,it.position+it.frames)}+extraTargets.filter{it>=0}).distinct()
  return targets.filter{a->if(a>=desiredStart)a-desiredStart<=tolerance else desiredStart-a<=tolerance}.minWithOrNull(compareBy<Long>{a->if(a>=desiredStart)a-desiredStart else desiredStart-a}.thenBy{it}) ?: desiredStart
 }
}
