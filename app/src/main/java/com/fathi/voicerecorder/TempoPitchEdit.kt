package com.fathi.voicerecorder

import java.util.Locale

/** Speed and pitch for a clip or a track, kept as ONE tempo and pitch filter in its filter list.
 * Linked means tape style: speed moves the pitch and the pitch field is ignored. Unlinked keeps pitch separate from speed. */
internal object TempoPitchEdit {
 data class State(val speedPercent:Int=100,val pitchQuarters:Int=0,val linked:Boolean=false){
  val isIdentity:Boolean get()=speedPercent==100 && (linked || pitchQuarters==0)
  val pitchSemitones:Double get()=pitchQuarters/4.0
 }
 private fun isTp(i:OrderedAudioEffects.Item)=i.kind==OrderedAudioEffects.Kind.TEMPO_PITCH
 fun get(e:OrderedAudioEffects?):State{
  val i=e?.items?.firstOrNull{isTp(it)} ?: return State()
  return State(i.tempoPercent,if(i.keepPitch)i.pitchQuarters else 0,!i.keepPitch)
 }
 fun semitonesToQuarters(semitones:Double):Int{require(semitones.isFinite() && semitones in -12.0..12.0){"Pitch must be between minus 12 and 12 semitones"};return Math.round(semitones*4).toInt()}
 /** New filter list with the speed and pitch stage set. Identity removes the stage. */
 fun set(e:OrderedAudioEffects?,s:State):OrderedAudioEffects{
  require(s.speedPercent in 50..200){"Speed must be between 50 and 200 percent"}
  require(s.pitchQuarters in PitchSteps.MIN..PitchSteps.MAX){"Pitch must be between minus 12 and 12 semitones"}
  val base=e ?: OrderedAudioEffects()
  val existing=base.items.firstOrNull{isTp(it)}
  if(s.isIdentity)return base.copy(items=base.items.filterNot{isTp(it)})
  val item=(existing ?: OrderedAudioEffects.Item("f"+java.util.UUID.randomUUID().toString().replace("-",""),OrderedAudioEffects.Kind.TEMPO_PITCH))
   .copy(tempoPercent=s.speedPercent,pitchQuarters=if(s.linked)0 else s.pitchQuarters,keepPitch=!s.linked)
  return base.copy(items=if(existing==null)base.items+item else base.items.map{if(it.id==item.id)item else it})
 }
 /** Rendered length in frames after the speed change. */
 fun renderedFrames(frames:Long,speedPercent:Int):Long=Math.max(1L,Math.round(frames*100.0/speedPercent))
 /** Shift for the clips after this one so the gap matches the rendered length. Negative closes a gap. */
 fun roomDelta(clipPosition:Long,renderedFrames:Long,nextStart:Long):Long=clipPosition+renderedFrames-nextStart
 fun describe(s:State,frames:Long,rate:Int):String{
  val len=String.format(Locale.US,"%.3f",renderedFrames(frames,s.speedPercent).toDouble()/rate)
  val pitch=if(s.linked)"pitch follows speed (linked)" else "pitch "+String.format(Locale.US,"%.2f",s.pitchSemitones)+" semitones (separate)"
  return "Speed "+s.speedPercent+" percent, "+pitch+". Rendered length "+len+" seconds"
 }
}
