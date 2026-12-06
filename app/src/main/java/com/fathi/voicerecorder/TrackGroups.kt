package com.fathi.voicerecorder

/** A named set of tracks. Group commands act on every member at once. Groups are project decisions, no audio. */
internal data class TrackGroup(val id:String,val name:String,val trackIds:List<String>)

internal object TrackGroups {
 const val MAX_GROUPS=64
 fun validateAll(p:MultitrackProject,groups:List<TrackGroup>){
  require(groups.size<=MAX_GROUPS){"Too many groups"}
  require(groups.map{it.id}.distinct().size==groups.size){"Duplicate group id"}
  val tracks=p.tracks.map{it.id}.toSet()
  for(g in groups){
   require(g.id.matches(Regex("[A-Za-z0-9_-]{1,128}"))){"Bad group id"}
   require(g.name.isNotBlank() && g.name.length<=100 && g.name.none{it.code<32}){"Group name is not valid"}
   require(g.trackIds.isNotEmpty() && g.trackIds.distinct().size==g.trackIds.size && g.trackIds.all{it in tracks}){"Group tracks are not valid"}
  }
 }
 private fun find(p:MultitrackProject,id:String)=requireNotNull(p.groups.firstOrNull{it.id==id}){"Unknown group"}
 fun create(p:MultitrackProject,name:String,trackIds:Collection<String>,newId:String):MultitrackProject{
  val ordered=p.tracks.map{it.id}.filter{it in trackIds}
  require(ordered.isNotEmpty()){"Select at least one track first"}
  require(p.groups.none{it.name.equals(name.trim(),true)}){"A group with that name exists"}
  return p.copy(groups=p.groups+TrackGroup(newId,name.trim(),ordered))
 }
 fun delete(p:MultitrackProject,id:String):MultitrackProject{find(p,id);return p.copy(groups=p.groups.filterNot{it.id==id})}
 fun rename(p:MultitrackProject,id:String,name:String):MultitrackProject{
  find(p,id);require(p.groups.none{it.id!=id && it.name.equals(name.trim(),true)}){"A group with that name exists"}
  return p.copy(groups=p.groups.map{if(it.id==id)it.copy(name=name.trim()) else it})
 }
 fun addTracks(p:MultitrackProject,id:String,trackIds:Collection<String>):MultitrackProject{
  val g=find(p,id);val merged=p.tracks.map{it.id}.filter{it in g.trackIds || it in trackIds}
  return p.copy(groups=p.groups.map{if(it.id==id)it.copy(trackIds=merged) else it})
 }
 /** Removing the last member deletes the group. */
 fun removeTracks(p:MultitrackProject,id:String,trackIds:Collection<String>):MultitrackProject{
  val g=find(p,id);val left=g.trackIds.filter{it !in trackIds}
  return if(left.isEmpty())delete(p,id) else p.copy(groups=p.groups.map{if(it.id==id)it.copy(trackIds=left) else it})
 }
 fun select(p:MultitrackProject,id:String)=MultitrackEdits.Selection(tracks=find(p,id).trackIds.toSet())
 private fun each(p:MultitrackProject,id:String,change:(MultitrackProject.Track)->MultitrackProject.Track):MultitrackProject{
  val ids=find(p,id).trackIds.toSet();return p.copy(tracks=p.tracks.map{if(it.id in ids)change(it) else it})
 }
 fun setMute(p:MultitrackProject,id:String,muted:Boolean)=each(p,id){it.copy(muted=muted)}
 fun setSolo(p:MultitrackProject,id:String,solo:Boolean)=each(p,id){it.copy(solo=solo)}
 /** Every member's gain moves by the same dB, each kept inside -120..30. Relative balance is kept unless a track hits a limit. */
 fun nudgeGain(p:MultitrackProject,id:String,deltaDb:Double):MultitrackProject{
  require(deltaDb.isFinite() && deltaDb in -60.0..60.0){"Gain change is out of range"}
  return each(p,id){it.copy(gainDb=(it.gainDb+deltaDb).coerceIn(-120.0,30.0))}
 }
 fun describe(p:MultitrackProject):String =
  if(p.groups.isEmpty())"No track groups." else p.groups.joinToString(". "){g->g.name+": "+g.trackIds.joinToString(", "){id->p.tracks.firstOrNull{it.id==id}?.name ?: id}}
}
