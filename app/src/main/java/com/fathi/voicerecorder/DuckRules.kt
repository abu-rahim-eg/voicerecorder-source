package com.fathi.voicerecorder

internal data class DuckTarget(val trackId:String,val amountDb:Double=12.0,val attackMs:Int?=null,val releaseMs:Int?=null,val ratio:Double?=null,val floorDb:Double?=null)
/** A hand-placed reduction: at this time (milliseconds) the music is lowered by this many dB, joined to the next point in a straight line. */
internal data class ManualPoint(val ms:Long,val db:Double)
/** How several rules that lower the same track combine. */
internal enum class DuckCombine{MULTIPLY,DEEPEST,FIRST}
/** A project-level ducking rule: while the trigger tracks carry speech, the target tracks are lowered. */
internal data class DuckRule(val id:String,val name:String,val triggers:List<String>,val targets:List<DuckTarget>,
 val params:DuckingEngine.Params=DuckingEngine.Params(),val enabled:Boolean=true,
 val voiceFocus:Boolean=false,val bandLimited:Boolean=false,val wet:Double=1.0,val manual:List<ManualPoint> = emptyList())

internal object DuckRules {
 const val MAX_RULES=8
 const val MAX_MANUAL=64
 fun validateAll(p:MultitrackProject,rules:List<DuckRule>){
  require(rules.size<=MAX_RULES){"At most $MAX_RULES ducking rules"}
  require(rules.map{it.id}.distinct().size==rules.size){"Duplicate rule id"}
  val tracks=p.tracks.map{it.id}.toSet()
  for(r in rules){
   require(r.id.matches(Regex("[A-Za-z0-9_-]{1,128}"))){"Bad rule id"}
   require(r.name.isNotBlank() && r.name.length<=100 && r.name.none{it.code<32}){"Rule name is not valid"}
   require(r.triggers.isNotEmpty() && r.triggers.distinct().size==r.triggers.size && r.triggers.all{it in tracks}){"Trigger tracks are not valid"}
   require(r.targets.isNotEmpty() && r.targets.map{it.trackId}.distinct().size==r.targets.size && r.targets.all{it.trackId in tracks}){"Target tracks are not valid"}
   require(r.targets.none{it.trackId in r.triggers}){"A track cannot trigger and be ducked by the same rule"}
   require(r.targets.all{it.amountDb in 3.0..30.0}){"Target amount must be 3 to 30 dB"}
   require(r.targets.all{(it.attackMs==null||it.attackMs in 1..2000)&&(it.releaseMs==null||it.releaseMs in 1..5000)&&(it.ratio==null||it.ratio in 1.5..20.0)&&(it.floorDb==null||it.floorDb in -90.0..0.0)}){"A target attack, release, ratio or floor is out of range"}
   require(r.wet in 0.0..1.0){"Dry and wet mix must be 0 to 100 percent"}
   require(r.manual.size<=MAX_MANUAL && r.manual.map{it.ms}.distinct().size==r.manual.size && r.manual.all{it.ms in 0..86_400_000L && it.db in 0.0..30.0}){"Manual points are not valid"}
  }
 }
 private fun find(p:MultitrackProject,id:String)=requireNotNull(p.duckRules.firstOrNull{it.id==id}){"Unknown ducking rule"}
 private fun replace(p:MultitrackProject,r:DuckRule)=p.copy(duckRules=p.duckRules.map{if(it.id==r.id)r else it})
 fun create(p:MultitrackProject,name:String,triggers:Collection<String>,targets:Collection<String>,params:DuckingEngine.Params,newId:String):MultitrackProject{
  val trig=p.tracks.map{it.id}.filter{it in triggers};val tar=p.tracks.map{it.id}.filter{it in targets}
  require(trig.isNotEmpty()){"Choose at least one trigger track"};require(tar.isNotEmpty()){"Choose at least one target track"}
  return p.copy(duckRules=p.duckRules+DuckRule(newId,name.trim(),trig,tar.map{DuckTarget(it,params.amountDb)},params))
 }
 fun delete(p:MultitrackProject,id:String):MultitrackProject{find(p,id);return p.copy(duckRules=p.duckRules.filterNot{it.id==id})}
 fun setEnabled(p:MultitrackProject,id:String,on:Boolean)=replace(p,find(p,id).copy(enabled=on))
 fun setParams(p:MultitrackProject,id:String,params:DuckingEngine.Params):MultitrackProject{
  val r=find(p,id);return replace(p,r.copy(params=params,targets=r.targets.map{it.copy(amountDb=params.amountDb)}))
 }
 fun setTargetAmount(p:MultitrackProject,id:String,trackId:String,amountDb:Double):MultitrackProject{
  val r=find(p,id);require(r.targets.any{it.trackId==trackId}){"Not a target of this rule"}
  return replace(p,r.copy(targets=r.targets.map{if(it.trackId==trackId)it.copy(amountDb=amountDb) else it}))
 }
 fun setTracks(p:MultitrackProject,id:String,triggers:Collection<String>,targets:Collection<String>):MultitrackProject{
  val r=find(p,id);val order=p.tracks.map{it.id}
  val old=r.targets.associate{it.trackId to it.amountDb}
  return replace(p,r.copy(triggers=order.filter{it in triggers},targets=order.filter{it in targets}.map{DuckTarget(it,old[it] ?: r.params.amountDb)}))
 }
 fun setVoiceFocus(p:MultitrackProject,id:String,on:Boolean)=replace(p,find(p,id).copy(voiceFocus=on))
 fun setBandLimited(p:MultitrackProject,id:String,on:Boolean)=replace(p,find(p,id).copy(bandLimited=on))
 fun setWet(p:MultitrackProject,id:String,percent:Double):MultitrackProject{require(percent in 0.0..100.0){"Wet must be 0 to 100 percent"};return replace(p,find(p,id).copy(wet=percent/100.0))}
 fun addManual(p:MultitrackProject,id:String,ms:Long,db:Double):MultitrackProject{
  val r=find(p,id);require(r.manual.size<MAX_MANUAL||r.manual.any{it.ms==ms}){"At most $MAX_MANUAL manual points"}
  return replace(p,r.copy(manual=(r.manual.filter{it.ms!=ms}+ManualPoint(ms,db)).sortedBy{it.ms}))
 }
 fun clearManual(p:MultitrackProject,id:String)=replace(p,find(p,id).copy(manual=emptyList()))
 /** Per-target overrides. A null leaves the rule value. */
 fun setTargetShape(p:MultitrackProject,id:String,trackId:String,attackMs:Int?,releaseMs:Int?,ratio:Double?,floorDb:Double?):MultitrackProject{
  val r=find(p,id);require(r.targets.any{it.trackId==trackId}){"Not a target of this rule"}
  return replace(p,r.copy(targets=r.targets.map{if(it.trackId==trackId)it.copy(attackMs=attackMs,releaseMs=releaseMs,ratio=ratio,floorDb=floorDb) else it}))
 }
 /** Move a rule up or down in the list. Order matters for the "first rule wins" combine mode. */
 fun move(p:MultitrackProject,id:String,delta:Int):MultitrackProject{
  find(p,id);val l=p.duckRules.toMutableList();val i=l.indexOfFirst{it.id==id};val j=(i+delta).coerceIn(0,l.size-1)
  val r=l.removeAt(i);l.add(j,r);return p.copy(duckRules=l)
 }
 fun setCombine(p:MultitrackProject,mode:DuckCombine)=p.copy(duckCombine=mode)
 fun setAutoFade(p:MultitrackProject,inMs:Int,outMs:Int):MultitrackProject{require(inMs in 0..30000 && outMs in 0..30000){"An auto fade runs from nothing up to thirty seconds"};return p.copy(autoFadeInMs=inMs,autoFadeOutMs=outMs).also{it.validate()}}
 /** Whole-project gain of a ducked track at a frame: fade in at the start, fade out at the end. Applies only to tracks some enabled rule lowers. */
 fun autoFadeGain(p:MultitrackProject,frame:Long):Double{
  var g=1.0;val inF=p.autoFadeInMs.toLong()*p.rate/1000;val outF=p.autoFadeOutMs.toLong()*p.rate/1000
  if(inF>0&&frame<inF)g=minOf(g,frame.toDouble()/inF)
  val end=p.durationFrames;if(outF>0&&frame>end-outF)g=minOf(g,maxOf(0.0,(end-frame).toDouble()/outF))
  return g
 }
 fun reset(p:MultitrackProject,id:String)=setParams(p,id,DuckingEngine.Params())
 /** The track with the most speech-like activity: the one whose level is above the threshold for the longest time. Null when no track has any. */
 fun detectVoiceTrack(levelsByTrack:Map<String,DoubleArray>,thresholdDb:Double=-40.0):String?{
  val scored=levelsByTrack.mapValues{(_,l)->l.count{it>=thresholdDb}}.filter{it.value>0}
  if(scored.isEmpty())return null
  val best=scored.maxByOrNull{it.value}!!
  // A music bed is above the threshold almost always; speech has pauses. Prefer a track with pauses when one exists.
  val withPauses=scored.filter{(id,c)->c<levelsByTrack.getValue(id).size*0.9}
  return (withPauses.maxByOrNull{it.value} ?: best).key
 }
 fun describe(p:MultitrackProject):String=if(p.duckRules.isEmpty())"No ducking rules." else p.duckRules.joinToString(". "){r->
  fun n(id:String)=p.tracks.firstOrNull{it.id==id}?.name ?: id
  r.name+(if(r.enabled)", on" else ", bypassed")+": when "+r.triggers.joinToString(" and "){n(it)}+" speak, lower "+r.targets.joinToString(", "){n(it.trackId)+" by "+String.format(java.util.Locale.US,"%.0f",it.amountDb)+" decibels"}}
}

/** Reduction curves per target track, computed from the trigger tracks. Cached for the latest few rule and project combinations. */
internal object DuckingMix {
 private val cache=object:LinkedHashMap<Any,Map<String,DoubleArray>>(8,0.75f,true){override fun removeEldestEntry(e:MutableMap.MutableEntry<Any,Map<String,DoubleArray>>?)=size>6}
 private fun only(p:MultitrackProject,ids:Collection<String>)=p.copy(
  tracks=p.tracks.filter{it.id in ids}.map{it.copy(muted=false,solo=false)},eq=MultitrackEq(),effects=MultitrackEffects(),groups=emptyList(),duckRules=emptyList())
 /** Level in dB per 10 ms window of the given tracks mixed. Ignores mute and solo. */
 fun trackLevels(p:MultitrackProject,ids:Collection<String>,reader:MultitrackMixer.Reader,cancelled:()->Boolean={false}):DoubleArray{
  val sub=only(p,ids);val total=sub.durationFrames;val per=maxOf(1,p.rate*DuckingEngine.WINDOW_MS/1000).toLong();val chunk=per*maxOf(1L,MultitrackMixer.MAX_BLOCK_FRAMES/per)
  val out=ArrayList<Double>();var at=0L
  val mixer=MultitrackMixer.Session(sub.copy(tracks=sub.tracks.map{it.copy(gainDb=it.gainDb)}),reader,MultitrackEq())
  while(at<total){
   val n=minOf(chunk,total-at).toInt();val samples=mixer.read(at,n,cancelled)
   for(d in DuckingEngine.levels(samples,2,p.rate))out.add(d);at+=n
  }
  val windows=((p.durationFrames+per-1)/per).toInt();while(out.size<windows)out.add(-120.0)
  return out.toDoubleArray()
 }
 /** Voice-band filter for the trigger: keeps the speech range so music or rumble does not trigger ducking. */
 fun trackLevels(p:MultitrackProject,ids:Collection<String>,reader:MultitrackMixer.Reader,voiceFocus:Boolean,cancelled:()->Boolean={false}):DoubleArray{
  if(!voiceFocus)return trackLevels(p,ids,reader,cancelled)
  val sub=only(p,ids);val total=sub.durationFrames;val per=maxOf(1,p.rate*DuckingEngine.WINDOW_MS/1000).toLong();val chunk=per*maxOf(1L,MultitrackMixer.MAX_BLOCK_FRAMES/per)
  val band=VoiceBand(p.rate);val out=ArrayList<Double>();var at=0L
  val mixer=MultitrackMixer.Session(sub,reader,MultitrackEq())
  while(at<total){
   val n=minOf(chunk,total-at).toInt();val samples=mixer.read(at,n,cancelled)
   for(i in samples.indices)samples[i]=band.pass(samples[i],i%2)
   for(d in DuckingEngine.levels(samples,2,p.rate))out.add(d);at+=n
  }
  val windows=((p.durationFrames+per-1)/per).toInt();while(out.size<windows)out.add(-120.0)
  return out.toDoubleArray()
 }
 /** Manual envelope in dB at a window: straight lines between points, nothing before the first or after the last. */
 fun manualAt(points:List<ManualPoint>,windowIndex:Int):Double{
  if(points.isEmpty())return 0.0
  val t=windowIndex.toLong()*DuckingEngine.WINDOW_MS+DuckingEngine.WINDOW_MS/2
  if(t<points.first().ms||t>points.last().ms)return 0.0
  for(k in 0 until points.size-1){val a=points[k];val b=points[k+1];if(t in a.ms..b.ms)return if(b.ms==a.ms)a.db else a.db+(b.db-a.db)*(t-a.ms).toDouble()/(b.ms-a.ms)}
  return points.last().db
 }
 fun reductions(p:MultitrackProject,rule:DuckRule,reader:MultitrackMixer.Reader,cancelled:()->Boolean={false}):Map<String,DoubleArray>{
  val key=listOf(rule,p.tracks,p.sources,p.rate)
  synchronized(cache){cache[key]?.let{return it}}
  val trig=trackLevels(p,rule.triggers,reader,rule.voiceFocus,cancelled)
  val floorLevels=trackLevels(p,rule.targets.map{it.trackId},reader,cancelled)
  val out=rule.targets.associate{t->
   val q=rule.params.copy(amountDb=t.amountDb,attackMs=t.attackMs ?: rule.params.attackMs,releaseMs=t.releaseMs ?: rule.params.releaseMs,
    ratioMode=rule.params.ratioMode||t.ratio!=null,ratio=t.ratio ?: rule.params.ratio,musicFloorDb=t.floorDb ?: rule.params.musicFloorDb)
   val base=DuckingEngine.reduction(trig,q,floorLevels)
   t.trackId to DoubleArray(base.size){i->maxOf(base[i],minOf(t.amountDb,manualAt(rule.manual,i)))}
  }
  synchronized(cache){cache[key]=out}
  return out
 }
 /** Gain for a target, with the dry and wet mix applied: wet 100 percent is full ducking, 0 is none. */
 fun gain(rule:DuckRule,reduction:DoubleArray,frame:Long,rate:Int,target:DuckTarget):Double{
  val g=DuckingEngine.gainAt(reduction,frame,rate,rule.params.copy(amountDb=target.amountDb.coerceIn(3.0,30.0)))
  return 1.0-(1.0-g)*rule.wet
 }
}
