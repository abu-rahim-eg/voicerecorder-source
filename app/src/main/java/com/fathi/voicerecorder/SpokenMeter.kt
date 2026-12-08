package com.fathi.voicerecorder

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** On-demand spoken level of a short stretch of the mix. Samples are interleaved stereo floats. */
internal object SpokenMeter {
 const val WINDOW_SECONDS=2
 data class Level(val peakDb:Double?,val rmsDb:Double?,val clipped:Boolean,val leftPeakDb:Double?,val rightPeakDb:Double?)
 private fun db(v:Double):Double?=if(v<=1e-9)null else 20*log10(v)
 fun measure(samples:FloatArray):Level{
  var pl=0.0;var pr=0.0;var sum=0.0;var clip=false
  val frames=samples.size/2
  for(i in 0 until frames){
   val l=abs(samples[2*i].toDouble());val r=abs(samples[2*i+1].toDouble())
   if(l>pl)pl=l;if(r>pr)pr=r;sum+=l*l+r*r;if(l>=0.999||r>=0.999)clip=true
  }
  val rms=if(frames==0)0.0 else sqrt(sum/(2.0*frames))
  return Level(db(maxOf(pl,pr)),db(rms),clip,db(pl),db(pr))
 }
 private fun say(d:Double?)=if(d==null)"silence" else String.format(java.util.Locale.US,"%.1f decibels",d)
 fun describe(level:Level,seconds:Double,playheadClock:String):String{
  val head="Level at "+playheadClock+", next "+SpokenTime.positionFromMilliseconds(Math.round(seconds*1000.0))+" of audio. "
  if(level.peakDb==null)return head+"Silence."
  val parts=StringBuilder(head)
  parts.append("Peak ").append(say(level.peakDb)).append(". Average ").append(say(level.rmsDb)).append(". ")
  parts.append("Left peak ").append(say(level.leftPeakDb)).append(", right peak ").append(say(level.rightPeakDb)).append(". ")
  parts.append(if(level.clipped)"Warning: the mix reaches full scale here and may clip." else if(level.peakDb>-1.0)"Close to full scale." else "No clipping.")
  return parts.toString()
 }
}
