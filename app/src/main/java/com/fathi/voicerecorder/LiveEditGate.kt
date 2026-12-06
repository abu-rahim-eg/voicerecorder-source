package com.fathi.voicerecorder

/** Pure auto-pause rules for live playback. An edit pauses playback; playback resumes by itself after a quiet period,
 * a few seconds earlier, only if it was playing. Level, pan, mute and solo are live and do not pause unless asked. */
internal class LiveEditGate(private val rate:Int,private val backupSeconds:Int,private val idleSeconds:Int,private val autoResume:Boolean,private val pauseOnLive:Boolean=false) {
 enum class Kind { LIVE, EDIT, NONE }
 sealed class Action {
  /** Pause now. [spoken] is the one-time announcement ("Paused for editing"), null when already announced. */
  data class Pause(val spoken:String?):Action()
  /** Resume playing from this frame. */
  data class Resume(val frame:Long,val spoken:String):Action()
 }
 private var pending=false
 private var deadline=0L
 private var resumeFrame=0L
 private var announced=false
 val isWaiting:Boolean get()=pending

 fun onChange(kind:Kind,nowMs:Long,playing:Boolean,positionFrame:Long):Action? {
  if(kind==Kind.NONE)return null
  if(kind==Kind.LIVE && !pauseOnLive)return null
  if(pending){deadline=nowMs+idleSeconds*1000L;return null}
  if(!playing)return null
  pending=autoResume;announced=true
  resumeFrame=(positionFrame-backupSeconds.toLong()*rate).coerceAtLeast(0)
  deadline=nowMs+idleSeconds*1000L
  return Action.Pause("Paused for editing")
 }
 /** Call about every 100 ms. Returns the resume action once the quiet period has passed. */
 fun poll(nowMs:Long):Action? {
  if(!pending || nowMs<deadline)return null
  pending=false;announced=false
  return Action.Resume(resumeFrame,"Resuming")
 }
 /** The listener pressed Play, Stop, seek or any transport button: drop the pending resume. */
 fun userTransport(){pending=false;announced=false}

 companion object {
  /** LIVE when only level, pan, mute, solo or master level differ. EDIT for anything else. NONE when equal. */
  fun classify(old:MultitrackProject,new:MultitrackProject):Kind {
   if(old==new)return Kind.NONE
   fun norm(p:MultitrackProject)=p.copy(masterGainDb=0.0,tracks=p.tracks.map{t->t.copy(gainDb=0.0,pan=0.0,muted=false,solo=false,clips=t.clips.map{it.copy(gainDb=0.0,muted=false)})})
   return if(norm(old)==norm(new))Kind.LIVE else Kind.EDIT
  }
 }
}
