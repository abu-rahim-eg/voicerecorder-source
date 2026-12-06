package com.fathi.voicerecorder.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.fathi.voicerecorder.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Live player: plays the project as it is, straight from the sources, no render step. Edits pause it and it resumes by
 * itself (see Live mixer settings). Ordered filter lists are not applied here; use the render-based player for those. */
@Composable
internal fun LiveMixBar(rawProject:MultitrackProject,opener:MultitrackSourceAccess.Opener,startMs:Long,busy:Boolean,onPosition:(Long)->Unit,hub:MultitrackCommands.Hub?=null) {
 val context=LocalContext.current;val view=LocalView.current
 val project=LiveListen.effective(rawProject,HearWithFilter.enabled,HearWithFilter.bypassed).let{q->if(HearWithFilter.duckBypass && q.duckRules.isNotEmpty())q.copy(duckRules=emptyList()) else q}
 val needsPrepare=TrackPrerender.anyNeeds(project)
 var prepared by remember{mutableStateOf<Pair<MultitrackProject,MultitrackProject>?>(null)}
 val playProject:MultitrackProject?=if(!needsPrepare)project else prepared?.takeIf{it.first==project}?.second
 val settings=remember{LiveMixSettings.store(context)}
 val session=remember{MultitrackSourceAccess.ReadSession(opener)}
 var error by remember{mutableStateOf<String?>(null)}
 val cache=remember{
  val mb=1024L*1024
  ChunkCache(java.io.File(context.cacheDir,"live_chunks"),settings.get(LiveMixSettings.Key.RAM_CACHE_MB)*mb,settings.get(LiveMixSettings.Key.DISK_CACHE_MB)*mb)
 }
 val renderer=remember{LiveFilterRenderer.create(context,opener,java.io.File(context.cacheDir,"live_chunks_work"))}
 val mixers=remember{java.util.concurrent.CopyOnWriteArrayList<AutoCloseable>()}
 val filtered=!project.effects.isEmpty
 val factory:((MultitrackProject,Long)->LiveMixEngine.Mixer)?=remember{{p:MultitrackProject,at:Long->
  mixers.forEach{try{it.close()}catch(e:Exception){com.fathi.voicerecorder.AppLog.error("Live mixer close failed",e)}};mixers.clear()
  if(p.effects.isEmpty){
   val s=MultitrackMixer.Session(p,session.reader);if(at>0)s.startAt(at);LiveMixEngine.Mixer{st,n->s.read(st,n)}
  } else {
   val rate=p.rate.toLong()
   val m=LiveFilteredMixer(p,cache,settings.get(LiveMixSettings.Key.CHUNK_SECONDS)*rate,2*rate,settings.get(LiveMixSettings.Key.CHUNKS_AHEAD),
    settings.get(LiveMixSettings.Key.WAIT_MODE)==1,renderer,{st,n->MultitrackMixer.block(p.copy(effects=MultitrackEffects()),st,n,session.reader)},
    {view.post{view.announceForAccessibility("Waiting for filters")}},{view.post{view.announceForAccessibility("Filters ready")}})
   mixers.add(m);LiveMixEngine.Mixer{st,n->m.read(st,n)}
  }
 }}
 val engine=remember{
  try{LiveMixEngine(if(needsPrepare)project.copy(effects=MultitrackEffects()) else project,session.reader,AudioTrackSink(project.rate),factory=factory)}catch(e:Exception){error="Live playback could not start: "+(e.message ?: e.javaClass.simpleName);null}
 }
 val transport=remember{MultitrackTransport(project.rate,project.durationFrames.coerceAtLeast(1))}
 var posMs by remember{mutableStateOf(startMs)}
 var shown by remember{mutableStateOf(if(needsPrepare)project.copy(effects=MultitrackEffects()) else project)}
 var shownRaw by remember{mutableStateOf(rawProject)}
 val gate=remember{LiveEditGate(project.rate,settings.get(LiveMixSettings.Key.EDIT_BACKUP_SECONDS),settings.get(LiveMixSettings.Key.IDLE_RESUME_SECONDS),settings.get(LiveMixSettings.Key.AUTO_RESUME)==1)}
 fun say(t:String){view.announceForAccessibility(t)}
 val meterScope=rememberCoroutineScope()
 val savedLoop=remember{arrayOfNulls<Long>(2)};val savedOn=remember{BooleanArray(2)}
 SideEffect{hub?.let{h->
  h.cursor={transport.cursor}
  h.loopEdges = {listOfNotNull(transport.loopStart,transport.loopEnd)}
  h.moveCursor={f->transport.moveCursor(f)}
  h.adjustRegion={ds,de->try{
   val a=transport.loopStart;val b=transport.loopEnd
   if(a==null||b==null)"No time selection. Set loop in and loop out first" else {
    val (na,nb)=ClipMoves.adjustRegion(a,b,ds,de,transport.lengthFrames)
    if(na<b){transport.setLoopStart(na);transport.setLoopEnd(nb)} else {transport.setLoopEnd(nb);transport.setLoopStart(na)}
    "Selection "+String.format(java.util.Locale.US,"%.3f",na.toDouble()/project.rate)+" to "+String.format(java.util.Locale.US,"%.3f",nb.toDouble()/project.rate)+" seconds, length "+String.format(java.util.Locale.US,"%.3f",(nb-na).toDouble()/project.rate)
   }}catch(e:Exception){e.message ?: "Cannot change the selection"}}
  h.clipLoop={r,begin->
   if(engine==null || playProject==null)"Player is not ready" else try{
    if(r==null){
     transport.clearLoop()
     if(savedLoop[0]!=null && savedLoop[1]!=null){transport.setLoopStart(savedLoop[0]!!);transport.setLoopEnd(savedLoop[1]!!);transport.setLoop(savedOn[1])}
     savedLoop[0]=null;savedLoop[1]=null;savedOn[0]=false
     ClipLoop.spokenOff()
    } else {
     if(!savedOn[0]){savedLoop[0]=transport.loopStart;savedLoop[1]=transport.loopEnd;savedOn[1]=transport.loopOn;savedOn[0]=true}
     transport.clearLoop();transport.setLoopStart(r.start);transport.setLoopEnd(r.end);transport.setLoop(true)
     if(begin){val at=engine.position()
      if(!engine.isPlaying){gate.userTransport();engine.play(r.start)} else if(at<r.start || at>=r.end)engine.seek(r.start)}
     "Clip loop on"
    }
   }catch(x:Exception){x.message ?: "Clip loop refused"}}
  h.set(MultitrackCommands.Cmd.PLAY){if(engine!=null && playProject!=null){gate.userTransport();try{engine.play(transport.cursor.takeIf{it<project.durationFrames} ?: 0)}catch(x:Exception){error=x.message}}else say(if(playProject==null)"Filters are still preparing" else "Player is not ready")}
  h.set(MultitrackCommands.Cmd.STOP){gate.userTransport();engine?.let{val at=it.pause();transport.stop(at);say(MultitrackStatus.spoken(at,project,false))}}
  h.set(MultitrackCommands.Cmd.FROM_LAST_STOP){if(engine!=null && playProject!=null){gate.userTransport();val s=transport.playFromStopWithPreroll();engine.seek(s);if(!engine.isPlaying)engine.play(s)}else say("Player is not ready")}
  h.set(MultitrackCommands.Cmd.CURSOR_HERE){transport.moveCursor(engine?.position() ?: 0);say("Cursor set at "+MultitrackStatus.clock(transport.cursor,project.rate))}
  h.set(MultitrackCommands.Cmd.LOOP_IN){try{transport.setLoopStart(engine?.position() ?: 0);say("Loop start set")}catch(e:Exception){say(e.message ?: "Refused")}}
  h.set(MultitrackCommands.Cmd.LOOP_OUT){try{transport.setLoopEnd(engine?.position() ?: 0);say("Loop end set")}catch(e:Exception){say(e.message ?: "Refused")}}
  h.set(MultitrackCommands.Cmd.LOOP){try{transport.setLoop(!transport.loopOn);say(if(transport.loopOn)"Region loop on" else "Region loop off")}catch(e:Exception){say(e.message ?: "Refused")}}
  h.set(MultitrackCommands.Cmd.AB){HearWithFilter.enabled=!HearWithFilter.enabled;say(if(HearWithFilter.enabled)"With filters" else "Without filters")}
  h.set(MultitrackCommands.Cmd.METER){
   val at=(engine?.position() ?: transport.cursor).coerceIn(0,project.durationFrames);val n=minOf(project.rate.toLong()*SpokenMeter.WINDOW_SECONDS,project.durationFrames-at).toInt()
   if(n<=0)say("The playhead is at the end. No level to measure.") else {
    val plain=project.copy(effects=MultitrackEffects())
    meterScope.launch{try{
     val samples=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){MultitrackSourceAccess.ReadSession(opener).use{one->MultitrackMixer.block(plain,at,n,one.reader)}}
     say(SpokenMeter.describe(SpokenMeter.measure(samples),n.toDouble()/project.rate,MultitrackStatus.clock(at,project.rate))+" Measured without filters.")
    }catch(x:kotlinx.coroutines.CancellationException){throw x}catch(x:Exception){say("Level could not be measured: "+(x.message ?: "error"))}}
   }
  }
  h.set(MultitrackCommands.Cmd.STATUS){say(MultitrackStatus.spoken(engine?.position() ?: 0,project,engine?.isPlaying==true))}
 }}
 DisposableEffect(hub){onDispose{hub?.let{h->MultitrackCommands.Cmd.values().filter{it in setOf(MultitrackCommands.Cmd.PLAY,MultitrackCommands.Cmd.STOP,MultitrackCommands.Cmd.FROM_LAST_STOP,MultitrackCommands.Cmd.CURSOR_HERE,MultitrackCommands.Cmd.LOOP_IN,MultitrackCommands.Cmd.LOOP_OUT,MultitrackCommands.Cmd.LOOP,MultitrackCommands.Cmd.AB,MultitrackCommands.Cmd.STATUS,MultitrackCommands.Cmd.METER)}.forEach{h.clear(it)};h.cursor={0L};h.loopEdges = {emptyList()};h.clipLoop={_,_->"Player is not ready"}}}}
 DisposableEffect(engine){onDispose{try{engine?.close();mixers.forEach{it.close()};session.close()}catch(e:Exception){AppLog.error("Live mixer cleanup failed",e)}}}
 DisposableEffect(engine){
  engine?.listener=object:LiveMixEngine.Listener{
   override fun onEnded(){transport.stop(project.durationFrames);say("End of project")}
   override fun onError(message:String){error="Live playback failed: "+message}
  };onDispose{engine?.listener=null}
 }
 LaunchedEffect(project){
  if(!TrackPrerender.anyNeeds(project))return@LaunchedEffect
  view.announceForAccessibility("Preparing filters")
  val job=kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
  try{
   val result=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
    val dir=java.io.File(context.cacheDir,"live_tracks")
    val out=TrackPrerender.prepare(project,dir,{one,file->MultitrackEffectsRender.renderIn(context,dir,one,file,opener)},{!(job?.isActive ?: true)})
    TrackPrerender.trim(dir,settings.get(LiveMixSettings.Key.DISK_CACHE_MB)*1024L*1024L,out.sources.map{it.reference}.toSet())
    out
   }
   prepared=project to result
   view.announceForAccessibility("Filters ready")
  }catch(x:kotlinx.coroutines.CancellationException){throw x}
  catch(x:Exception){error="Preparing filters failed: "+(x.message ?: x.javaClass.simpleName)}
 }
 LaunchedEffect(playProject){
  val pp=playProject ?: return@LaunchedEffect
  val e=engine ?: return@LaunchedEffect
  val kind0=LiveEditGate.classify(shown,pp)
  // Only the listening choice changed (A/B, bypass): switch at once, same position, no pause.
  val kind=if(kind0==LiveEditGate.Kind.EDIT && shownRaw==rawProject)LiveEditGate.Kind.LIVE else kind0
  if(kind==LiveEditGate.Kind.NONE)return@LaunchedEffect
  val playing=e.isPlaying;val at=e.position()
  try{
   if(playing && kind==LiveEditGate.Kind.LIVE)e.updateProject(pp)
   else{
    val action=gate.onChange(kind,System.currentTimeMillis(),playing,at)
    if(action is LiveEditGate.Action.Pause){e.pause();action.spoken?.let{say(it)}}
    e.updateProject(pp)
   }
   e.setLoop(0,0,false)
   if(!e.isPlaying)e.warm((e.position()-settings.get(LiveMixSettings.Key.EDIT_BACKUP_SECONDS).toLong()*pp.rate).coerceAtLeast(0))
  }catch(x:Exception){error="Live update refused: "+(x.message ?: x.javaClass.simpleName)}
  shown=pp;shownRaw=rawProject
 }
 LaunchedEffect(engine){while(true){
  val e=engine
  if(e!=null){
   posMs=e.position()*1000/project.rate;onPosition(posMs)
   val a=gate.poll(System.currentTimeMillis())
   if(a is LiveEditGate.Action.Resume){try{e.play(a.frame.coerceAtMost((e.lengthFrames-1).coerceAtLeast(0)));say(a.spoken)}catch(x:Exception){error=x.message}}
   if(e.isPlaying){transport.nextJump(e.position())?.let{e.seek(it)}}
  }
  delay(100)}}
 Column(Modifier.fillMaxWidth()){
  if(playProject==null)Text("Preparing filters. Play is available when they are ready.",modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
  Text("Live player. "+MultitrackStatus.clock(posMs*project.rate/1000,project.rate)+" of "+MultitrackStatus.clock(project.durationFrames,project.rate)+". Edits pause it and it resumes by itself.")
  error?.let{Text(it)}
  HearWithFilterCheckbox()
  Row(Modifier.horizontalScroll(rememberScrollState())){
   TextButton(enabled=engine!=null && !busy && playProject!=null,onClick={gate.userTransport();try{engine?.play(transport.cursor.takeIf{it<project.durationFrames} ?: 0)}catch(x:Exception){error=x.message}},modifier=Modifier.semantics{contentDescription="Play live from the cursor"}){Text("Play")}
   TextButton(enabled=engine!=null,onClick={gate.userTransport();engine?.let{val at=it.pause();transport.stop(at);say(MultitrackStatus.spoken(at,project,false))}},modifier=Modifier.semantics{contentDescription="Stop where it is"}){Text("Stop")}
   TextButton(enabled=engine!=null && !busy && playProject!=null,onClick={gate.userTransport();engine?.let{e->val s=transport.playFromStopWithPreroll();e.seek(s);if(!e.isPlaying)e.play(s)}},modifier=Modifier.semantics{contentDescription="Play from last stop, two seconds earlier"}){Text("From last stop")}
   TextButton(enabled=engine!=null,onClick={transport.moveCursor(engine?.position() ?: 0);say("Cursor set at "+MultitrackStatus.clock(transport.cursor,project.rate))},modifier=Modifier.semantics{contentDescription="Put the cursor here"}){Text("Cursor here")}
   TextButton(enabled=engine!=null,onClick={val p=engine?.position() ?: 0;try{transport.setLoopStart(p);say("Loop start set")}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Set loop start here"}){Text("Loop in")}
   TextButton(enabled=engine!=null,onClick={val p=engine?.position() ?: 0;try{transport.setLoopEnd(p);say("Loop end set")}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Set loop end here"}){Text("Loop out")}
   TextButton(onClick={try{transport.setLoop(!transport.loopOn);say(if(transport.loopOn)"Region loop on" else "Region loop off")}catch(e:Exception){say(e.message ?: "Refused")}},modifier=Modifier.semantics{contentDescription="Region loop on or off"}){Text("Loop")}
   TextButton(onClick={HearWithFilter.enabled=!HearWithFilter.enabled;say(if(HearWithFilter.enabled)"With filters" else "Without filters")},modifier=Modifier.semantics{contentDescription="Switch between with filters and without filters, same position"}){Text("A/B")}
   TextButton(onClick={say(MultitrackStatus.spoken(engine?.position() ?: 0,project,engine?.isPlaying==true))},modifier=Modifier.semantics{contentDescription="Say position, percent and muted and solo tracks"}){Text("Status")}
  }
 }
}
