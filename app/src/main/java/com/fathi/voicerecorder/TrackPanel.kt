package com.fathi.voicerecorder

import java.util.Locale

/** Pure helpers for the track panel: spoken summary, duplicate, copy and paste of track settings, track alone. */
internal object TrackPanel {
 /** Settings that copy and paste between tracks. Clips and sends are never copied this way. */
 data class Settings(val gainDb:Double,val pan:Double,val muted:Boolean,val solo:Boolean,val eq:EqSnapshot?,val filters:OrderedAudioEffects?)
 private fun sec(f:Long,r:Int)=String.format(Locale.US,"%.3f",f/r.toDouble())
 fun panText(pan:Double):String{val v=Math.round(pan*100).toInt();return if(v==0)"center" else if(v<0)"left "+(-v)+" percent" else "right "+v+" percent"}
 fun find(p:MultitrackProject,id:String):MultitrackProject.Track=requireNotNull(p.tracks.firstOrNull{it.id==id}){"Unknown track"}
 /** Every detail of the track, one per line. */
 fun details(p:MultitrackProject,id:String,locked:Boolean):List<String>{
  val t=find(p,id);val i=p.tracks.indexOf(t)
  val end=t.clips.maxOfOrNull{it.position+it.frames} ?: 0L
  val group=p.groups.filter{id in it.trackIds}.joinToString(", "){it.name}
  val duckTrig=p.duckRules.count{id in it.triggers};val duckTarget=p.duckRules.count{r->r.targets.any{it.trackId==id}}
  val filters=p.effects.tracks[id]?.items?.size ?: 0
  return listOf(
   "Track "+(i+1)+" of "+p.tracks.size+": "+t.name,
   "Volume: "+String.format(Locale.US,"%.1f",t.gainDb)+" dB",
   "Pan: "+panText(t.pan),
   "Mute: "+(if(t.muted)"on" else "off"),
   "Solo: "+(if(t.solo)"on" else "off"),
   "Movement lock: "+(if(locked)"on" else "off"),
   "Ripple: "+TrackRipple.label(t)+" (project setting: "+TrackRipple.projectLabel(p.ripple)+")",
   "Clips: "+t.clips.size,
   "Track length: "+sec(end,p.rate)+" seconds",
   "Filters on this track: "+filters,
   "Track EQ: "+(if(p.eq.tracks[id]!=null)"set" else "not set"),
   "Sends: "+t.sends.size+(if(t.toMaster)", goes to master" else ", does not go to master"),
   "Group: "+(if(group.isEmpty())"none" else group),
   "Ducking: trigger in "+counted(duckTrig,"rule")+", ducked by "+counted(duckTarget,"rule"))
 }
 fun summary(p:MultitrackProject,id:String,locked:Boolean)=details(p,id,locked).joinToString(". ")
 fun settingsOf(p:MultitrackProject,id:String):Settings{val t=find(p,id);return Settings(t.gainDb,t.pan,t.muted,t.solo,p.eq.tracks[id],p.effects.tracks[id])}
 /** Paste settings onto other tracks. Clips, sends and names stay. */
 fun paste(p:MultitrackProject,s:Settings,targets:Collection<String>):MultitrackProject{
  require(targets.isNotEmpty()){"Select the tracks to paste onto"}
  targets.forEach{find(p,it)}
  val ids=targets.toSet()
  return p.copy(tracks=p.tracks.map{if(it.id in ids)it.copy(gainDb=s.gainDb,pan=s.pan,muted=s.muted,solo=s.solo) else it},
   eq=p.eq.copy(tracks=p.eq.tracks.filterKeys{it !in ids}+(if(s.eq==null)emptyMap() else ids.associateWith{s.eq})),
   effects=p.effects.copy(tracks=p.effects.tracks.filterKeys{it !in ids}+(if(s.filters==null)emptyMap() else ids.associateWith{s.filters})))
 }
 /** Copy of the track with its clips, EQ, filters, sends, volume, pan, mute and solo, placed right after it. */
 fun duplicate(p:MultitrackProject,id:String,newTrackId:String,newClipId:()->String):MultitrackProject{
  val t=find(p,id)
  require(p.tracks.size<256 && p.tracks.sumOf{it.clips.size}+t.clips.size<=10000){"Too many tracks or clips"}
  val map=t.clips.associate{it.id to newClipId()}
  val copy=t.copy(id=newTrackId,name=(t.name+" copy").take(1000),clips=t.clips.map{it.copy(id=map.getValue(it.id))})
  val i=p.tracks.indexOf(t)
  val tracks=p.tracks.toMutableList();tracks.add(i+1,copy)
  val eqClips=map.mapNotNull{(o,n)->p.eq.clips[o]?.let{n to it}}.toMap()
  val fxClips=map.mapNotNull{(o,n)->p.effects.clips[o]?.let{n to it}}.toMap()
  return p.copy(tracks=tracks,
   eq=p.eq.copy(clips=p.eq.clips+eqClips,tracks=p.eq.tracks+(p.eq.tracks[id]?.let{listOf(newTrackId to it)} ?: emptyList())),
   effects=p.effects.copy(clips=p.effects.clips+fxClips,tracks=p.effects.tracks+(p.effects.tracks[id]?.let{listOf(newTrackId to it)} ?: emptyList())))
 }
 /** Only this track, audible, filters kept, for a render to listen to. */
 fun alone(p:MultitrackProject,id:String):MultitrackProject{
  val t=find(p,id);val clipIds=t.clips.map{it.id}.toSet()
  return p.copy(tracks=listOf(t.copy(muted=false,solo=false,sends=emptyList(),toMaster=true)),groups=emptyList(),duckRules=emptyList(),
   eq=p.eq.copy(clips=p.eq.clips.filterKeys{it in clipIds},tracks=p.eq.tracks.filterKeys{it==id}),
   effects=MultitrackEffects(clips=p.effects.clips.filterKeys{it in clipIds},tracks=p.effects.tracks.filterKeys{it==id}))
 }
 fun setGain(p:MultitrackProject,id:String,db:Double):MultitrackProject{require(db.isFinite() && db in -60.0..12.0){"Volume must be between minus 60 and 12 dB"};return edit(p,id){it.copy(gainDb=db)}}
 fun setPan(p:MultitrackProject,id:String,percent:Double):MultitrackProject{require(percent.isFinite() && percent in -100.0..100.0){"Pan must be between minus 100 and 100"};return edit(p,id){it.copy(pan=percent/100.0)}}
 fun edit(p:MultitrackProject,id:String,f:(MultitrackProject.Track)->MultitrackProject.Track):MultitrackProject{find(p,id);return p.copy(tracks=p.tracks.map{if(it.id==id)f(it) else it})}
}
