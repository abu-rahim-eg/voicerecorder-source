package com.fathi.voicerecorder

/** Timeline page lookup for a clip. */
internal object ProjectFramePosition {
 fun pageFor(project:MultitrackProject,clipId:String,pageSize:Int=25):Int {
  require(pageSize in 1..50)
  val ordered=project.tracks.flatMapIndexed{index,track->track.clips.map{index to it}}
   .sortedWith(compareBy<Pair<Int,MultitrackProject.Clip>>{it.second.position}.thenBy{it.first}.thenBy{it.second.id})
  val index=ordered.indexOfFirst{it.second.id==clipId};require(index>=0){"Unknown clip"}
  return index/pageSize
 }
}
