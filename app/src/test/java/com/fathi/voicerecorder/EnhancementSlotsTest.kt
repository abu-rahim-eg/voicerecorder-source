package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class EnhancementSlotsTest {
 @Test fun sixtyFourNormalizersAtEveryBoundaryNeverCollideWithFixedStages() {
  val fixed=setOf(EnhancementSlots.DENOISE,EnhancementSlots.ROOM,EnhancementSlots.GAPS,EnhancementSlots.CLICK,EnhancementSlots.HUM,EnhancementSlots.VAD,EnhancementSlots.EQ,EnhancementSlots.COMPRESSOR,EnhancementSlots.SATURATION,EnhancementSlots.DEESSER,EnhancementSlots.GAIN,EnhancementSlots.PEAK_MATCH,EnhancementSlots.LIMITER)
  val slots=(0..4).flatMap {p ->(0..63).map {EnhancementSlots.normalize(p,it)}}
  assertEquals(320,slots.toSet().size);assertTrue(slots.none {it in fixed})
  assertTrue(EnhancementSlots.normalize(1,63)<EnhancementSlots.HUM)
  assertTrue(EnhancementSlots.normalize(2,63)<EnhancementSlots.COMPRESSOR)
  assertTrue(EnhancementSlots.normalize(4,63)<EnhancementSlots.LIMITER)
 }
}
