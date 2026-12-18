package com.fathi.voicerecorder

import java.util.Locale

/** Edit clip edges: the part of one clip that is kept, as a start offset and an end offset inside the clip (frames).
 * Start, end, percent trimmed from the start and percent trimmed from the end are always the same decision seen four ways.
 * Percent is of the clip's current length. Pure logic, no audio is changed until the project's trim is applied. */
internal data class ClipEdges(val length:Long,val rate:Int,val start:Long=0,val end:Long=length) {
 init {
  require(length>0 && rate>0){"A clip needs a positive length and rate, and this one has length "+length+" and rate "+rate}
  require(start>=0){"The kept part cannot start before the beginning of the clip"}
  require(end>start){"The kept part must end after it starts"}
  require(end<=length){"The kept part cannot end after the clip, which is "+spoken(length)+" long"}
 }
 val kept:Long get()=end-start
 val startPercent:Double get()=start*100.0/length
 val endPercent:Double get()=(length-end)*100.0/length
 fun withStart(frames:Long):ClipEdges{require(frames in 0 until end){"Start must be from nothing up to just before the end, which is ${spoken(end-1)}"};return copy(start=frames)}
 fun withEnd(frames:Long):ClipEdges{require(frames in start+1..length){"End must be after the start (${spoken(start+1)}) and at most ${spoken(length)}"};return copy(end=frames)}
 fun withStartPercent(p:Double):ClipEdges{
  require(p.isFinite() && p>=0.0){"Percent must be zero or more"}
  val f=Math.round(length*p/100.0);require(f<end){"Start percent is too large: start and end would cross. At most ${String.format(Locale.US,"%.2f",(end-1)*100.0/length)} percent now"}
  return copy(start=f)
 }
 fun withEndPercent(p:Double):ClipEdges{
  require(p.isFinite() && p>=0.0){"Percent must be zero or more"}
  val f=length-Math.round(length*p/100.0);require(f>start){"End percent is too large: start and end would cross. At most ${String.format(Locale.US,"%.2f",(length-start-1)*100.0/length)} percent now"}
  return copy(end=f)
 }
 /** Plus and minus buttons: clamp at the limits instead of refusing. */
 fun stepStart(delta:Long):ClipEdges=copy(start=(start+delta).coerceIn(0,end-1))
 fun stepEnd(delta:Long):ClipEdges=copy(end=(end+delta).coerceIn(start+1,length))
 /** A time in the same four places every other window speaks: hours, minutes, seconds and hundredths. */
 fun spoken(frames:Long):String=SpokenTime.position(frames,rate)
 fun describe():String="Start ${spoken(start)}, ${String.format(Locale.US,"%.2f",startPercent)} percent trimmed from the start. End ${spoken(end)}, ${String.format(Locale.US,"%.2f",endPercent)} percent trimmed from the end. Kept ${spoken(kept)} of ${spoken(length)}."
 val changed:Boolean get()=start!=0L || end!=length

 companion object {
  fun of(p:MultitrackProject,clipId:String):ClipEdges{
   val clip=requireNotNull(p.tracks.flatMap{it.clips}.firstOrNull{it.id==clipId}){"Unknown clip"}
   return ClipEdges(clip.frames,p.rate)
  }
  /** Keep timeline position of the kept part, like the existing trim. Refused when the clip has fades. */
  fun apply(p:MultitrackProject,clipId:String,e:ClipEdges):MultitrackProject{
   require(e.length==of(p,clipId).length){"The clip changed; reopen the editor"}
   return if(e.changed)p.trim(clipId,e.start,e.end) else p
  }
  /** A project holding only the kept part, cut to its first or last [seconds], ready for the existing clip-alone render. */
  fun previewProject(p:MultitrackProject,clipId:String,e:ClipEdges,fromStart:Boolean,seconds:Int=3):MultitrackProject{
   val trimmed=apply(p,clipId,e);val clip=trimmed.tracks.flatMap{it.clips}.first{it.id==clipId}
   val window=minOf(clip.frames,seconds.toLong()*p.rate)
   val cut=if(fromStart)trimmed.trim(clipId,0,window) else trimmed.trim(clipId,clip.frames-window,clip.frames)
   return MultitrackStatus.clipAlone(cut,clipId)
  }
  fun wholePreviewProject(p:MultitrackProject,clipId:String,e:ClipEdges):MultitrackProject=MultitrackStatus.clipAlone(apply(p,clipId,e),clipId)
 }
}
