package com.fathi.voicerecorder

/** Shared numeric path for rendered comparisons and temporary live EQ listening. */
internal object PreviewSampleMix {
 fun sample(dry:Float,wet:Float,side:AlignedPreviewPcm.Side,mix:Int,originalGain:Float=1f,processedGain:Float=1f):Float {
  require(mix in 0..100 && dry.isFinite() && wet.isFinite()) { "Invalid preview sample or mix" }
  require(originalGain.isFinite() && processedGain.isFinite() && originalGain in 0f..1f && processedGain in 0f..1f)
  val value=when(side) {
   AlignedPreviewPcm.Side.ORIGINAL -> dry*originalGain
   AlignedPreviewPcm.Side.PROCESSED -> when(mix) {
    0 -> dry*processedGain
    100 -> wet*processedGain
    else -> ((dry.toDouble()*(100-mix)+wet.toDouble()*mix)/100*processedGain).toFloat()
   }
   AlignedPreviewPcm.Side.REMOVED -> ((dry.toDouble()-wet.toDouble())*mix/100).toFloat()
  }
  require(value.isFinite()) { "Non-finite preview sample" }
  return value
 }
}
