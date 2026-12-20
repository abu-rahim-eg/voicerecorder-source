package com.fathi.voicerecorder

/** Moves for the clip panel. Pure helpers: how far, and where. The actual move still goes through the existing movement code
 * (locks, ripple, snap, undo). */
internal object ClipMoves {
 fun find(p:MultitrackProject,clipId:String):Pair<MultitrackProject.Track,MultitrackProject.Clip>{
  val t=requireNotNull(p.tracks.firstOrNull{tr->tr.clips.any{it.id==clipId}}){"Unknown clip"}
  return t to t.clips.first{it.id==clipId}
 }
 /** The sentence for a mute toggle, from the state the clip is in after it. Muting a clip and being told "unmuted" is
  * worse than silence: he cannot trust the state he cannot see. */
 fun muteLine(name:String,mutedNow:Boolean)=name+(if(mutedNow)" muted" else " unmuted")

 /** Amount to move, in frames. Percent is of this clip's current length. */
 fun amountFrames(text:String,percentMode:Boolean,clipFrames:Long,rate:Int):Long{
  val f=if(percentMode){
   val v=requireNotNull(text.trim().removeSuffix("%").trim().toDoubleOrNull()){"Type a percent, for example 25"}
   require(v.isFinite() && v>0.0 && v<=1000.0){"Percent must be above 0 and at most 1000"}
   Math.round(clipFrames*v/100.0)
  } else TypedTimes.parseFrames(text,rate)
  require(f>0){"The amount is too small to move anything"}
  return f
 }
 /** Frame where the clip would touch the end of the previous clip on its track, or zero when it is the first. */
 fun afterPreviousStart(p:MultitrackProject,clipId:String):Long{
  val (t,c)=find(p,clipId)
  return t.clips.filter{it.id!=clipId && it.position<c.position}.maxOfOrNull{it.position+it.frames} ?: 0L
 }
 fun describe(p:MultitrackProject,clipId:String):String{
  val (t,c)=find(p,clipId)
  fun s(f:Long)=SpokenTime.position(f,p.rate)
  val src=p.sources.firstOrNull{it.id==c.sourceId}
  val used=if(src==null)"" else ", uses "+Math.round(c.frames*100.0/src.frames)+" percent of its source"
  return "Clip "+SpokenRefs.clip(p,clipId)+" on "+t.name+", start "+s(c.position)+", length "+s(c.frames)+", end "+s(c.position+c.frames)+used+if(c.muted)", muted" else ""
 }
 fun describeMove(delta:Long,newStart:Long,rate:Int):String=
  (if(delta<0)"Earlier by " else "Later by ")+SpokenTime.position(Math.abs(delta),rate)+". Start "+SpokenTime.position(newStart,rate)

 private fun sec(f:Long,r:Int)=SpokenTime.position(f,r)
 /** One line about a track: name, volume, pan, mute, solo. */
 fun trackLine(t:MultitrackProject.Track):String{
  val pan=Math.round(t.pan*100).toInt()
  val panText=if(pan==0)"pan center" else if(pan<0)"pan left "+(-pan)+" percent" else "pan right "+pan+" percent"
  return "Track "+t.name+", volume "+SpokenLevel.db(t.gainDb,"decibels")+", "+panText+", "+(if(t.muted)"muted" else "not muted")+", "+(if(t.solo)"solo on" else "solo off")
 }
 /** Track that next and previous start from: the single selected track, else the track of a single selected clip, else none. */
 fun currentTrackIndex(p:MultitrackProject,sel:MultitrackEdits.Selection):Int{
  val id=sel.tracks.singleOrNull() ?: sel.clips.singleOrNull()?.let{c->p.tracks.firstOrNull{t->t.clips.any{it.id==c}}?.id}
  return p.tracks.indexOfFirst{it.id==id}
 }
 /** Track to go to, or null at the end. */
 fun neighborTrack(p:MultitrackProject,sel:MultitrackEdits.Selection,dir:Int):MultitrackProject.Track?{
  if(p.tracks.isEmpty())return null
  val i=currentTrackIndex(p,sel)
  val j=if(i<0)(if(dir>0)0 else p.tracks.size-1) else i+dir
  return p.tracks.getOrNull(j)
 }
 /** Start of the nearest selected-track clip after the cursor, or null. Clips of this track that are selected decide visibility at the call site. */
 fun nextClipStart(t:MultitrackProject.Track,cursor:Long):Long?=t.clips.map{it.position}.filter{it>cursor}.minOrNull()
 fun prevClipStart(t:MultitrackProject.Track,cursor:Long):Long?=t.clips.map{it.position}.filter{it<cursor}.maxOrNull()
 /** Region edges after moving each edge by a signed amount. Fails when the result is empty or outside the project. */
 fun adjustRegion(start:Long,end:Long,ds:Long,de:Long,length:Long):Pair<Long,Long>{
  val a=start+ds;val b=end+de
  require(a>=0 && b<=length){"That would go outside the project"}
  require(b>a){"The selection would be empty"}
  return a to b
 }
 /** Every property of a clip, one per line, for the properties list. */
 fun properties(p:MultitrackProject,clipId:String):List<String>{
  val (t,c)=find(p,clipId);val r=p.rate
  val src=p.sources.firstOrNull{it.id==c.sourceId}
  val l=ArrayList<String>()
  l+="Track: "+t.name
  l+="Start: "+sec(c.position,r)
  l+="Length: "+sec(c.frames,r)
  l+="End: "+sec(c.position+c.frames,r)
  l+="Source: "+(src?.reference ?: c.sourceId)
  l+="Source offset: "+sec(c.sourceStart,r)
  if(src!=null)l+="Uses "+Math.round(c.frames*100.0/src.frames)+" percent of the source"
  l+="Gain: "+SpokenLevel.db(c.gainDb,"decibels")
  l+="Muted: "+(if(c.muted)"yes" else "no")
  l+="Fade in: "+sec(c.fadeInFrames,r)
  l+="Fade out: "+sec(c.fadeOutFrames,r)
  l+="Fade curve: "+ClipFades.spoken(c.fadeCurve)
  l+="Track gain: "+SpokenLevel.db(t.gainDb,"decibels")
  val pan=Math.round(t.pan*100).toInt()
  l+="Track pan: "+(if(pan==0)"center" else if(pan<0)"left "+(-pan)+" percent" else "right "+pan+" percent")
  return l
 }
 /** Delta that puts the clip END on the cursor. */
 fun endAtCursorDelta(c:MultitrackProject.Clip,cursor:Long)=cursor-(c.position+c.frames)
 /** Delta that puts the clip end at the end of the project. */
 fun toProjectEndDelta(p:MultitrackProject,c:MultitrackProject.Clip)=p.durationFrames-(c.position+c.frames)
 /** Delta that makes the clip end touch the start of the next clip on its track, or null when there is none. */
 fun beforeNextDelta(p:MultitrackProject,clipId:String):Long?{
  val (t,c)=find(p,clipId)
  val n=t.clips.filter{it.id!=clipId && it.position>c.position}.minByOrNull{it.position} ?: return null
  return n.position-(c.position+c.frames)
 }
 /** Delta that puts the clip start right after the end of the next clip, or null when there is none. */
 fun afterNextDelta(p:MultitrackProject,clipId:String):Long?{
  val (t,c)=find(p,clipId)
  val n=t.clips.filter{it.id!=clipId && it.position>c.position}.minByOrNull{it.position} ?: return null
  return n.position+n.frames-c.position
 }
}
