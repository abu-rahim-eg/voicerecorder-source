package com.fathi.voicerecorder

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Exact timeline adapter for qualified scalar NSx 8/16k only. Not connected to capture/UI.
 * 6ms measured peak delay compensation does not remove NS spectral/window coloration. */
internal class WebrtcPcmStream(rate:Int,private val channels:Int,private val processors:List<Processor>,private val mix:Int) {
 fun interface Processor {fun process(samples:ShortArray)}
 init {require(rate in setOf(8000,16000) && channels in 1..2 && processors.size==channels && mix in 0..100)}
 private val block=rate/100
 private val delay=rate*6/1000
 private val pending=Array(channels){ShortArray(block)}
 private val dry=Array(channels){ShortArray(block+delay+1)}
 private var pendingCount=0
 private var received=0L
 private var processed=0L
 private var emitted=0L
 private var closed=false
 fun process(bytes:ByteArray):ByteArray {
  check(!closed);require(bytes.size%(channels*2)==0)
  val out=ByteArrayOutputStream(bytes.size)
  try {
   for(i in 0 until bytes.size/(channels*2)) {
    for(c in 0 until channels){val p=(i*channels+c)*2;val value=((bytes[p].toInt() and 255) or (bytes[p+1].toInt() shl 8)).toShort();pending[c][pendingCount]=value;dry[c][(received%dry[c].size).toInt()]=value}
    received++;pendingCount++
    if(pendingCount==block)emit(out)
   }
   return out.toByteArray()
  }catch(t:Throwable){closed=true;throw t}
 }
 private fun emit(out:ByteArrayOutputStream) {
  for(c in 0 until channels)processors[c].process(pending[c])
  for(i in 0 until block){val position=processed+i-delay;if(position>=0 && position<received){check(position==emitted);for(c in 0 until channels){val a=dry[c][(position%dry[c].size).toInt()].toInt();val b=pending[c][i].toInt();val value=(a+(b-a)*mix/100.0).roundToInt().coerceIn(-32768,32767);out.write(value and 255);out.write((value ushr 8) and 255)};emitted++}}
  processed+=block;pendingCount=0;pending.forEach{it.fill(0)}
 }
 fun finish():ByteArray {
  check(!closed);closed=true
  val out=ByteArrayOutputStream((block+delay)*channels*2)
  if(pendingCount>0)emit(out)
  while(emitted<received)emit(out)
  check(emitted==received)
  return out.toByteArray()
 }
}
