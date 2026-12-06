package com.fathi.voicerecorder

import java.util.concurrent.CancellationException
import kotlin.math.pow

/** Bounded stereo block sum. Optional sequential EQ session. No limiter, normalization, IO or source mutation.
 * Mono is duplicated at center. Linear balance attenuates the opposite side, center is unity.
 * Overrange finite samples are preserved for a later explicit export/limiting decision. */
internal object MultitrackMixer {
 const val MAX_BLOCK_FRAMES=8192
 fun interface Reader {
  /** Return exactly count*source.channels interleaved finite samples at source-frame start. */
  fun read(source:MultitrackProject.Source,start:Long,count:Int):FloatArray
 }
 fun block(project:MultitrackProject,start:Long,count:Int,reader:Reader,cancelled:()->Boolean={false}):FloatArray =
  Session(project,reader).read(start,count,cancelled)

 /** Sequential EQ state belongs to one render. A seek must create a new session. */
 class Session(private val project:MultitrackProject,private val reader:Reader,eq:MultitrackEq=project.eq) {
  private val sources=project.sources.associateBy{it.id}
  private val audible=TrackSends.audibleWithBuses(project)
  private val ordered=TrackSends.processingOrder(project)
  private val clipEq:Map<String,EqChain>
  private val trackEq:Map<String,EqChain>
  private val masterEq:EqChain?
  private val sequential=eq.clips.isNotEmpty() || eq.tracks.isNotEmpty() || eq.master!=null
  private var cursor=0L
  private var duckMap:Map<String,List<Triple<DuckRule,DoubleArray,DuckTarget>>>?=null
  private val bandFilters=HashMap<String,VoiceBand>();private var bandEnd=-1L
  private var failed=false
  init {
   project.validate();eq.validate(project)
   clipEq=project.tracks.flatMap{it.clips}.mapNotNull {clip->eq.chain(eq.clips[clip.id],sources.getValue(clip.sourceId).channels,project.rate)?.let{clip.id to it}}.toMap()
   trackEq=project.tracks.mapNotNull{track->eq.chain(eq.tracks[track.id],2,project.rate)?.let{track.id to it}}.toMap()
   masterEq=eq.chain(eq.master,2,project.rate)
  }
  /** Live play only: continue a fresh session from a later frame. Filter memory starts from silence, so the first
   * few milliseconds may carry a small transient. Never used by renders, which stay exact and sequential. */
  fun startAt(frame:Long){require(cursor==0L && frame in 0..project.durationFrames);cursor=frame}
  fun read(start:Long,count:Int,cancelled:()->Boolean={false}):FloatArray {
   require(start in 0..project.durationFrames && count in 0..MAX_BLOCK_FRAMES && count.toLong()<=project.durationFrames-start)
   if(sequential)require(start==cursor) {"EQ mix must be sequential from frame zero; create a new session to restart"}
   check(!failed){"Multitrack session failed; create a new session to restart"}
   try {
   val result=DoubleArray(count*2);val end=start+count
   val ducks=duckMap ?: project.duckRules.filter{it.enabled}.flatMap{rule->
    DuckingMix.reductions(project,rule,reader,cancelled).map{(id,red)->id to Triple(rule,red,rule.targets.first{t->t.trackId==id})}
   }.groupBy({it.first},{it.second}).also{duckMap=it}
   val received=HashMap<String,DoubleArray>()
   for(track in ordered) {
    if(cancelled())throw CancellationException("Multitrack mix cancelled")
    if(track.id !in audible)continue
    val trackSamples=DoubleArray(count*2)
    for(clip in track.clips) {
     if(cancelled())throw CancellationException("Multitrack mix cancelled")
     if(clip.muted)continue
     val from=maxOf(start,clip.position);val until=minOf(end,clip.position+clip.frames)
     if(from>=until)continue
     val source=sources.getValue(clip.sourceId)
     require(source.identity!=null) {"Source must be explicitly pinned and verified before mix"}
     val frames=(until-from).toInt();val samples=reader.read(source,clip.sourceStart+(from-clip.position),frames)
     require(samples.size==frames*source.channels && samples.all{it.isFinite()}) {"Invalid source PCM block"}
     val chain=clipEq[clip.id]
     if(chain!=null)for(i in samples.indices)samples[i]=chain.process(samples[i],i%source.channels).also{require(it.isFinite()) {"Non-finite clip EQ output"}}
     val gain=10.0.pow(clip.gainDb/20);val offset=(from-start).toInt()*2
     repeat(frames) {i->
      val envelope=ClipFades.amplitude(clip,from-clip.position+i)
      trackSamples[offset+i*2]+=samples[i*source.channels].toDouble()*gain*envelope
      trackSamples[offset+i*2+1]+=samples[i*source.channels+source.channels-1].toDouble()*gain*envelope
     }
    }
    received[track.id]?.let{r->for(i in r.indices)trackSamples[i]+=r[i]}
    val duckFor=ducks[track.id]
    // Full-band rules and band-limited rules are kept apart. Combine mode: multiply, deepest only, or first active rule in list order.
    fun combine(list:List<Triple<DuckRule,DoubleArray,DuckTarget>>,i:Int):Double{
     val gs=list.map{(rule,red,t)->DuckingMix.gain(rule,red,start+i,project.rate,t)}
     return when(project.duckCombine){DuckCombine.MULTIPLY->gs.fold(1.0){a,b->a*b};DuckCombine.DEEPEST->gs.minOrNull() ?: 1.0;DuckCombine.FIRST->gs.firstOrNull{it<0.9999} ?: 1.0}
    }
    val fullRules=duckFor?.filter{!it.first.bandLimited};val bandRules=duckFor?.filter{it.first.bandLimited}
    val duckGain=if(fullRules.isNullOrEmpty())null else DoubleArray(count){i->combine(fullRules,i)}
    val bandGain=if(bandRules.isNullOrEmpty())null else DoubleArray(count){i->combine(bandRules,i)}
    if(bandGain!=null){
     val vb=if(start==bandEnd)bandFilters.getOrPut(track.id){VoiceBand(project.rate)} else VoiceBand(project.rate).also{bandFilters[track.id]=it}
     for(i in 0 until count)for(c in 0..1){val x=trackSamples[i*2+c];val band=vb.passD(x,c);trackSamples[i*2+c]=x-band*(1-bandGain[i])}
    }
    val fadeEdges=duckFor!=null&&(project.autoFadeInMs>0||project.autoFadeOutMs>0)
    val gain=10.0.pow(track.gainDb/20)
    val left=if(track.pan>0)1-track.pan else 1.0;val right=if(track.pan<0)1+track.pan else 1.0
    val chain=trackEq[track.id]
    val sendTo=track.sends.filter{it.targetId in audible}.map{received.getOrPut(it.targetId){DoubleArray(count*2)} to 10.0.pow(it.levelDb/20)}
    for(i in trackSamples.indices) {
     val value=if(chain==null)trackSamples[i] else {
      val input=trackSamples[i].toFloat();require(input.isFinite()) {"Track EQ input exceeds float range"}
      chain.process(input,i%2).toDouble().also{require(it.isFinite()) {"Non-finite track EQ output"}}
     }
     val post=value*gain*(duckGain?.get(i/2) ?: 1.0)*(if(fadeEdges)DuckRules.autoFadeGain(project,start+i/2) else 1.0)*if(i%2==0)left else right
     if(track.toMaster)result[i]+=post
     for((buf,level) in sendTo)buf[i]+=post*level
    }
   }
   val master=10.0.pow(project.masterGainDb/20)
   val output=FloatArray(result.size){i->
    val value=if(masterEq==null)result[i] else {
     val input=result[i].toFloat();require(input.isFinite()) {"Master EQ input exceeds float range"}
     masterEq.process(input,i%2).toDouble()
    }
    (value*master).toFloat().also{require(it.isFinite()) {"Multitrack output exceeds float range; reduce gain"}}
   }
   if(cancelled())throw CancellationException("Multitrack mix cancelled")
   cursor=end;bandEnd=end;return output
   } catch(failure:Throwable){failed=true;throw failure}
  }
 }
}
