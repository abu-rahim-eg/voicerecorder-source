package com.fathi.voicerecorder

/** Native model controls, distinct from app wet mix. Bounds are app-supported ranges,
 * not a claim that upstream defines a universal optimal range. */
internal data class DeepFilterSettings(val attenuationDb:Float=100f,val postFilter:Boolean=false,val beta:Float=.02f,
 val minimumSnr:Float=-10f,val maximumErbSnr:Float=30f,val maximumDfSnr:Float=20f){
 fun validate(){
  require(attenuationDb.isFinite() && attenuationDb in 0f..100f)
  require(beta.isFinite() && beta in 0f..1f)
  require(listOf(minimumSnr,maximumErbSnr,maximumDfSnr).all{it.isFinite() && it in -100f..100f})
  require(minimumSnr<=maximumDfSnr && maximumDfSnr<=maximumErbSnr){"SNR thresholds must be minimum <= DF maximum <= ERB maximum"}
 }
}
