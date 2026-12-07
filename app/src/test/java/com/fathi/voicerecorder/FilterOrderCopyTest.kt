package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

/** Two copies of the same filter must read as different filters: a fixed copy number in the name, the position said apart. */
class FilterOrderCopyTest {
 private fun chain():OrderedAudioEffects{
  var c=OrderedAudioEffects().addInPlace(listOf(OrderedAudioEffects.Kind.EQ))
  c=c.addInPlace(listOf(OrderedAudioEffects.Kind.COMPRESSOR))
  c=c.addInPlace(listOf(OrderedAudioEffects.Kind.EQ))
  return c
 }
 @Test fun theSecondCopyCarriesTheNumberTwo(){
  val c=chain()
  val eqs=c.items.filter{it.kind==OrderedAudioEffects.Kind.EQ}
  assertEquals(2,eqs.size)
  assertEquals("Equalizer",FilterOrder.copyLabel(c,eqs[0].id))
  assertEquals("Equalizer 2",FilterOrder.copyLabel(c,eqs[1].id))
  assertEquals("Compressor",FilterOrder.copyLabel(c,c.items.single{it.kind==OrderedAudioEffects.Kind.COMPRESSOR}.id))
 }
 @Test fun positionAndCopyNumberAreSeparate(){
  val c=chain()
  val lines=FilterOrder.numbered(c)
  assertEquals(c.items.size,lines.size)
  assertTrue(lines[0],lines[0].startsWith("1. "))
  assertTrue(lines.toString(),lines.any{it.contains("Equalizer 2")})
  val eq2=c.items.filter{it.kind==OrderedAudioEffects.Kind.EQ}[1]
  val position=FilterOrder.numberOf(c,eq2.id)
  assertTrue(lines[position-1].contains("Equalizer 2"))
  assertTrue(lines[position-1].startsWith(position.toString()+". "))
 }
 @Test fun theAddListOpensInRunningOrder(){
  val kinds=FilterOrder.orderedKinds()
  assertEquals(OrderedAudioEffects.Kind.values().size,kinds.size)
  assertEquals(kinds.sortedBy{OrderedAudioEffects.rank(it)},kinds)
 }
 @Test fun aMovedCopyKeepsItsCopyNumberWithItsSettings(){
  val c=chain()
  val eq2=c.items.filter{it.kind==OrderedAudioEffects.Kind.EQ}[1]
  val moved=FilterOrder.moveSelected(c,setOf(eq2.id),1)
  assertNotNull(moved)
  assertEquals(c.items.size,moved!!.items.size)
  assertEquals("Equalizer 2",FilterOrder.copyLabel(moved,eq2.id))
  assertEquals(moved.items.last().id,eq2.id)
  assertEquals(c.items.filter{it.kind==OrderedAudioEffects.Kind.EQ}[0].id,moved.items.first{it.kind==OrderedAudioEffects.Kind.EQ}.id)
 }
}
