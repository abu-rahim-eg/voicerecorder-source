package com.fathi.voicerecorder

/** Ordered immutable effect decisions, reusable for a file, track or clip.
 * No disabled/removed engines. Order is execution order, not a presentation preference. */
internal data class OrderedAudioEffects(val items:List<Item> = emptyList(),val bypass:Boolean=false) {
 enum class Category(val label:String){NEURAL("Neural cleanup"),REPAIR("Sound repair"),TONE("Tone and EQ"),DYNAMICS("Dynamics"),LEVEL("Level and normalization"),TIME("Time edits")}
 enum class Kind(val label:String,val category:Category){
  DEEPFILTER("DeepFilterNet3 standard",Category.NEURAL),FULLSUBNET("FullSubNet denoise",Category.NEURAL),GTCRN("GTCRN denoise",Category.NEURAL),ROOM("Neural room dereverb",Category.NEURAL),SILERO("Silero speech gate",Category.NEURAL),
  HUM("Mains hum repair",Category.REPAIR),CLICK("Isolated click repair",Category.REPAIR),BREATH("Selected breath repair",Category.REPAIR),PLOSIVE("Selected plosive repair",Category.REPAIR),
  EQ("Equalizer",Category.TONE),NOISE_GATE("Noise gate",Category.DYNAMICS),MULTIBAND("Multiband compressor",Category.DYNAMICS),COMPRESSOR("Compressor",Category.DYNAMICS),SATURATION("Saturation",Category.DYNAMICS),DEESSER("De-esser",Category.DYNAMICS),LIMITER("Limiter",Category.DYNAMICS),
  NORMALIZE("Normalize",Category.LEVEL),GAIN("Fixed gain",Category.LEVEL),BALANCE("Balance left and right",Category.LEVEL),PAN_RANGE("Pan range mute",Category.LEVEL),PEAK_MATCH("Match original sample peak",Category.LEVEL),GAPS("Gap / silence removal",Category.TIME),CROSSFADE("Crossfade at a point",Category.TIME),SILENCE("Silence time selection",Category.TIME),DELETE("Delete time selection",Category.TIME),FADE("Fade in and fade out",Category.TIME),TRIM("Trim start and end",Category.TIME),TEMPO_PITCH("Tempo and pitch",Category.TIME)
 }
 data class Item(val id:String,val kind:Kind,val bypass:Boolean=false,val mix:Int=100,
  val eq:EqSnapshot=EqSnapshot.capture(EqEngine()),
  val dynamics:DynamicsAudio.Parameters=DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR),
  val click:ClickRepair.Parameters=ClickRepair.Parameters(),val hum:HumRepair.Parameters=HumRepair.Parameters(),
  val interval:IntervalRepair.Parameters=IntervalRepair.Parameters(),val silero:SileroAudio.Parameters=SileroAudio.Parameters(),
  val gaps:GapShortening.Parameters=GapShortening.Parameters(),val gainDb:Double=0.0,
  val normalization:Normalization.Request=Normalization.Request(Normalization.Mode.PEAK,-1.0),
  val startMs:Long=0,val endMs:Long=500,val deepFilter:DeepFilterSettings=DeepFilterSettings(),val noiseGate:NoiseGateAudio.Parameters=NoiseGateAudio.Parameters(),val multiband:MultibandCompressor.Parameters=MultibandCompressor.Parameters(),val fade:FileFade.Params=FileFade.Params(),val trimStartMs:Long=0,val trimEndMs:Long=0,val tempoPercent:Int=100,val pitchQuarters:Int=0,val keepPitch:Boolean=true,val balancePercent:Int=0,val crossfade:CrossfadeAudio.Params=CrossfadeAudio.Params(),val pan:PanRangeMute.Parameters=PanRangeMute.Parameters(),val deess:Deesser.Parameters=Deesser.Parameters(),val lim:Limiter.Parameters=Limiter.Parameters()) {
  /** Generic wet/dry applies only to these aligned renders. Other tools expose their own
   * amount or have no meaningful wet/dry timeline. Never accept an ignored mix setting. */
  val hasWetMix:Boolean get()=kind in setOf(Kind.DEEPFILTER,Kind.FULLSUBNET,Kind.GTCRN,Kind.ROOM,Kind.EQ,Kind.CLICK,Kind.HUM,Kind.SILENCE,Kind.PAN_RANGE)
  fun validate(){
   require(id.matches(Regex("[A-Za-z0-9_-]{1,128}")) && mix in 0..100)
   require(hasWetMix || mix==100){"This tool has its own amount control or changes time; generic wet mix is unavailable"}
   require(tempoPercent in 50..200 && pitchQuarters in PitchSteps.MIN..PitchSteps.MAX){"Tempo must be 50 to 200 percent and pitch minus 12 to 12 semitones"}
   require(trimStartMs in 0..MAX_TRIM_MS && trimEndMs in 0..MAX_TRIM_MS){"A trim runs from off to "+SpokenTime.length(MAX_TRIM_MS)+"."}
   require(fade.inMs in 0..FileFade.MAX_MS && fade.outMs in 0..FileFade.MAX_MS){"A fade runs from off to "+SpokenTime.length(FileFade.MAX_MS.toLong())+"."}
   crossfade.validate();pan.validate();deess.validate();lim.validate()
   require(balancePercent in BalanceAudio.MIN..BalanceAudio.MAX){"Balance must be between 100 left and 100 right"}
   require(gainDb.isFinite() && gainDb in -120.0..60.0)
   require(startMs>=0 && endMs>startMs)
   require(interval.startMs>=0 && interval.endMs>interval.startMs && interval.reductionDb in -120..0 && interval.cutoffHz in 20..1000 && interval.fadeMs in 0..1000 && interval.amount in 0..100)
   deepFilter.validate();noiseGate.validate();multiband.validate(192000)
   EqSnapshot.decode(eq.encode());click.validate();hum.validate();silero.validate();gaps.validate()
   // This is schema validation only. Render validates against the actual source rate.
   dynamics.validate(192000)
   val expected=when(kind){Kind.COMPRESSOR->DynamicsAudio.Kind.COMPRESSOR;Kind.SATURATION->DynamicsAudio.Kind.SATURATION;Kind.DEESSER->DynamicsAudio.Kind.DEESSER;Kind.LIMITER->DynamicsAudio.Kind.LIMITER;else->null}
   require(expected==null || dynamics.kind==expected){"Dynamics kind does not match the selected tool"}
  }
 }
 init{require(items.size<=64 && items.map{it.id}.distinct().size==items.size);items.forEach{it.validate()}}
 companion object{
  const val MAX_TRIM_MS=3_600_000L
 /** The editing-logic rank of each kind. These are the numbers the enhancement window already uses, so both windows agree. */
  fun rank(kind:Kind):Int=when(kind){
   Kind.TRIM->800;Kind.FADE->810;Kind.CROSSFADE->820;Kind.TEMPO_PITCH->850
   Kind.DEEPFILTER->900;Kind.FULLSUBNET->910;Kind.GTCRN->920
   Kind.ROOM->950;Kind.GAPS->975;Kind.SILENCE->980;Kind.DELETE->985
   Kind.CLICK->1350;Kind.HUM->1400;Kind.PLOSIVE->1410;Kind.BREATH->1420
   Kind.SILERO->1500;Kind.NOISE_GATE->1550
   Kind.EQ->1900;Kind.MULTIBAND->2000;Kind.COMPRESSOR->2100;Kind.SATURATION->2200;Kind.DEESSER->2300
   Kind.GAIN->2900;Kind.BALANCE->2950;Kind.PAN_RANGE->2960
   Kind.PEAK_MATCH->3900;Kind.NORMALIZE->4800;Kind.LIMITER->4900
  }
 }
 /** One new stage with the defaults its kind needs. */
 private fun newItem(kind:Kind)=Item("f"+java.util.UUID.randomUUID().toString().replace("-",""),kind,dynamics=DynamicsAudio.Parameters(when(kind){Kind.SATURATION->DynamicsAudio.Kind.SATURATION;Kind.DEESSER->DynamicsAudio.Kind.DEESSER;Kind.LIMITER->DynamicsAudio.Kind.LIMITER;else->DynamicsAudio.Kind.COMPRESSOR}))
 fun add(kinds:List<Kind>):OrderedAudioEffects {require(kinds.isNotEmpty());return copy(items=items+kinds.map{newItem(it)})}
 /** Adds at the logical place instead of at the end: after every stage whose rank is not greater. Duplicates are allowed and land beside their twin. */
 fun addInPlace(kinds:List<Kind>):OrderedAudioEffects {
  require(kinds.isNotEmpty()){"Choose at least one filter"}
  var out=this
  for(kind in kinds){
   require(out.items.size<64){"At most 64 filters"}
   val item=newItem(kind);val at=out.items.indexOfFirst{rank(it.kind)>rank(kind)}
   out=if(at<0)out.copy(items=out.items+item) else out.copy(items=out.items.take(at)+item+out.items.drop(at))
  }
  return out
 }
 /** Stages that sit after a stage which usually comes later. Words for the screen, never a block: he may still put them where he wants. */
 fun misplaced():List<String> {
  val out=mutableListOf<String>();var highest:Item?=null
  for(item in items){
   val top=highest
   if(top!=null && rank(item.kind)<rank(top.kind))out+=item.kind.label+" is out of order: it sits after "+top.kind.label+", which usually comes later"
   if(top==null || rank(item.kind)>=rank(top.kind))highest=item
  }
  return out
 }
 fun move(id:String,direction:Int):OrderedAudioEffects {require(direction in listOf(-1,1));val at=items.indexOfFirst{it.id==id};require(at>=0 && at+direction in items.indices);val next=items.toMutableList();java.util.Collections.swap(next,at,at+direction);return copy(items=next)}
 /** A copy of the filter right after the original, with the same settings and its own id. */
 fun duplicate(id:String):OrderedAudioEffects {val at=items.indexOfFirst{it.id==id};require(at>=0){"Unknown filter"};require(items.size<64){"At most 64 filters"};val copy=items[at].copy(id="f"+java.util.UUID.randomUUID().toString().replace("-",""));return copy(items=items.take(at+1)+copy+items.drop(at+1))}
 fun remove(id:String):OrderedAudioEffects {require(items.any{it.id==id});return copy(items=items.filterNot{it.id==id})}
 fun replace(value:Item):OrderedAudioEffects {require(items.any{it.id==value.id});return copy(items=items.map{if(it.id==value.id)value else it})}
}
