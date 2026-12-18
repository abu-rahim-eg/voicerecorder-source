package com.fathi.voicerecorder
import kotlin.math.*

/** Linked microphone peak gate with hysteresis/hold, no lookahead and no time removal. */
object MicGate {
 data class Parameters(val enabled:Boolean=false,val bypass:Boolean=false,val thresholdDb:Int=-40,val hysteresisDb:Int=6,val attackMs:Int=5,val holdMs:Int=100,val releaseMs:Int=100,val attenuationDb:Int=-60,val amount:Int=100) {
  /** Each limit names itself, so a refusal says which setting is wrong instead of "failed requirement". */
  fun validate() {
   require(thresholdDb in -100..0){"The gate threshold runs from minus 100 to 0 decibels"}
   require(hysteresisDb in 0..30){"The gate hysteresis runs from 0 to 30 decibels"}
   require(attackMs in 0..500){"The gate attack runs from 0 to 500 milliseconds"}
   require(holdMs in 0..5000){"The gate hold runs from 0 to 5000 milliseconds"}
   require(releaseMs in 1..5000){"The gate release runs from 1 to 5000 milliseconds"}
   require(attenuationDb in -120..0){"The gate closes to between minus 120 and 0 decibels"}
   require(amount in 0..100){"The gate amount runs from 0 to 100 percent"}
  }
  val active get()=enabled && !bypass && amount>0
 }
 class Processor(val parameters:Parameters,val rate:Int,val channels:Int,val bits:Int) {
  private val openThreshold=10.0.pow(parameters.thresholdDb/20.0)
  private val closeThreshold=10.0.pow((parameters.thresholdDb-parameters.hysteresisDb)/20.0)
  private val closedGain=10.0.pow(parameters.attenuationDb/20.0)
  private val attack=if(parameters.attackMs==0)0.0 else exp(-1.0/(rate*parameters.attackMs/1000.0))
  private val release=exp(-1.0/(rate*parameters.releaseMs/1000.0))
  private var hold=0L;private var open=false;private var gain=closedGain
  init {parameters.validate();require(rate>0 && channels in 1..2 && bits in listOf(16,24,32))}
  private fun read(data:ByteArray,o:Int):Double=when(bits) {
   16 ->((data[o].toInt() and 255) or (data[o+1].toInt() shl 8)).toShort()/32768.0
   24 ->((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or (data[o+2].toInt() shl 16))/8388608.0
   else ->Float.fromBits((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or ((data[o+2].toInt() and 255) shl 16) or (data[o+3].toInt() shl 24)).toDouble()
  }
  fun process(data:ByteArray,length:Int) {
   val bytes=bits/8;val frame=bytes*channels;require(length in 0..data.size && length%frame==0)
   if(!parameters.active)return
   for(offset in 0 until length step frame) {
    var peak=0.0;for(c in 0 until channels) {val x=read(data,offset+c*bytes);require(x.isFinite());peak=max(peak,abs(x))}
    if(peak>=openThreshold) {open=true;hold=parameters.holdMs*rate/1000L}
    else if(open && peak>=closeThreshold)hold=parameters.holdMs*rate/1000L
    else if(open && hold>0)hold-- else open=false
    val target=if(open)1.0 else closedGain;val coefficient=if(target>gain)attack else release;gain=coefficient*gain+(1-coefficient)*target
    val applied=1+(gain-1)*parameters.amount/100.0
    for(c in 0 until channels) {
     val o=offset+c*bytes;val x=read(data,o);val y=x*applied
     val encoded=when(bits) {16 ->(y*32768).roundToInt().coerceIn(-32768,32767);24 ->(y*8388608).roundToInt().coerceIn(-8388608,8388607);else ->y.toFloat().toBits()}
     repeat(bytes) {data[o+it]=(encoded ushr(it*8)).toByte()}
    }
   }
  }
 }
}
