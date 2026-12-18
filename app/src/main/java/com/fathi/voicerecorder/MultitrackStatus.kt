package com.fathi.voicerecorder

/** Spoken status and mute/solo helpers. Project length is the end of the last clip; mute and solo never change it. */
internal object MultitrackStatus {
 fun clock(frames:Long,rate:Int):String{require(frames>=0 && rate>0);return SpokenTime.position(frames,rate)}
 fun percent(position:Long,project:MultitrackProject):Int{
  val d=project.durationFrames;if(d<=0)return 0
  return (position.coerceIn(0,d)*100/d).toInt()
 }
 private fun names(list:List<String>)=if(list.isEmpty())"none" else list.joinToString(", ")
 fun muteSolo(p:MultitrackProject):String{
  val muted=p.tracks.filter{it.muted}.map{it.name};val solo=p.tracks.filter{it.solo}.map{it.name}
  return "Muted: "+names(muted)+". Solo: "+names(solo)+"."
 }
 fun spoken(position:Long,p:MultitrackProject,playing:Boolean):String =
  (if(playing)"Playing" else "Stopped")+" at "+clock(position,p.rate)+", "+percent(position,p)+" percent of "+clock(p.durationFrames,p.rate)+". "+muteSolo(p)
 fun clockMs(frames:Long,rate:Int):String=SpokenTime.position(frames,rate)
 /** Spoken "where am I": cursor, the clip under it on each track, the selection, and the loop. Seconds and milliseconds only. */
 fun whereAmI(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long,loop:List<Long>):String{
  val out=mutableListOf("Cursor at "+clockMs(cursor,p.rate)+", "+percent(cursor,p)+" percent of "+clock(p.durationFrames,p.rate))
  for(t in p.tracks){
   val i=t.clips.indexOfFirst{cursor>=it.position && cursor<it.position+it.frames}
   if(i>=0){val c=t.clips[i];out+="Track "+t.name+": clip "+(i+1)+" of "+t.clips.size+", "+clockMs(cursor-c.position,p.rate)+" into it, "+clockMs(c.position+c.frames-cursor,p.rate)+" before its end"}
   else{val next=t.clips.filter{it.position>cursor}.minByOrNull{it.position};out+="Track "+t.name+": silence"+(if(next!=null)", next clip in "+clockMs(next.position-cursor,p.rate) else ", no more clips")}
  }
  val selClips=p.tracks.flatMap{t->t.clips.filter{t.id in s.tracks || it.id in s.clips}}
  out+=if(selClips.isEmpty())"Nothing selected" else {val a=selClips.minOf{it.position};val b=selClips.maxOf{it.position+it.frames};"Selection: "+selClips.size+(if(selClips.size==1)" clip" else " clips")+" from "+clockMs(a,p.rate)+" to "+clockMs(b,p.rate)}
  out+=if(loop.size==2)"Loop from "+clockMs(minOf(loop[0],loop[1]),p.rate)+" to "+clockMs(maxOf(loop[0],loop[1]),p.rate) else "No loop set"
  return out.joinToString(". ")+"."
 }
 fun unmuteAll(p:MultitrackProject)=p.copy(tracks=p.tracks.map{if(it.muted)it.copy(muted=false) else it})
 fun unsoloAll(p:MultitrackProject)=p.copy(tracks=p.tracks.map{if(it.solo)it.copy(solo=false) else it})

 data class FilterRef(val scope:String,val key:String,val itemId:String,val label:String)
 /** Every filter in the project, for picking one to bypass. Scope is track, clip or master. */
 fun filters(p:MultitrackProject):List<FilterRef>{
  val out=mutableListOf<FilterRef>()
  for(t in p.tracks){p.effects.tracks[t.id]?.items?.forEachIndexed{i,it->out+=FilterRef("track",t.id,it.id,"Track "+t.name+", "+(i+1)+": "+it.kind.name.lowercase().replace('_',' ')+(if(it.bypass)" (already bypassed)" else ""))}}
  for(t in p.tracks)for(c in t.clips){p.effects.clips[c.id]?.items?.forEachIndexed{i,it->out+=FilterRef("clip",c.id,it.id,"Clip "+SpokenRefs.clipOn(t,c.id)+" on "+t.name+", "+(i+1)+": "+it.kind.name.lowercase().replace('_',' ')+(if(it.bypass)" (already bypassed)" else ""))}}
  p.effects.master.items.forEachIndexed{i,it->out+=FilterRef("master","master",it.id,"Master, "+(i+1)+": "+it.kind.name.lowercase().replace('_',' ')+(if(it.bypass)" (already bypassed)" else ""))}
  return out
 }
 /** Same project with exactly one filter bypassed. The saved project is not touched; this copy is only for listening. */
 fun bypassOne(e:MultitrackEffects,ref:FilterRef):MultitrackEffects{
  fun f(c:OrderedAudioEffects)=c.copy(items=c.items.map{if(it.id==ref.itemId)it.copy(bypass=true) else it})
  return when(ref.scope){
   "track"->e.copy(tracks=e.tracks+(ref.key to f(requireNotNull(e.tracks[ref.key]){"Unknown track filter"})))
   "clip"->e.copy(clips=e.clips+(ref.key to f(requireNotNull(e.clips[ref.key]){"Unknown clip filter"})))
   "master"->e.copy(master=f(e.master))
   else->throw IllegalArgumentException("Unknown filter scope")
  }
 }
 /** Only this clip, on its own, with no mute or solo. Filters on the clip or its track are kept. */
 fun clipAlone(p:MultitrackProject,clipId:String):MultitrackProject{
  val track=requireNotNull(p.tracks.firstOrNull{t->t.clips.any{it.id==clipId}}){"Unknown clip"}
  return p.copy(tracks=listOf(track.copy(clips=track.clips.filter{it.id==clipId},muted=false,solo=false,sends=emptyList(),toMaster=true)),groups=emptyList(),duckRules=emptyList(),eq=p.eq.copy(clips=p.eq.clips.filterKeys{it==clipId},tracks=p.eq.tracks.filterKeys{it==track.id}),effects=MultitrackEffects(clips=p.effects.clips.filterKeys{it==clipId},tracks=p.effects.tracks.filterKeys{it==track.id}))
 }
}
