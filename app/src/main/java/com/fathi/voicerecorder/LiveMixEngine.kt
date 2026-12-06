package com.fathi.voicerecorder

/** Live multitrack playback. Mixes the project block by block from the original sources, read in place, and hands the
 * blocks to a sink. Mute, solo, gain, pan, fades and EQ changes arrive through [updateProject] and are heard within
 * one block, with a very short crossfade so there is no click. Ordered filter lists are NOT applied here. */
internal class LiveMixEngine(project:MultitrackProject,private val reader:MultitrackMixer.Reader,private val sink:Sink,
 private val blockFrames:Int=2048,private val rampFrames:Int=256,
 private val factory:((MultitrackProject,Long)->Mixer)?=null) {
 /** Produces interleaved stereo float for a frame range, in order. */
 fun interface Mixer { fun read(start:Long,count:Int):FloatArray }
 /** A mixer that can prepare its sound ahead of playback. */
 interface Warmable { fun warm(frame:Long) }
 interface Sink {
  /** Blocking write of interleaved stereo float frames. */
  fun write(samples:FloatArray)
  /** Frames the listener has heard since the last flush. */
  fun playedFrames():Long
  fun start()
  fun pause()
  /** Drop queued audio and reset [playedFrames] to zero. Only called while paused. */
  fun flush()
  fun release()
 }
 interface Listener {
  fun onEnded(){}
  fun onError(message:String){}
 }
 var listener:Listener?=null
 private val lock=Any()
 @Volatile private var project=project
 private val segLock=Any()
 @Volatile private var pending:MultitrackProject?=null
 private var session=newSession(project,0)
 private var nextFrame=0L
 private var written=0L
 private val segments=arrayListOf(0L to 0L)
 private var loopStart=0L;private var loopEnd=0L;private var loopOn=false
 private var thread:Thread?=null
 @Volatile private var running=false
 private var closed=false

 private fun newSession(p:MultitrackProject,at:Long):Mixer{
  factory?.let{return it(p,at)}
  val s=MultitrackMixer.Session(p,reader);if(at>0)s.startAt(at);return Mixer{start,count->s.read(start,count)}
 }
 val isPlaying:Boolean get()=running
 /** Start preparing filtered pieces from [frame] while playback is paused (quiet time after an edit). */
 fun warm(frame:Long){(session as? Warmable)?.warm(frame.coerceIn(0,(pending ?: project).durationFrames))}
 val lengthFrames:Long get()=(pending ?: project).durationFrames

 /** Frame the listener hears right now. */
 fun position():Long=synchronized(segLock){
  val played=sink.playedFrames().coerceAtLeast(0)
  var seg=segments[0]
  for(s in segments)if(s.first<=played)seg=s
  (seg.second+(played-seg.first)).coerceIn(0,(pending ?: project).durationFrames)
 }
 fun setLoop(start:Long,end:Long,on:Boolean){synchronized(lock){require(!on || (start>=0 && end>start && end<=project.durationFrames)){"Loop range is outside the project"};loopStart=start;loopEnd=end;loopOn=on}}
 fun updateProject(p:MultitrackProject){synchronized(lock){check(!closed);p.validate();if(running)pending=p else {project=p;pending=null;val at=nextFrame.coerceAtMost(p.durationFrames);nextFrame=at;session=newSession(p,at)}}}

 private fun resetTo(frame:Long){
  sink.flush()
  written=0;synchronized(segLock){segments.clear();segments.add(0L to frame)};nextFrame=frame.coerceIn(0,project.durationFrames)
  session=newSession(project,nextFrame)
 }

 /** Mix and write one block. Returns false when the end of the project was reached and nothing more will be written. */
 internal fun pump():Boolean{
  val out:FloatArray
  synchronized(lock){
   if(pending==null && nextFrame>=project.durationFrames && !(loopOn && nextFrame>=loopEnd && loopEnd>loopStart))return false
   if(loopOn && loopEnd>loopStart && nextFrame>=loopEnd){nextFrame=loopStart;session=newSession(project,nextFrame);synchronized(segLock){segments.add(written to nextFrame)}}
   var limit=minOf(blockFrames.toLong(),project.durationFrames-nextFrame)
   if(loopOn && loopEnd>loopStart && nextFrame<loopEnd)limit=minOf(limit,loopEnd-nextFrame)
   var count=limit.toInt()
   if(count<=0)return false
   var block=session.read(nextFrame,count)
   val next=pending
   if(next!=null){
    pending=null
    val fresh=newSession(next,nextFrame)
    val n=minOf(count.toLong(),next.durationFrames-nextFrame).toInt()
    if(n<=0){project=next;session=fresh;return nextFrame<next.durationFrames}
    val replacement=fresh.read(nextFrame,n)
    val ramp=minOf(rampFrames,n)
    for(i in 0 until n*2){val f=i/2;val t=if(f<ramp)(f+1f)/(ramp+1f) else 1f;block[i]=block[i]*(1f-t)+replacement[i]*t}
    block=if(n==count)block else block.copyOf(n*2)
    count=n;project=next;session=fresh
   }
   nextFrame+=count;written+=count
   out=block
  }
  sink.write(out)
  return true
 }

 fun play(from:Long?=null){
  synchronized(lock){
   check(!closed);if(running)return
   val start=from?.coerceIn(0,project.durationFrames) ?: position()
   pending?.let{project=it;pending=null}
   resetTo(if(start>=project.durationFrames)0 else start)
   running=true
  }
  sink.start()
  val t=Thread({
   try{
    while(running){if(!pump())break}
    // Wait for the queued audio to be heard before saying it ended.
    while(running && sink.playedFrames()<synchronized(lock){written})Thread.sleep(15)
    if(running){running=false;listener?.onEnded()}
   }catch(e:InterruptedException){}
   catch(e:Throwable){running=false;AppLog.error("Live mix failed",e);listener?.onError(e.message ?: e.javaClass.simpleName)}
  },"live-mix")
  t.priority=Thread.MAX_PRIORITY
  thread=t;t.start()
 }

 /** Stop where the listener is. Unheard queued audio is dropped; the next play continues from the returned frame. */
 fun pause():Long{
  val t=thread
  running=false
  t?.interrupt();t?.join(2000);thread=null
  sink.pause()
  synchronized(lock){
   val at=position()
   pending?.let{project=it;pending=null}
   resetTo(at.coerceAtMost(project.durationFrames))
   return at
  }
 }
 fun seek(frame:Long){
  val was=running
  if(was)pause()
  synchronized(lock){resetTo(frame)}
  if(was)play(frame)
 }
 fun close(){
  if(closed)return
  pause();synchronized(lock){closed=true};sink.release()
 }
}
