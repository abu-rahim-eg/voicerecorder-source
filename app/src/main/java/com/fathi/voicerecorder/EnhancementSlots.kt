package com.fathi.voicerecorder

/** Disjoint numeric intervals for repeatable Normalize blocks and fixed processing stages. */
internal object EnhancementSlots {
 const val DENOISE=900
 const val ROOM=950
 const val GAPS=975
 const val CLICK=1350
 const val HUM=1400
 const val VAD=1500
 const val EQ=1900
 const val COMPRESSOR=2100
 const val SATURATION=2200
 const val DEESSER=2300
 const val GAIN=2900
 const val PEAK_MATCH=3900
 const val LIMITER=4900
 fun normalize(position: Int,index: Int): Int {
  require(position in 0..4 && index in 0..63)
  return position*1000+index+1
 }
}
