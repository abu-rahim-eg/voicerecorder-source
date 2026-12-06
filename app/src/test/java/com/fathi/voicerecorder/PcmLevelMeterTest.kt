package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PcmLevelMeterTest {
 @Test fun pcm16BothRailsAndStereoPeak() {
  assertEquals(1.0,PcmLevelMeter.measure(byteArrayOf(0,0,0,-128),4,16,2)!!.peak,0.0)
  val v=PcmLevelMeter.measure(byteArrayOf(-1,127),2,16,1)!!
  assertEquals(32767.0/32768,v.peak,0.0);assertEquals(0f,v.fraction(-90.0)-1f,0.0001f)
 }
 @Test fun pcm24SignExtensionAndHalfScale() {
  assertEquals(1.0,PcmLevelMeter.measure(byteArrayOf(0,0,-128),3,24,1)!!.peak,0.0)
  val v=PcmLevelMeter.measure(byteArrayOf(0,0,64),3,24,1)!!
  assertEquals(0.5,v.peak,0.0);assertEquals(-6.0206,v.dbfs,0.0001)
 }
 @Test fun floatOverrangeRetainedButDisplayBounded() {
  val a=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(-1.5f).putFloat(0.2f).array()
  val v=PcmLevelMeter.measure(a,8,32,2)!!;assertEquals(1.5,v.peak,0.0);assertTrue(v.dbfs>0);assertEquals(1f,v.fraction(),0f)
 }
 @Test fun silenceAndValidByteCountIgnoreTrailingData() {
  val v=PcmLevelMeter.measure(byteArrayOf(0,0,-1,127),2,16,1)!!
  assertEquals(0.0,v.peak,0.0);assertEquals(Double.NEGATIVE_INFINITY,v.dbfs,0.0);assertEquals(0f,v.fraction(),0f)
 }
 @Test fun nonfiniteIsUnavailableNotFalseSilence() {
  for(f in listOf(Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY)) {
   val a=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(f).array()
   assertNull(PcmLevelMeter.measure(a,4,32,1))
  }
 }
 @Test fun incompleteFramesAndUnsupportedFormatsRejected() {
  for(block in listOf<()->Unit>({PcmLevelMeter.measure(ByteArray(4),3,16,1)},{PcmLevelMeter.measure(ByteArray(4),2,16,2)},{PcmLevelMeter.measure(ByteArray(4),4,8,1)})) {
   try { block();fail() } catch(_:IllegalArgumentException) {}
  }
 }
}
