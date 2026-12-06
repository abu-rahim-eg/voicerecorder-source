package com.fathi.voicerecorder
import kotlin.math.roundToInt

/** PCM16/24/float capture adapter. Snapshot is fixed for one recording. Exact neutral bypass. */
internal class EqCaptureStream(snapshot:EqSnapshot,private val channels:Int,rate:Int,private val bits:Int){
 private var closed=false
 private val width=bits/8
 private val neutral=snapshot.bypass || snapshot.outputGainDb==0f && snapshot.bands.all{it.regionAudible && !it.solo && (!it.enabled || it.type in listOf(FilterType.BELL,FilterType.LOW_SHELF,FilterType.HIGH_SHELF) && it.gainDb==0f)}
 private val stream=if(neutral)null else EqStream(snapshot,channels,rate)
 init{require(channels in 1..2 && bits in listOf(16,24,32))}
 fun process(data:ByteArray):ByteArray{check(!closed){"Capture EQ already finished"};require(data.size%(channels*width)==0);if(neutral)return data
  val samples=FloatArray(data.size/width){i->val o=i*width;when(bits){16->((data[o].toInt() and 255) or (data[o+1].toInt() shl 8)).toShort()/32768f;24->((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or (data[o+2].toInt() shl 16))/8388608f;else->Float.fromBits((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or ((data[o+2].toInt() and 255) shl 16) or (data[o+3].toInt() shl 24))}}
  return encode(stream!!.process(samples))
 }
 private fun encode(samples:FloatArray):ByteArray{val out=ByteArray(samples.size*width);for(i in samples.indices){val y=samples[i];require(y.isFinite());val v=when(bits){16->(y.coerceIn(-1f,1f)*32768).roundToInt().coerceIn(-32768,32767);24->(y.toDouble().coerceIn(-1.0,1.0)*8388608).roundToInt().coerceIn(-8388608,8388607);else->y.toBits()};repeat(width){out[i*width+it]=(v ushr (8*it)).toByte()}};return out}
 fun finish():ByteArray{if(closed)return ByteArray(0);closed=true;return stream?.let{encode(it.finish())} ?: ByteArray(0)}
}
