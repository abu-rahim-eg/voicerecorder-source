package com.fathi.voicerecorder

import kotlin.math.*

/** A2 measurement contract: all 20ms windows participate, no VAD/percentiles or saved audio. */
internal class CaptureRangeMeasurement(val rate:Int,val channels:Int,val bits:Int) {
 private val frame=channels*(bits/8)
 private val pending=ByteArray(maxOf(1,rate/50)*frame)
 private var filled=0;private var frames=0L;private var low=Double.POSITIVE_INFINITY;private var high=Double.NEGATIVE_INFINITY
 init {require(rate in 8000..192000 && channels in 1..2 && bits in listOf(16,24,32))}
 fun add(data:ByteArray,count:Int=data.size){require(count in 0..data.size && count%frame==0);var at=0
  while(at<count){val n=minOf(pending.size-filled,count-at);data.copyInto(pending,filled,at,at+n);filled+=n;at+=n;if(filled==pending.size)measure()}}
 private fun measure(){val db=PcmRms.dbfs(pending,filled,bits,channels).coerceAtLeast(-300.0);low=min(low,db);high=max(high,db);frames+=filled/frame;filled=0}
 data class Result(val lower:Int,val upper:Int,val measuredLow:Double,val measuredHigh:Double)
 fun finish():Result? {if(filled>0)measure();if(frames<rate || high< -60 || !low.isFinite() || !high.isFinite())return null
  val lower=floor(low-3).toInt().coerceIn(-60,-1);val upper=ceil(high+3).toInt().coerceIn(lower+1,0);return Result(lower,upper,low,high)}
}
