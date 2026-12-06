package com.fathi.voicerecorder

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** PCM16 capture adapter. Fixed20ms blocks, one block algorithm delay trimmed, exact dry alignment.
 * Owns no native states: caller closes them after finish. Not proof of realtime device speed. */
internal class SpeexCaptureStream(private val rate:Int,private val channels:Int,private val processors:List<SpeexAudio.Processor>,private val amount:Int) {
 init {require(rate in SpeexAudio.rates && channels in 1..2 && processors.size==channels && amount in 0..100)}
 private val block=rate/50
 private val pending=Array(channels){ShortArray(block)}
 private val dry=Array(channels){ShortArray(block)}
 private var pendingFrames=0
 private var dryFrames=0
 private var closed=false
 fun process(bytes:ByteArray):ByteArray {
  check(!closed);require(bytes.size%(channels*2)==0) {"Unaligned Speex capture PCM16"}
  val output=ByteArrayOutputStream(bytes.size+block*channels*2)
  try {
  for(frame in 0 until bytes.size/(channels*2)) {
   for(c in 0 until channels) {val o=(frame*channels+c)*2;pending[c][pendingFrames]=((bytes[o].toInt() and 255) or (bytes[o+1].toInt() shl 8)).toShort()}
   pendingFrames++
   if(pendingFrames==block)emit(pendingFrames,output)
  }
  return output.toByteArray()
  } catch(e:Exception) {closed=true;throw e}
 }
 private fun emit(valid:Int,output:ByteArrayOutputStream) {
  val nextDry=Array(channels){pending[it].copyOf()}
  for(c in 0 until channels)processors[c].process(pending[c])
  for(i in 0 until dryFrames)for(c in 0 until channels) {
   val a=dry[c][i].toInt();val b=pending[c][i].toInt()
   val value=(a+(b-a)*amount/100.0).roundToInt().coerceIn(-32768,32767)
   output.write(value and 255);output.write((value ushr 8) and 255)
  }
  for(c in 0 until channels){System.arraycopy(nextDry[c],0,dry[c],0,block);pending[c].fill(0)}
  dryFrames=valid;pendingFrames=0
 }
 fun finish():ByteArray {
  check(!closed);closed=true
  val output=ByteArrayOutputStream((block+pendingFrames)*channels*2)
  if(pendingFrames>0)emit(pendingFrames,output)
  if(dryFrames>0)emit(0,output)
  return output.toByteArray()
 }
}
