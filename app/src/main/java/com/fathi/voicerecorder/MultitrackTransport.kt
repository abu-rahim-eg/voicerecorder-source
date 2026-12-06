package com.fathi.voicerecorder

/** Pure cursor and loop rules for the multitrack player. Frames use the project rate. No audio here. */
internal class MultitrackTransport(val rate:Int,val lengthFrames:Long,val prerollFrames:Long=rate.toLong()*2,val scrubFrames:Long=rate.toLong()/2) {
 init {require(rate>0 && lengthFrames>=0 && prerollFrames>=0 && scrubFrames>0)}
 var cursor=0L;private set
 var stoppedAt=0L;private set
 var playing=false;private set
 var loopStart:Long?=null;private set
 var loopEnd:Long?=null;private set
 var loopOn=false;private set
 /** The start and the end of the mix he sets in the bar. The mix begins at the start, the file it renders ends at the end,
  * and the loop lives inside them. */
 var mixStart=0L;private set
 var mixEnd=lengthFrames;private set
 /** The pair always wins: the loop is pulled inside it, and cleared when it no longer fits. */
 private fun pullLoopIn(){
  loopStart?.let{if(it<mixStart)loopStart=mixStart}
  loopEnd?.let{if(it>mixEnd)loopEnd=mixEnd}
  val s=loopStart;val e=loopEnd
  if(s!=null && e!=null && s>=e)clearLoop()
 }
 fun setMixStart(frame:Long){
  require(frame>=0 && frame<mixEnd){"The start must be before the end of the mix"}
  mixStart=frame;if(cursor<mixStart)cursor=mixStart;pullLoopIn()
 }
 fun setMixEnd(frame:Long){
  require(frame>mixStart && frame<=lengthFrames){"The end must be after the start of the mix"}
  mixEnd=frame;if(cursor>mixEnd)cursor=mixEnd;pullLoopIn()
 }
 fun moveCursor(frame:Long){cursor=frame.coerceIn(mixStart,mixEnd)}
 fun setLoopStart(frame:Long){
  val f=frame.coerceIn(0,lengthFrames)
  require(f>=mixStart && f<mixEnd){"The loop must stay between the start and the end of the mix"}
  require(loopEnd==null || f<loopEnd!!){"Loop start must be before loop end"};loopStart=f
 }
 fun setLoopEnd(frame:Long){
  val f=frame.coerceIn(0,lengthFrames)
  require(f>mixStart && f<=mixEnd){"The loop must stay between the start and the end of the mix"}
  require(loopStart==null || f>loopStart!!){"Loop end must be after loop start"};loopEnd=f
 }
 fun clearLoop(){loopStart=null;loopEnd=null;loopOn=false}
 fun setLoop(on:Boolean){require(!on || (loopStart!=null && loopEnd!=null)){"Set loop start and end first"};loopOn=on}
 /** Play from the cursor. */
 fun playFromCursor():Long{playing=true;return cursor}
 /** Play from the last place playback stopped, a little earlier so the ear gets context. */
 fun playFromStopWithPreroll():Long{val s=(stoppedAt-prerollFrames).coerceAtLeast(mixStart);cursor=s;playing=true;return s}
 /** Stop where playback is; the cursor stays there. */
 fun stop(positionFrame:Long){val f=positionFrame.coerceIn(mixStart,mixEnd);cursor=f;stoppedAt=f;playing=false}
 /** True when playback has reached the end of the mix and should stop there. */
 fun atMixEnd(positionFrame:Long):Boolean=mixEnd<lengthFrames && positionFrame>=mixEnd
 /** Position the player should jump to now, or null to keep going. At the loop end it returns the loop start. */
 fun nextJump(positionFrame:Long):Long? {
  val s=loopStart;val e=loopEnd
  if(loopOn && s!=null && e!=null && positionFrame>=e)return s
  return null
 }
 /** Short window around the cursor for scrubbing by ear. */
 fun scrubWindow():LongRange{val s=(cursor-scrubFrames/2).coerceAtLeast(mixStart);val e=(s+scrubFrames).coerceAtMost(mixEnd);return s until e}
 fun toMs(frame:Long)=frame*1000/rate
 fun toFrame(ms:Long)=(ms*rate/1000).coerceIn(0,lengthFrames)
}
