package com.fathi.voicerecorder

/** Bounce one clip to its own new file. The project and the original sources are never changed.
 * The bounce keeps the clip's gain, fades and filters and its track's gain, pan and filters.
 * It drops the master gain, the master filters, sends, ducking and groups. */
internal object ClipBounce {
 /** The one selected clip, or an error that says what to select. */
 fun pick(p:MultitrackProject,selection:MultitrackEdits.Selection):String {
  require(selection.clips.size==1){if(selection.clips.isEmpty())"Select one clip to bounce" else "Select only one clip to bounce"}
  val id=selection.clips.first()
  require(p.tracks.any{t->t.clips.any{it.id==id}}){"The selected clip is not in this project"}
  return id
 }
 /** A small project with just that clip at time zero. */
 fun solo(p:MultitrackProject,clipId:String):MultitrackProject {
  val track=requireNotNull(p.tracks.firstOrNull{t->t.clips.any{it.id==clipId}}){"Unknown clip"}
  val clip=track.clips.first{it.id==clipId}
  require(!clip.muted){"The clip is muted. Unmute it before bouncing"}
  val moved=clip.copy(position=0)
  val only=track.copy(clips=listOf(moved),muted=false,solo=false,sends=emptyList(),toMaster=true,quick=track.quick)
  val effects=MultitrackEffects(
   clips=p.effects.clips.filterKeys{it==clipId}.filterValues{it.items.isNotEmpty()},
   tracks=p.effects.tracks.filterKeys{it==track.id}.filterValues{it.items.isNotEmpty()})
  return MultitrackProject(name=p.name,rate=p.rate,sources=p.sources.filter{it.id==clip.sourceId},tracks=listOf(only),effects=effects,autoFadeInMs=0,autoFadeOutMs=0)
 }
 /** A safe file name: letters, digits, dash and underscore only. */
 fun fileName(p:MultitrackProject,clipId:String,stamp:Long):String {
  val track=p.tracks.first{t->t.clips.any{it.id==clipId}}
  val n=track.clips.indexOfFirst{it.id==clipId}+1
  val base=track.name.map{if(it.isLetterOrDigit()&&it.code<128)it else '_'}.joinToString("").trim('_').ifEmpty{"Track"}.take(40)
  return "Clip_"+base+"_"+n+"_"+stamp+".wav"
 }
 fun describe(p:MultitrackProject,clipId:String):String {
  val track=p.tracks.first{t->t.clips.any{it.id==clipId}}
  val clip=track.clips.first{it.id==clipId}
  return "clip "+(track.clips.indexOfFirst{it.id==clipId}+1)+" on track "+track.name+", "+MultitrackStatus.clockMs(clip.frames,p.rate)+" long"
 }
}
