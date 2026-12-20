package com.fathi.voicerecorder


/** One clip in plain words, and exact start or length edits by typed time. Times are spoken in hours, minutes, seconds and
 * hundredths: the hundredths place runs 0 to 99 and a hundred of them make one second. Speed is never touched. Pure logic. */
internal object ClipDetails {
 data class Result(val project:MultitrackProject,val spoken:String)
 private fun ms(frames:Long,rate:Int)=Math.round(frames*1000.0/rate)
 fun time(frames:Long,rate:Int):String=SpokenTime.position(frames,rate)
 private fun find(p:MultitrackProject,id:String):Pair<MultitrackProject.Track,MultitrackProject.Clip>{
  val t=requireNotNull(p.tracks.firstOrNull{t->t.clips.any{it.id==id}}){"The clip no longer exists"};return t to t.clips.single{it.id==id}
 }
 /** Longest length this clip can have, keeping its start (trim the end) or keeping its end (change from the start). */
 fun longest(p:MultitrackProject,id:String,fromStart:Boolean):Long{
  val (_,c)=find(p,id);val src=p.sources.single{it.id==c.sourceId}
  return if(fromStart)minOf(c.sourceStart+c.frames,c.position+c.frames) else src.frames-c.sourceStart
 }
 fun describe(p:MultitrackProject,id:String):String {
  val (t,c)=find(p,id);val src=p.sources.single{it.id==c.sourceId};val r=p.rate
  fun db(v:Double)=SpokenLevel.db(v,"decibels")
  fun pan(v:Double)=Math.round(v*100).toInt().let{p->if(p==0)"center" else if(p<0)"left "+(-p)+" percent" else "right "+p+" percent"}
  return listOf(
   "Clip: "+SpokenRefs.clip(p,id),"Track: "+t.name,"Source file: "+src.reference.substringAfterLast('/'),
   "Start on the track: "+time(c.position,r),"Length: "+time(c.frames,r),"End on the track: "+time(c.position+c.frames,r),
   "Source offset (where in the file it starts): "+time(c.sourceStart,r),"Source file length: "+time(src.frames,r),
   "Longest length keeping the start: "+time(longest(p,id,false),r),"Longest length keeping the end: "+time(longest(p,id,true),r),
   "Gain: "+db(c.gainDb),"Muted: "+(if(c.muted)"yes" else "no"),
   "Fade in: "+time(c.fadeInFrames,r),"Fade out: "+time(c.fadeOutFrames,r),"Fade curve: "+(if(c.fadeCurve==ClipFades.Curve.EQUAL_POWER)"equal power" else "linear"),
   "Track ripple: "+TrackRipple.label(t),"Track gain: "+db(t.gainDb)+", pan "+pan(t.pan)
  ).joinToString("\n")
 }
 private fun overlap(p:MultitrackProject,trackId:String,c:MultitrackProject.Clip):String {
  val hit=p.tracks.single{it.id==trackId}.clips.count{it.id!=c.id && it.position<c.position+c.frames && c.position<it.position+it.frames}
  return if(hit==0)"" else ". Warning: it overlaps "+hit+(if(hit==1)" other clip" else " other clips")+" on the track"
 }
 fun setStart(p:MultitrackProject,id:String,newStart:Long,ripple:MultitrackEdits.Ripple,locked:Set<String> = emptySet()):Result {
  val (t,c)=find(p,id);require(t.id !in locked){"The track is locked"};require(newStart>=0){"The start cannot be before the beginning of the project"}
  val delta=newStart-c.position
  if(delta==0L)return Result(p,"The clip already starts at "+time(newStart,p.rate)+". Nothing changed")
  val moved=MultitrackEdits.move(p,MultitrackEdits.Selection(clips=setOf(id)),delta,ripple,locked)
  val rip=TrackRipple.speak(p,moved.project,setOf(id))
  val now=find(moved.project,id).second
  return Result(moved.project,SpokenRefs.clip(moved.project,id).replaceFirstChar{it.uppercase()}+" now starts at "+time(newStart,p.rate)+", moved "+(if(delta>0)"later" else "earlier")+" by "+time(Math.abs(delta),p.rate)+(if(rip=="Ripple moved nothing")"" else ". "+rip)+overlap(moved.project,t.id,now))
 }
 fun setLength(p:MultitrackProject,id:String,newLength:Long,fromStart:Boolean,ripple:MultitrackEdits.Ripple,locked:Set<String> = emptySet()):Result {
  val (t,c)=find(p,id);require(t.id !in locked){"The track is locked"};require(newLength>0){"The length must be more than zero"}
  val max=longest(p,id,fromStart)
  require(newLength<=max){"That is longer than the source allows. The longest possible length "+(if(fromStart)"keeping the end" else "keeping the start")+" is "+time(max,p.rate)}
  if(newLength==c.frames)return Result(p,"The clip is already "+time(newLength,p.rate)+" long. Nothing changed")
  var fi=c.fadeInFrames;var fo=c.fadeOutFrames;var cut=""
  if(fi+fo>newLength){val total=fi+fo;fi=fi*newLength/total;fo=minOf(fo,newLength-fi);cut=". The fades were cut down to fit: fade in "+time(fi,p.rate)+", fade out "+time(fo,p.rate)}
  val diff=newLength-c.frames
  val edited=if(fromStart)c.copy(position=c.position-diff,sourceStart=c.sourceStart-diff,frames=newLength,fadeInFrames=fi,fadeOutFrames=fo)
   else c.copy(frames=newLength,fadeInFrames=fi,fadeOutFrames=fo)
  var q=p.copy(tracks=p.tracks.map{tr->if(tr.id==t.id)tr.copy(clips=tr.clips.map{if(it.id==id)edited else it}) else tr})
  var rip="Ripple moved nothing"
  if(!fromStart){
   val oldEnd=c.position+c.frames
   val ids=q.tracks.flatMap{tr->if(tr.ripple ?: (ripple!=MultitrackEdits.Ripple.OFF && (ripple==MultitrackEdits.Ripple.ALL || tr.id==t.id)))tr.clips.filter{it.id!=id && it.position>=oldEnd}.map{it.id} else emptyList()}.toSet()
   if(ids.isNotEmpty()){
    require(q.tracks.none{tr->tr.id in locked && tr.clips.any{it.id in ids}}){"A locked track would be changed"}
    require(q.tracks.flatMap{it.clips}.filter{it.id in ids}.all{it.position+diff>=0}){"Later clips would move before the start"}
    q=MultitrackEdits.move(q,MultitrackEdits.Selection(clips=ids),diff,MultitrackEdits.Ripple.OFF,locked).project
    rip=TrackRipple.speak(p,q,setOf(id))
   }
  }
  q.validate()
  val now=find(q,id).second
  return Result(q,SpokenRefs.clip(q,id).replaceFirstChar{it.uppercase()}+" is now "+time(newLength,p.rate)+" long ("+(if(fromStart)"changed from the start, the end stays at "+time(now.position+now.frames,p.rate) else "end trimmed, it now ends at "+time(now.position+now.frames,p.rate))+"). Speed is unchanged"+cut+(if(rip=="Ripple moved nothing")"" else ". "+rip)+overlap(q,t.id,now))
 }
}
