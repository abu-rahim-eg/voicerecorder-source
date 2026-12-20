package com.fathi.voicerecorder

import kotlin.math.log10
import kotlin.math.pow

internal object Normalization {
 enum class Mode { PEAK,LUFS,LUFS_LIMITER }
 data class Request(val mode: Mode,val target: Double,val ceilingDbtp: Double?=null) {
  init {
   require(target.isFinite()) { "Enter a finite normalization target" }
   if(mode!=Mode.PEAK)require(ceilingDbtp!=null && ceilingDbtp.isFinite()) { "Enter a finite true-peak ceiling" }
   if(mode==Mode.LUFS_LIMITER)require(ceilingDbtp!! in -24.0..0.0) {"Loudness limiter ceiling must be minus 24 to 0 true peak decibels"}
  }
 }
 data class Plan(val factor: Double,val requestedGainDb: Double,val appliedGainDb: Double,val capped: Boolean)
 const val HEADROOM_DB=0.5
 fun plan(request: Request,samplePeak: Double,loudness: LoudnessWavAnalysis.Result?=null): Plan {
  require(samplePeak.isFinite() && samplePeak>=0)
  val desired=if(request.mode==Mode.PEAK) {
   require(samplePeak>0) { "Silent audio has no sample peak to normalize" }
   request.target-20*log10(samplePeak)
  } else {
   require(loudness!=null && loudness.lufs.isFinite() && loudness.truePeak.isFinite() && loudness.truePeak>0) { "Loudness units are unavailable for silence or very short audio" }
   request.target-loudness.lufs
  }
  require(desired.isFinite())
  val applied=if(request.mode==Mode.LUFS)minOf(desired,request.ceilingDbtp!!-HEADROOM_DB-loudness!!.truePeakDb) else desired
  val factor=10.0.pow(applied/20)
  require(factor.isFinite() && factor>0 && factor.toFloat().isFinite() && factor.toFloat()>0) { "Normalization gain cannot be represented safely" }
  return Plan(factor,desired,applied,applied<desired-1e-9)
 }
}
