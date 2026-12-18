package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class ClipLoopTest {
 private fun proj(frames:Long)=MultitrackProject("p",8000,
  listOf(MultitrackProject.Source("s1","/a.wav",800000,8000,1)),
  listOf(MultitrackProject.Track("t1","Voice",listOf(MultitrackProject.Clip("c1","s1",0,frames,16000)))))
 @Test fun rangeIsTheClipSlot(){val r=ClipLoop.range(proj(24000),"c1");assertEquals(16000L,r.start);assertEquals(40000L,r.end)}
 @Test fun tooShortRefused(){assertNull(ClipLoop.rangeOrNull(proj(799),"c1"));assertNotNull(ClipLoop.rangeOrNull(proj(800),"c1"))}
 @Test fun missingClipIsNull(){assertNull(ClipLoop.rangeOrNull(proj(24000),"nope"))}
 @Test fun targetPrefersPanelThenSingleSelection(){
  assertEquals("a",ClipLoop.target("a",MultitrackEdits.Selection(clips=setOf("b"))))
  assertEquals("b",ClipLoop.target(null,MultitrackEdits.Selection(clips=setOf("b"))))
  assertNull(ClipLoop.target(null,MultitrackEdits.Selection(clips=setOf("a","b"))))
  assertNull(ClipLoop.target(null,MultitrackEdits.Selection()))}
 @Test fun spokenOnNamesTimes(){val p=proj(24000);assertTrue(ClipLoop.spokenOn(p,"c1",ClipLoop.range(p,"c1")).contains("from 2 seconds to 5 seconds"))}
}
