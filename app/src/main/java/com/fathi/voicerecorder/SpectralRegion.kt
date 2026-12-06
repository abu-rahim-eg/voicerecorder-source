package com.fathi.voicerecorder
import kotlin.math.*

/** Hop-rate, per-channel spectral-region compressor, not a sample-accurate crossover compressor. */
internal object SpectralRegion {
 enum class Mode { MUTE, LOWER, COMPRESS }
 data class Settings(val fromHz:Int=500,val toHz:Int=1500,val enabled:Boolean=true,val mode:Mode=Mode.MUTE,val amount:Int=100,val lowerDb:Double=-12.0,val thresholdDb:Double=-30.0,val ratio:Double=4.0,val attackMs:Double=10.0,val releaseMs:Double=100.0) {
  fun validate(rate:Int) {require(fromHz>=0 && toHz>fromHz && toHz<=rate/2 && amount in 0..100 && lowerDb.isFinite() && lowerDb in -120.0..0.0 && thresholdDb.isFinite() && thresholdDb in -120.0..0.0 && ratio.isFinite() && ratio in 1.0..40.0 && attackMs.isFinite() && attackMs in 0.0..2000.0 && releaseMs.isFinite() && releaseMs in 1.0..5000.0) {"Spectral region settings outside supported range"}}
 }
 class Envelope(private val p:Settings,hopMs:Double) {
  private val attack=if(p.attackMs<=0)0.0 else exp(-hopMs/p.attackMs)
  private val release=exp(-hopMs/p.releaseMs);private var reduction=0.0
  fun gain(rms:Double):Double {
   if(!p.enabled)return 1.0
   val wet=when(p.mode) {
    Mode.MUTE ->0.0
    Mode.LOWER ->10.0.pow(p.lowerDb/20)
    Mode.COMPRESS -> {
     val level=20*log10(max(1e-15,rms));val target=max(0.0,level-p.thresholdDb)*(1-1/p.ratio)
     val coefficient=if(target>reduction)attack else release;reduction=coefficient*reduction+(1-coefficient)*target
     10.0.pow(-reduction/20)
    }
   }
   return 1+(wet-1)*p.amount/100.0
  }
 }
}
