package com.fathi.voicerecorder

import kotlin.math.pow

/** What a value control can do from an accessibility actions menu: small and large steps, a default, a range.
 * Linear steps add. Log steps (step and large are factors above 1) multiply, for frequency and Q. */
internal data class ValueSpec(val min:Double,val max:Double,val step:Double,val large:Double,val default:Double? = null,val log:Boolean = false,val format:(Double)->String = {String.format(java.util.Locale.US,"%.2f",it)}) {
 init{require(min<=max && step>0 && large>0)}
 /** Direction is +1 or -1. Result is always inside the range. */
 fun move(value:Double,direction:Int,big:Boolean):Double{
  require(direction==1||direction==-1)
  val s=if(big)large else step
  val raw=if(log)value*s.pow(direction.toDouble()) else value+direction*s
  return round(raw.coerceIn(min,max))
 }
 private fun round(v:Double)=Math.round(v*1_000_000.0)/1_000_000.0
 /** Typed exact value. Null when it is not a finite number or outside the range. */
 fun parse(text:String):Double?{
  val v=text.trim().toDoubleOrNull() ?: return null
  return if(v.isFinite() && v in min..max)v else null
 }
 fun reset():Double? = default?.coerceIn(min,max)
}
