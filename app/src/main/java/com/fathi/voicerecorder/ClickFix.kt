package com.fathi.voicerecorder

/** Repair a short click at the cursor. The clip under the cursor is split so that a short piece
 * around the cursor stands alone, and that piece gets the isolated click repair filter.
 * The rest of the clip is untouched. Nothing is rewritten: remove the filter to undo it.
 * This repairs a click that is a few samples wide. It is not a general mouth-click remover. */
internal object ClickFix {
 const val DEFAULT_WINDOW_MS=40L
 val SETTINGS=ClickRepair.Parameters(thresholdDb=-40.0,contrast=4.0,radius=6,amount=100)
 data class Result(val project:MultitrackProject,val pieceClipId:String,val startFrame:Long,val endFrame:Long)
 /** The clip to work on: the one selected clip, or the clip under the cursor on the one selected track. */
 fun target(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long):String {
  if(s.clips.size==1){
   val id=s.clips.first();val c=p.tracks.flatMap{it.clips}.firstOrNull{it.id==id};requireNotNull(c){"The selected clip is not in this project"}
   require(cursor>=c.position && cursor<c.position+c.frames){"Put the cursor inside the selected clip"};return id
  }
  require(s.clips.isEmpty() && s.tracks.size==1){"Select one clip, or one track, and put the cursor on the click"}
  val t=p.tracks.firstOrNull{it.id==s.tracks.first()};requireNotNull(t){"The selected track is not in this project"}
  val c=t.clips.firstOrNull{cursor>=it.position && cursor<it.position+it.frames};requireNotNull(c){"No clip under the cursor on that track"};return c.id
 }
 /** [settings] are the click repair parameters; the saved threshold from Settings is passed in by the command. */
 fun repair(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long,windowMs:Long,newId:()->String,settings:ClickRepair.Parameters=SETTINGS):Result {
  require(windowMs in 5..500){"The repair window must be 5 to 500 milliseconds"}
  val id=target(p,s,cursor)
  val clip=p.tracks.flatMap{it.clips}.first{it.id==id}
  require(clip.fadeInFrames==0L && clip.fadeOutFrames==0L){"Clear the clip fades first. The repair needs to split the clip"}
  val min=2L*settings.radius+2
  val half=maxOf(min/2+1,windowMs*p.rate/2000)
  val from=maxOf(clip.position,cursor-half);val until=minOf(clip.position+clip.frames,cursor+half)
  require(until-from>=min){"Too close to the clip edge to repair. Split the clip further out or move the cursor in"}
  var q=p;var middle=id
  if(from>clip.position){val rightId=newId();q=q.split(id,from-clip.position,rightId);middle=rightId}
  if(until<clip.position+clip.frames){val rightId=newId();q=q.split(middle,until-from,rightId)}
  val existing=q.effects.clips[middle] ?: OrderedAudioEffects()
  val item=OrderedAudioEffects.Item("f"+java.util.UUID.randomUUID().toString().replace("-",""),OrderedAudioEffects.Kind.CLICK,click=settings)
  val list=existing.copy(items=existing.items+item)
  q=q.copy(effects=q.effects.copy(clips=q.effects.clips+(middle to list)))
  q.validate()
  return Result(q,middle,from,until)
 }
}
