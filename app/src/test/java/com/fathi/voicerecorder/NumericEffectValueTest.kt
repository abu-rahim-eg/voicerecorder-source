package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class NumericEffectValueTest {
 @Test fun checkedDecimalInputUsesActualRange() {
  assertEquals(440.25f,NumericEffectValue.parse("440.25",20f,20000f)!!,0f)
  assertEquals(-2.5f,NumericEffectValue.parse(" -2.5 ",-24f,24f)!!,0f)
  for(text in listOf("NaN","Infinity","1e6","24.1","--2","1,5","",".5","0x20")) assertNull(text,NumericEffectValue.parse(text,-24f,24f))
  assertNull(NumericEffectValue.parse("1".repeat(100),-24f,24f))
 }
 @Test fun repeatStepsAreClampedWithoutAccumulatingBinaryRounding() {
  var q=.1f;repeat(90) { q=NumericEffectValue.step(q,.01f,.1f,10f) };assertEquals(1f,q,0f)
  assertEquals(10f,NumericEffectValue.step(9.999f,.01f,.1f,10f),0f)
  assertEquals(-24f,NumericEffectValue.step(-24f,-.5f,-24f,24f),0f)
 }
}
