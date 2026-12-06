package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class PreviewSampleMixTest {
 @Test fun liveAndRenderedMixUseExactEndpointsAndFiniteIntermediate() {
  val p=AlignedPreviewPcm.Side.PROCESSED
  assertEquals(1e-8f,PreviewSampleMix.sample(.8f,1e-8f,p,100),0f)
  assertEquals(-Float.MAX_VALUE/2,PreviewSampleMix.sample(Float.MAX_VALUE,-Float.MAX_VALUE,p,75),0f)
  assertEquals(.2f,PreviewSampleMix.sample(.8f,.2f,p,0,1f,.25f),0f)
  assertEquals(.3f,PreviewSampleMix.sample(.8f,.2f,AlignedPreviewPcm.Side.REMOVED,50),1e-7f)
 }
 @Test fun nonFiniteInputsAndUnrepresentableResidualFailClosed() {
  for(side in AlignedPreviewPcm.Side.values()) for(mix in listOf(0,50,100)) {
   try {PreviewSampleMix.sample(.5f,Float.NaN,side,mix);fail()} catch(_:IllegalArgumentException) {}
   try {PreviewSampleMix.sample(Float.POSITIVE_INFINITY,.5f,side,mix);fail()} catch(_:IllegalArgumentException) {}
  }
  try {PreviewSampleMix.sample(Float.MAX_VALUE,-Float.MAX_VALUE,AlignedPreviewPcm.Side.REMOVED,100);fail()} catch(_:IllegalArgumentException) {}
 }
}
