package com.fathi.voicerecorder

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Fixed speech band used inside ducking only: a high-pass and a low-pass in series, per channel. The user never sees frequencies. */
internal class VoiceBand(private val rate:Int,low:Double=150.0,high:Double=3500.0) {
 private class Biquad(val b0:Double,val b1:Double,val b2:Double,val a1:Double,val a2:Double){
  val z1=DoubleArray(2);val z2=DoubleArray(2)
  fun run(x:Double,c:Int):Double{val y=b0*x+z1[c];z1[c]=b1*x-a1*y+z2[c];z2[c]=b2*x-a2*y;return y}
 }
 private fun design(freq:Double,highPass:Boolean):Biquad{
  val w=2*PI*freq/rate;val q=0.7071;val al=sin(w)/(2*q);val c=cos(w);val a0=1+al
  return if(highPass)Biquad((1+c)/2/a0,-(1+c)/a0,(1+c)/2/a0,-2*c/a0,(1-al)/a0) else Biquad((1-c)/2/a0,(1-c)/a0,(1-c)/2/a0,-2*c/a0,(1-al)/a0)
 }
 private val hp=design(minOf(low,rate*0.45),true);private val lp=design(minOf(high,rate*0.45),false)
 /** One interleaved stereo sample (c is 0 or 1). */
 fun pass(x:Float,c:Int):Float=lp.run(hp.run(x.toDouble(),c),c).toFloat()
 fun passD(x:Double,c:Int):Double=lp.run(hp.run(x,c),c)
}
