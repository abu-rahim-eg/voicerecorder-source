package com.fathi.voicerecorder

import java.util.Locale

/** Idea 28: loop one clip in the live player while its panel values are edited. Pure rules, no audio.
 * The loop is the clip's own slot on the timeline. The slot length does not change with speed. */
internal object ClipLoop {
 const val MIN_MS=100L
 data class Range(val start:Long,val end:Long)
 /** The clip to loop: the one open in the panel, else the only selected clip. Null when unclear. */
 fun target(panelClip:String?,selection:MultitrackEdits.Selection):String? =
  panelClip ?: selection.clips.singleOrNull()
 fun range(p:MultitrackProject,clipId:String):Range {
  val (_,c)=ClipMoves.find(p,clipId)
  require(c.frames*1000/p.rate>=MIN_MS){"The clip is shorter than 100 milliseconds, too short to loop"}
  return Range(c.position,c.position+c.frames)
 }
 /** Same clip after an edit: null when it was removed, so the caller turns the loop off. */
 fun rangeOrNull(p:MultitrackProject,clipId:String):Range? = try{range(p,clipId)}catch(e:Exception){null}
 fun spokenOn(p:MultitrackProject,clipId:String,r:Range):String =
  "Looping clip "+clipId+", "+sec(r.start,p.rate)+" to "+sec(r.end,p.rate)+" seconds. Edit values and listen. Turn it off with Loop the clip while editing."
 fun spokenOff():String="Clip loop off. The earlier loop range is back"
 private fun sec(f:Long,rate:Int)=String.format(Locale.US,"%.3f",f/rate.toDouble())
}
