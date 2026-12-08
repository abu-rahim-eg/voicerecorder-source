package com.fathi.voicerecorder

/** Text-first timeline; exact times remain available without waveform vision or rounded timing. */
internal object MultitrackTimeline {
 data class Page(val title:String,val rows:List<String>,val page:Int,val pages:Int)
 fun time(frame:Long,rate:Int):String {
  require(frame>=0 && rate in 8000..192000)
  return "${frame/rate} seconds and ${(frame%rate)*1000/rate} milliseconds"
 }
 fun page(project:MultitrackProject,index:Int,pageSize:Int=25):Page {
  require(pageSize in 1..50)
  val clips=project.tracks.flatMapIndexed{trackIndex,track->track.clips.map{Triple(trackIndex,track,it)}}
   .sortedWith(compareBy<Triple<Int,MultitrackProject.Track,MultitrackProject.Clip>>{it.third.position}.thenBy{it.first}.thenBy{it.third.id})
  val pages=maxOf(1,(clips.size+pageSize-1)/pageSize);require(index in 0 until pages)
  val audible=project.audibleTrackIds()
  val rows=clips.drop(index*pageSize).take(pageSize).mapIndexed{offset,(trackIndex,track,clip)->
   val source=project.sources.single{it.id==clip.sourceId}
   val preceding=track.clips.filter{it.position<clip.position}.maxOfOrNull{it.position+it.frames} ?: 0L
   val sameStart=track.clips.any{it.id!=clip.id && it.position==clip.position}
   // Union of actual intersections, not the distance to the latest earlier end.
   val intersections=track.clips.filter{it.id!=clip.id && it.position<=clip.position}.mapNotNull{other->
    val from=maxOf(clip.position,other.position);val until=minOf(clip.position+clip.frames,other.position+other.frames)
    if(from<until)from to until else null
   }.sortedBy{it.first}
   var covered=0L;var unionStart=0L;var unionEnd=0L
   for((from,until) in intersections){if(from>unionEnd){covered+=unionEnd-unionStart;unionStart=from;unionEnd=until}else unionEnd=maxOf(unionEnd,until)}
   covered+=unionEnd-unionStart
   val overlap=if(covered>0)"Overlaps earlier audio on this track by "+time(covered,project.rate)+"." else ""
   val gap=if(preceding<clip.position)"Gap before this clip on this track: "+time(clip.position-preceding,project.rate)+"." else "No preceding gap on this track."
   val relation=if(sameStart)"Overlaps another clip with the same start on this track. $overlap $gap" else "$overlap $gap"
   val heard=if(track.id !in audible || clip.muted)"Silent under current mute and solo decisions" else "Audible under current mute and solo decisions"
   fun eqLabel(snapshot:EqSnapshot?)=when{snapshot==null->"not assigned";snapshot.bypass->"bypassed";else->"active"}
   val eq="EQ routes: clip ${eqLabel(project.eq.clips[clip.id])}, track ${eqLabel(project.eq.tracks[track.id])}, master ${eqLabel(project.eq.master)}."
   "Clip ${index*pageSize+offset+1} of ${clips.size}, ${clip.id}. Track ${trackIndex+1}, ${track.name}. "+
    "Starts at ${time(clip.position,project.rate)}. Ends at ${time(clip.position+clip.frames,project.rate)}, end excluded. "+
    "Duration ${time(clip.frames,project.rate)}. Source ${source.id}, offset ${time(clip.sourceStart,project.rate)}. "+
    "$heard. $eq Track gain ${track.gainDb} dB. Clip gain ${clip.gainDb} dB. Balance ${BalanceAudio.describe(Math.round(track.pan*100).toInt())}. $relation"
  }
  return Page("${project.name}. "+counted(project.tracks.size,"track")+", "+clipCount(clips.size)+". Sample rate ${project.rate} Hz. Timeline duration ${time(project.durationFrames,project.rate)}. Ordered by project start, then track. Times are shown to the millisecond.",rows,index,pages)
 }
}
