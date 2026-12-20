package com.fathi.voicerecorder

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** One control of a processor, as fixed by processors_v1.json. A test compares every table here with that file,
 * so names, ranges, steps, defaults and spoken words cannot drift. kind is number, choice or switch. */
internal data class ControlDef(
 val id:String,val label:String,val kind:String,val unit:String,val min:Double,val max:Double,val default:Double,
 val step:Double,val pageStep:Double,val log:Boolean=false,val template:String="",val choices:List<String> = emptyList()
) {
 /** Moves a raw value to the step grid and inside the range. */
 fun snap(raw:Double):Double {
  if(kind!="number")return raw.coerceIn(min,max)
  val grid=if(log)(raw/step).roundToLong()*step else min+((raw-min)/step).roundToLong()*step
  return (Math.round(grid.coerceIn(min,max)*1_000_000.0)/1_000_000.0)
 }
 /** Slider position from 0 to 1. Log scale for frequency splits. */
 fun position(value:Double):Double {
  val v=value.coerceIn(min,max)
  return if(log)ln(v/min)/ln(max/min) else (v-min)/(max-min)
 }
 fun fromPosition(p:Double):Double {
  val q=p.coerceIn(0.0,1.0)
  return snap(if(log)min*(max/min).pow(q) else min+q*(max-min))
 }
 /** The spoken value, by the spec's template. A choice is spoken as its word and a switch as on or off. */
 fun spoken(value:Double):String = when(kind){
  "choice"->choices[value.toInt().coerceIn(0,choices.size-1)]
  "switch"->if(value>=0.5)"on" else "off"
  else->SpecFormat.apply(template,value)
 }
 /** The value in words, for everything he hears. The template keeps its number: it draws the field he types in, and the
  * spec test compares it with the processor table, so the words are a second rendering of the same value. */
 fun words(value:Double):String = when(kind){
  "choice"->choices[value.toInt().coerceIn(0,choices.size-1)]
  "switch"->if(value>=0.5)"on" else "off"
  else->SpecFormat.words(template,value)
 }
 /** The spoken line: name and value. */
 fun line(value:Double):String=label+": "+words(value)
}

internal object SpecFormat {
 /** The same value as [apply], said in words: a time in the four places, a level in half decibels, a whole percent, a
  * whole hertz, a ratio as "4 and a half to 1". No decimal is ever spoken. */
 fun words(template:String,value:Double):String {
  val m=Regex("%(\\+?)\\.(\\d+)([fg])").find(template) ?: return template
  val tail=template.substring(m.range.last+1).trim()
  return when {
   tail.startsWith("milliseconds") -> SpokenLevel.tenthsPhrase(Math.round(value*10.0).toInt())
   tail.startsWith("decibels") -> SpokenLevel.halfLevel(value)+tail.removePrefix("decibels")
   tail.startsWith("percent") -> SpokenLevel.halfPhrase(value,"percent")
   tail.startsWith("hertz") -> Math.round(value).toString()+" hertz"
   tail.startsWith(":1") -> SpokenLevel.halfPhrase(value,"")+" to 1"
   else -> SpokenLevel.halfPhrase(value,"")
  }
 }

 /** Supports the templates used in the spec: %.Nf, %+.Nf with trailing text, and %.4g with trailing text. */
 fun apply(template:String,value:Double):String {
  val m=Regex("%(\\+?)\\.(\\d+)([fg])").find(template) ?: return template
  val plus=m.groupValues[1]=="+";val digits=m.groupValues[2].toInt();val type=m.groupValues[3]
  val body=if(type=="f")String.format(java.util.Locale.US,"%."+digits+"f",value) else general(value,digits)
  val signed=if(plus && value>=0 && !body.startsWith("+"))"+"+body else body
  return template.replaceRange(m.range,signed)
 }
 private fun general(value:Double,digits:Int):String {
  if(value==0.0)return "0"
  val s=BigDecimal(value).round(MathContext(digits)).stripTrailingZeros().toPlainString()
  return s
 }
}

internal object SpecControls {
 private fun sibilant(prefix:String,name:String,freq:Double,maxReduction:Double):List<ControlDef> = listOf(
  ControlDef(prefix+"_on",name+" on","switch","",0.0,1.0,1.0,1.0,1.0),
  ControlDef(prefix+"_freq",name+" centre frequency","number","Hz",3000.0,12000.0,freq,50.0,500.0,false,"%.0f hertz"),
  ControlDef(prefix+"_width",name+" width","choice","",0.0,2.0,1.0,1.0,1.0,false,"",listOf("narrow","wide","full")),
  ControlDef(prefix+"_threshold",name+" threshold","number","dB",-60.0,0.0,-30.0,1.0,10.0,false,"%+.1f decibels"),
  ControlDef(prefix+"_ratio",name+" ratio","number",":1",1.0,20.0,4.0,1.0,5.0,false,"%.4g :1"),
  ControlDef(prefix+"_maxReduction",name+" most reduction","number","dB",0.0,30.0,maxReduction,0.5,5.0,false,"%.1f decibels of reduction"),
  ControlDef(prefix+"_attack",name+" attack","number","ms",0.1,50.0,2.0,0.1,1.0,false,"%.1f milliseconds"),
  ControlDef(prefix+"_release",name+" release","number","ms",10.0,1000.0,80.0,10.0,100.0,false,"%.1f milliseconds"),
  ControlDef(prefix+"_hold",name+" hold","number","ms",0.0,500.0,0.0,10.0,50.0,false,"%.0f milliseconds"),
  ControlDef(prefix+"_knee",name+" soft knee","number","dB",0.0,24.0,6.0,0.5,2.0,false,"%.1f decibels of knee"),
  ControlDef(prefix+"_detector",name+" detector","choice","",0.0,1.0,0.0,1.0,1.0,false,"",listOf("peak","rms")),
  ControlDef(prefix+"_programRelease",name+" program-dependent release","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef(prefix+"_autoMakeup",name+" auto make-up","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef(prefix+"_mix",name+" dry and wet mix, 100 is all processed","number","%",0.0,100.0,100.0,5.0,25.0,false,"%.0f percent"),
  ControlDef(prefix+"_listen",name+" listen to what is taken out","switch","",0.0,1.0,0.0,1.0,1.0)
 )
 val deesser:List<ControlDef> = sibilant("sh","Sibilant Sh",3500.0,8.0)+sibilant("s","Sibilant S",6500.0,10.0)+listOf(
  ControlDef("mode","Detection mode","choice","",0.0,1.0,0.0,1.0,1.0,false,"",listOf("single vocal","allround")),
  ControlDef("lookahead","Look-ahead","number","ms",0.0,15.0,2.0,0.5,5.0,false,"%.1f milliseconds"),
  ControlDef("stereoLink","Stereo link","number","%",0.0,100.0,100.0,5.0,25.0,false,"%.0f percent"),
  ControlDef("midSide","Mid and side","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("oversample","Oversampling, four times","switch","",0.0,1.0,0.0,1.0,1.0)
 )

 private fun target(p:Deesser.Parameters,prefix:String)=if(prefix=="sh")p.sh else p.s
 fun deesserValue(p:Deesser.Parameters,id:String):Double {
  val prefix=id.substringBefore('_',"");if(prefix=="sh" || prefix=="s"){
   val t=target(p,prefix)
   return when(id.substringAfter('_')){
    "on"->if(t.on)1.0 else 0.0;"freq"->t.freqHz;"width"->t.width.ordinal.toDouble();"threshold"->t.thresholdDb;"ratio"->t.ratio;"maxReduction"->t.maxReductionDb
    "attack"->t.attackMs;"release"->t.releaseMs;"hold"->t.holdMs;"knee"->t.kneeDb;"detector"->t.detector.ordinal.toDouble()
    "programRelease"->if(t.programRelease)1.0 else 0.0;"autoMakeup"->if(t.autoMakeup)1.0 else 0.0
    "mix"->t.mixPct.toDouble();"listen"->if(t.listen)1.0 else 0.0
    else->error("Unknown de-esser control "+id)}
  }
  return when(id){
   "mode"->p.detect.ordinal.toDouble();"lookahead"->p.lookaheadMs;"stereoLink"->p.stereoLinkPct.toDouble()
   "midSide"->if(p.midSide)1.0 else 0.0;"oversample"->if(p.oversample)1.0 else 0.0
   else->error("Unknown de-esser control "+id)}
 }
 fun withDeesser(p:Deesser.Parameters,id:String,value:Double):Deesser.Parameters {
  val d=deesser.first{it.id==id};val v=d.snap(value);val on=v>=0.5
  val prefix=id.substringBefore('_',"")
  if(prefix=="sh" || prefix=="s"){
   val t=target(p,prefix)
   val u=when(id.substringAfter('_')){
    "on"->t.copy(on=on);"freq"->t.copy(freqHz=v);"width"->t.copy(width=Deesser.Width.values()[v.toInt()]);"threshold"->t.copy(thresholdDb=v);"ratio"->t.copy(ratio=v)
    "maxReduction"->t.copy(maxReductionDb=v);"attack"->t.copy(attackMs=v);"release"->t.copy(releaseMs=v);"hold"->t.copy(holdMs=v);"knee"->t.copy(kneeDb=v)
    "detector"->t.copy(detector=Deesser.LevelDetector.values()[v.toInt()]);"programRelease"->t.copy(programRelease=on);"autoMakeup"->t.copy(autoMakeup=on)
    "mix"->t.copy(mixPct=v.toInt());"listen"->t.copy(listen=on)
    else->error("Unknown de-esser control "+id)}
   return (if(prefix=="sh")p.copy(sh=u) else p.copy(s=u)).copy(notice="")
  }
  val q=when(id){
   "mode"->p.copy(detect=Deesser.Detect.values()[v.toInt()]);"lookahead"->p.copy(lookaheadMs=v);"stereoLink"->p.copy(stereoLinkPct=v.toInt())
   "midSide"->p.copy(midSide=on);"oversample"->p.copy(oversample=on)
   else->error("Unknown de-esser control "+id)}
  return q.copy(notice="")
 }
 /** Every de-esser setting as one spoken line each, with the count first. */
 fun deesserReadAll(p:Deesser.Parameters):String = "Reading "+deesser.size+" settings. "+deesser.joinToString(". "){it.line(deesserValue(p,it.id))}+"."

 val limiter:List<ControlDef> = listOf(
  ControlDef("algorithm","Algorithm","choice","",0.0,7.0,3.0,1.0,1.0,false,"",Limiter.ALGORITHMS),
  ControlDef("ceiling","Output ceiling","number","dB",-30.0,0.0,-1.0,0.1,1.0,false,"%+.1f decibels"),
  ControlDef("truePeak","True peak limiting","switch","",0.0,1.0,1.0,1.0,1.0),
  ControlDef("lookahead","Look-ahead","number","ms",0.0,10.0,3.0,0.5,5.0,false,"%.1f milliseconds"),
  ControlDef("attack","Attack","number","ms",0.0,10.0,0.5,0.1,1.0,false,"%.1f milliseconds"),
  ControlDef("releaseMode","Release","choice","",0.0,1.0,0.0,1.0,1.0,false,"",listOf("auto","manual")),
  ControlDef("release","Release time","number","ms",10.0,1000.0,120.0,10.0,100.0,false,"%.1f milliseconds"),
  ControlDef("link","Channel link","number","%",0.0,100.0,100.0,5.0,25.0,false,"%.0f percent"),
  ControlDef("midSide","Mid and side","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("oversample","Oversampling","choice","",0.0,5.0,2.0,1.0,1.0,false,"",listOf("off","2 times","4 times","8 times","16 times","32 times")),
  ControlDef("inputGain","Input gain","number","dB",-24.0,24.0,0.0,0.5,5.0,false,"%+.1f decibels"),
  ControlDef("unity","Unity gain","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("dcFilter","DC offset filter","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("audition","Audition the limiting","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("dither","Dither","choice","",0.0,2.0,0.0,1.0,1.0,false,"",listOf("off","16 bit","24 bit")),
  ControlDef("noiseShaping","Noise shaping","switch","",0.0,1.0,0.0,1.0,1.0),
  ControlDef("mix","Mix","number","%",0.0,100.0,100.0,5.0,25.0,false,"%.0f percent")
 )
 fun limiterValue(p:Limiter.Parameters,id:String):Double = when(id){
  "algorithm"->p.algorithm.toDouble();"ceiling"->p.ceilingDb;"truePeak"->if(p.truePeak)1.0 else 0.0;"lookahead"->p.lookaheadMs;"attack"->p.attackMs
  "releaseMode"->if(p.autoRelease)0.0 else 1.0;"release"->p.releaseMs;"link"->p.linkPct.toDouble();"midSide"->if(p.midSide)1.0 else 0.0
  "oversample"->p.oversample.toDouble();"inputGain"->p.inputGainDb;"unity"->if(p.unity)1.0 else 0.0;"dcFilter"->if(p.dcFilter)1.0 else 0.0
  "audition"->if(p.audition)1.0 else 0.0;"dither"->p.dither.toDouble();"noiseShaping"->if(p.noiseShaping)1.0 else 0.0;"mix"->p.mixPct.toDouble()
  else->error("Unknown limiter control "+id)
 }
 fun withLimiter(p:Limiter.Parameters,id:String,value:Double):Limiter.Parameters {
  val d=limiter.first{it.id==id};val v=d.snap(value);val on=v>=0.5
  val q=when(id){
   "algorithm"->p.copy(algorithm=v.toInt());"ceiling"->p.copy(ceilingDb=v);"truePeak"->p.copy(truePeak=on);"lookahead"->p.copy(lookaheadMs=v);"attack"->p.copy(attackMs=v)
   "releaseMode"->p.copy(autoRelease=v<0.5);"release"->p.copy(releaseMs=v);"link"->p.copy(linkPct=v.toInt());"midSide"->p.copy(midSide=on)
   "oversample"->p.copy(oversample=v.toInt());"inputGain"->p.copy(inputGainDb=v);"unity"->p.copy(unity=on);"dcFilter"->p.copy(dcFilter=on)
   "audition"->p.copy(audition=on);"dither"->p.copy(dither=v.toInt());"noiseShaping"->p.copy(noiseShaping=on);"mix"->p.copy(mixPct=v.toInt())
   else->error("Unknown limiter control "+id)
  }
  return q.copy(notice="")
 }
 fun limiterReadAll(p:Limiter.Parameters):String = "Reading "+limiter.size+" settings. "+limiter.joinToString(". "){it.line(limiterValue(p,it.id))}+"."
}
