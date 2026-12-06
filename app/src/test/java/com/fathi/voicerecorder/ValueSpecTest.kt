package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ValueSpecTest {
 @Test fun linearStepsClampAndRound(){
  val s=ValueSpec(-30.0,30.0,0.5,3.0,0.0)
  assertEquals(0.5,s.move(0.0,1,false),1e-9);assertEquals(-3.0,s.move(0.0,-1,true),1e-9);assertEquals(30.0,s.move(29.9,1,true),1e-9);assertEquals(-30.0,s.move(-29.9,-1,true),1e-9)
  assertEquals(0.3,s.move(-0.2,1,false),1e-9);assertEquals(0.0,s.reset()!!,0.0);assertNull(ValueSpec(0.0,1.0,0.1,0.5).reset())
  assertTrue(runCatching{s.move(0.0,2,false)}.isFailure)
 }
 @Test fun logStepsMultiplyAndStayInRange(){
  val s=ValueSpec(20.0,20000.0,Math.pow(2.0,1.0/12),2.0,null,true)
  assertEquals(2000.0,s.move(1000.0,1,true),1e-6);assertEquals(500.0,s.move(1000.0,-1,true),1e-6);assertEquals(1059.463,s.move(1000.0,1,false),0.001)
  assertEquals(20000.0,s.move(15000.0,1,true),0.0);assertEquals(20.0,s.move(30.0,-1,true),0.0)
 }
 @Test fun exactValuesAreCheckedAgainstTheRange(){
  val s=ValueSpec(-60.0,12.0,1.0,6.0)
  assertEquals(-12.5,s.parse(" -12.5 ")!!,0.0);assertNull(s.parse("13"));assertNull(s.parse("abc"));assertNull(s.parse("NaN"));assertNull(s.parse(""))
  assertEquals(5.0,ValueSpec(5.0,5.0,1.0,1.0).move(5.0,1,true),0.0)
 }
 @Test fun duplicatingAFilterCopiesItAfterTheOriginal(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE,OrderedAudioEffects.Kind.DEEPFILTER))
  val first=c.items[0];val d=c.duplicate(first.id)
  assertEquals(3,d.items.size);assertEquals(first,d.items[0]);assertEquals(first.copy(id=d.items[1].id),d.items[1]);assertNotEquals(first.id,d.items[1].id);assertEquals(c.items[1],d.items[2])
  assertTrue(runCatching{c.duplicate("nope")}.isFailure)
 }
}
