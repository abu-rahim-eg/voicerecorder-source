package com.fathi.voicerecorder

/** Immutable edit decisions only. No copying, moving, decoding, playback or source mutation.
 * Frame positions use the project rate. A different-rate source needs an explicit future adapter. */
internal data class MultitrackProject(
 val name:String,val rate:Int,val sources:List<Source>,val tracks:List<Track>,val masterGainDb:Double=0.0,val eq:MultitrackEq=MultitrackEq(),val effects:MultitrackEffects=MultitrackEffects(),val ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL,val groups:List<TrackGroup> = emptyList(),val duckRules:List<DuckRule> = emptyList(),val duckCombine:DuckCombine=DuckCombine.MULTIPLY,val autoFadeInMs:Int=0,val autoFadeOutMs:Int=0,
 /** The start and the end of the mix he set in the multitrack bar, saved with the project. Zero and zero means the whole project. */
 val mixStartFrame:Long=0L,val mixEndFrame:Long=0L
) {
 data class ContentIdentity(val bytes:Long,val sha256:String) {
  init {require(bytes>0 && sha256.matches(Regex("[0-9a-f]{64}")))}
 }
 data class Source(val id:String,val reference:String,val frames:Long,val rate:Int,val channels:Int,val identity:ContentIdentity?=null)
 data class Clip(val id:String,val sourceId:String,val sourceStart:Long,val frames:Long,val position:Long,
                 val gainDb:Double=0.0,val muted:Boolean=false,val fadeInFrames:Long=0,val fadeOutFrames:Long=0,val fadeCurve:ClipFades.Curve=ClipFades.Curve.LINEAR)
 data class Track(val id:String,val name:String,val clips:List<Clip>,val gainDb:Double=0.0,
                  val pan:Double=0.0,val muted:Boolean=false,val solo:Boolean=false,val quick:List<OrderedAudioEffects.Kind>?=null,
                  val sends:List<TrackSends.Send> = emptyList(),val toMaster:Boolean=true,
                  /** null follows the project ripple setting. true: this track always shifts with a ripple edit. false: it never does. */
                  val ripple:Boolean?=null)
 init {validate()}
 private fun label(value:String) {require(value.isNotBlank() && value.length<=1024 && value.none{it.code<32})}
 private fun id(value:String) {require(value.matches(Regex("[A-Za-z0-9_-]{1,128}")))}
 private fun gain(value:Double) {require(value.isFinite() && value in -120.0..30.0)}
 fun validate() {
  label(name);require(rate in 8000..192000);gain(masterGainDb)
  require(sources.size<=10000 && tracks.size<=256 && tracks.sumOf{it.clips.size.toLong()}<=10000)
  require(sources.map{it.id}.distinct().size==sources.size && tracks.map{it.id}.distinct().size==tracks.size)
  val sourceMap=sources.associateBy{it.id};val clips=mutableSetOf<String>()
  for(source in sources) {
   id(source.id);require(source.reference.length in 1..8192 && source.reference.none{it.code<32})
   require(source.reference.startsWith('/') || source.reference.startsWith("content://"))
   require(source.frames>0 && source.rate==rate && source.channels in 1..2)
  }
  for(track in tracks) {
   id(track.id);label(track.name);gain(track.gainDb);require(track.pan.isFinite() && track.pan in -1.0..1.0);track.quick?.let{QuickFilters.validate(it)}
   for(clip in track.clips) {
    id(clip.id);require(clips.add(clip.id));gain(clip.gainDb)
    val source=requireNotNull(sourceMap[clip.sourceId]) {"Clip source missing; relink explicitly"}
    require(clip.sourceStart in 0 until source.frames && clip.frames>0 && clip.frames<=source.frames-clip.sourceStart)
    require(clip.fadeInFrames in 0..clip.frames && clip.fadeOutFrames in 0..clip.frames && clip.fadeInFrames<=clip.frames-clip.fadeOutFrames){"Fade lengths must fit clip without overlapping each other"}
    require(clip.position>=0 && clip.position<=Long.MAX_VALUE-clip.frames)
   }
  }
  eq.validate(this);effects.validate(this);TrackGroups.validateAll(this,groups);DuckRules.validateAll(this,duckRules);require(autoFadeInMs in 0..30000 && autoFadeOutMs in 0..30000){"An auto fade runs from nothing up to thirty seconds"};TrackSends.validateAll(this)
  // The start and the end of the mix: nothing stored means the whole project, and a stored pair must fit inside it.
  require(mixStartFrame>=0L && mixEndFrame>=0L) {"The start and the end of the mix cannot be negative"}
  if(mixStartFrame!=0L || mixEndFrame!=0L) require(mixStartFrame<mixEndFrame && mixEndFrame<=durationFrames) {"The start and the end of the mix must sit inside the project, with the start before the end"}
 }
 val durationFrames:Long get()=tracks.flatMap{it.clips}.maxOfOrNull{it.position+it.frames} ?: 0L
 /** The region the mix covers: the start and the end he set, or the whole project when none is stored. */
 val mixPair:Pair<Long,Long> get() {
  val total=durationFrames
  if(total<=0L || mixEndFrame<=mixStartFrame || mixEndFrame>total) return 0L to total
  return mixStartFrame to mixEndFrame
 }
 /** Solo never overrides explicit mute. A future renderer must also honor clip mute. */
 fun audibleTrackIds():Set<String> {val soloed=tracks.any{it.solo};return tracks.filter{!it.muted && (!soloed || it.solo)}.map{it.id}.toSet()}
 private fun editClip(clipId:String,change:(Clip)->List<Clip>):MultitrackProject {
  require(tracks.any{track->track.clips.any{it.id==clipId}}) {"Unknown clip"}
  return copy(tracks=tracks.map{track->track.copy(clips=track.clips.flatMap{if(it.id==clipId)change(it)else listOf(it)})})
 }
 fun move(clipId:String,position:Long)=editClip(clipId){listOf(it.copy(position=position))}
 /** Keep offsets [from,until) from the old clip, preserving their existing timeline position. */
 fun trim(clipId:String,from:Long,until:Long)=editClip(clipId){clip->
  require(clip.fadeInFrames==0L && clip.fadeOutFrames==0L){"Clear clip fades before trimming; no hidden envelope reshaping"}
  require(from>=0 && until>from && until<=clip.frames)
  listOf(clip.copy(sourceStart=clip.sourceStart+from,frames=until-from,position=clip.position+from))
 }
 fun split(clipId:String,offset:Long,rightId:String):MultitrackProject {
  val result=editClip(clipId){clip->
   require(clip.fadeInFrames==0L && clip.fadeOutFrames==0L){"Clear clip fades before splitting; no hidden envelope reshaping"}
   require(offset>0 && offset<clip.frames)
   listOf(clip.copy(frames=offset),clip.copy(id=rightId,sourceStart=clip.sourceStart+offset,frames=clip.frames-offset,position=clip.position+offset))
  }
  val settings=eq.clips[clipId];val filters=effects.clips[clipId]
  return result.copy(eq=if(settings==null)eq else eq.copy(clips=eq.clips+(rightId to settings)),effects=if(filters==null)effects else effects.copy(clips=effects.clips+(rightId to filters)))
 }
 /** Remove decisions and orphan routes/references only. Never deletes audio or permissions. */
 private fun without(remaining:List<Track>):MultitrackProject {
  val clipIds=remaining.flatMap{it.clips}.map{it.id}.toSet()
  val trackIds=remaining.map{it.id}.toSet()
  val sourceIds=remaining.flatMap{it.clips}.map{it.sourceId}.toSet()
  return copy(tracks=remaining.map{t->if(t.sends.any{it.targetId !in trackIds})t.copy(sends=t.sends.filter{it.targetId in trackIds}) else t},sources=sources.filter{it.id in sourceIds},
   eq=eq.copy(clips=eq.clips.filterKeys{it in clipIds},tracks=eq.tracks.filterKeys{it in trackIds}),
   effects=effects.copy(clips=effects.clips.filterKeys{it in clipIds},tracks=effects.tracks.filterKeys{it in trackIds}),
   groups=groups.map{g->g.copy(trackIds=g.trackIds.filter{it in trackIds})}.filter{it.trackIds.isNotEmpty()},
   duckRules=duckRules.map{r->r.copy(triggers=r.triggers.filter{it in trackIds},targets=r.targets.filter{it.trackId in trackIds})}.filter{it.triggers.isNotEmpty() && it.targets.isNotEmpty()})
 }
 fun removeClip(clipId:String):MultitrackProject {
  require(tracks.any{t->t.clips.any{it.id==clipId}}) {"Unknown clip"}
  return without(tracks.map{it.copy(clips=it.clips.filterNot{clip->clip.id==clipId})})
 }
 fun removeTrack(trackId:String):MultitrackProject {
  require(tracks.any{it.id==trackId}) {"Unknown track"}
  return without(tracks.filterNot{it.id==trackId})
 }
 fun transfer(clipId:String,targetTrackId:String,position:Long):MultitrackProject {
  require(tracks.any{it.id==targetTrackId}) {"Unknown target track"}
  val clip=tracks.flatMap{it.clips}.single{it.id==clipId}.copy(position=position)
  return copy(tracks=tracks.map{track->track.copy(clips=track.clips.filterNot{it.id==clipId}+if(track.id==targetTrackId)listOf(clip)else emptyList())})
 }
}
