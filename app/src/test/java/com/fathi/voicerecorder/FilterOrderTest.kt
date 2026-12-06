package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class FilterOrderTest {
 private val K=OrderedAudioEffects.Kind.values()
 private fun chain()=OrderedAudioEffects().add(listOf(K.first{it.name=="GAIN"},K.first{it.name=="NORMALIZE"},K.first{it.name=="EQ"},K.first{it.name=="LIMITER"},K.first{it.name=="NOISE_GATE"}))
 private fun names(c:OrderedAudioEffects)=c.items.map{it.kind.name}
 @Test fun singleMoveDownAndUp(){val c=chain();val id=c.items[1].id;val d=FilterOrder.moveSelected(c,setOf(id),1)!!;assertEquals(listOf("GAIN","EQ","NORMALIZE","LIMITER","NOISE_GATE"),names(d));assertEquals(3,FilterOrder.numberOf(d,id))
  assertEquals(names(c),names(FilterOrder.moveSelected(d,setOf(id),-1)!!))}
 @Test fun severalMoveTogetherKeepRelativeOrder(){val c=chain();val ids=setOf(c.items[1].id,c.items[3].id);val up=FilterOrder.moveSelected(c,ids,-1)!!;assertEquals(listOf("NORMALIZE","GAIN","LIMITER","EQ","NOISE_GATE"),names(up))
  val down=FilterOrder.moveSelected(c,ids,1)!!;assertEquals(listOf("GAIN","EQ","NORMALIZE","NOISE_GATE","LIMITER"),names(down))}
 @Test fun adjacentSelectionMovesAsBlock(){val c=chain();val ids=setOf(c.items[2].id,c.items[3].id);assertEquals(listOf("GAIN","EQ","LIMITER","NORMALIZE","NOISE_GATE").let{listOf("GAIN","NORMALIZE","NOISE_GATE","EQ","LIMITER")},names(FilterOrder.moveSelected(c,ids,1)!!))
  assertEquals(listOf("GAIN","EQ","LIMITER","NORMALIZE","NOISE_GATE"),names(FilterOrder.moveSelected(c,ids,-1)!!))}
 @Test fun refusedAtEndsOrEmptyOrUnknown(){val c=chain();assertNull(FilterOrder.moveSelected(c,setOf(c.items.first().id),-1));assertNull(FilterOrder.moveSelected(c,setOf(c.items.last().id),1))
  assertNull(FilterOrder.moveSelected(c,emptySet(),1));assertNull(FilterOrder.moveSelected(c,setOf("nope"),1));assertNull(FilterOrder.moveSelected(c,setOf(c.items.first().id,c.items[2].id),-1))}
 @Test fun settingsSurviveAMove(){var c=chain();val g=c.items[0].copy(gainDb=-6.0);c=c.replace(g);val m=FilterOrder.moveSelected(c,setOf(g.id),1)!!;assertEquals(-6.0,m.items[1].gainDb,0.0)}
 @Test fun insertNormalizeBeforeAndAfter(){val c=chain();val eq=c.items[2].id
  val b=FilterOrder.insertNextTo(c,eq,OrderedAudioEffects.Kind.NORMALIZE,true);assertEquals(listOf("GAIN","NORMALIZE","NORMALIZE","EQ","LIMITER","NOISE_GATE"),names(b));assertEquals(4,FilterOrder.numberOf(b,eq))
  val a=FilterOrder.insertNextTo(c,eq,OrderedAudioEffects.Kind.NORMALIZE,false);assertEquals(listOf("GAIN","NORMALIZE","EQ","NORMALIZE","LIMITER","NOISE_GATE"),names(a))
  val first=FilterOrder.insertNextTo(c,c.items[0].id,OrderedAudioEffects.Kind.NORMALIZE,true);assertEquals("NORMALIZE",first.items[0].kind.name)
  val last=FilterOrder.insertNextTo(c,c.items.last().id,OrderedAudioEffects.Kind.NORMALIZE,false);assertEquals("NORMALIZE",last.items.last().kind.name)}
 @Test fun insertUnknownAnchorRefusedAndLimit64Kept(){try{FilterOrder.insertNextTo(chain(),"x",OrderedAudioEffects.Kind.NORMALIZE,true);fail()}catch(_:IllegalArgumentException){}
  val full=OrderedAudioEffects().add(List(64){OrderedAudioEffects.Kind.GAIN});try{FilterOrder.insertNextTo(full,full.items[0].id,OrderedAudioEffects.Kind.NORMALIZE,true);fail()}catch(_:IllegalArgumentException){}}
 @Test fun numberingAndAnnouncements(){val c=chain();assertEquals("1. Fixed gain",FilterOrder.numbered(c)[0]);assertEquals("3. Equalizer",FilterOrder.label(c,c.items[2].id))
  val d=FilterOrder.moveSelected(c,setOf(c.items[1].id),1)!!;assertEquals("Normalize is now number 3 of 5",FilterOrder.announceMove(d,setOf(c.items[1].id)))
  val ids=setOf(c.items[0].id,c.items[1].id);assertTrue(FilterOrder.announceMove(c,ids).startsWith("2 filters moved. Now numbers 1, 2 of 5"))
  val bp=c.replace(c.items[0].copy(bypass=true));assertEquals("1. Fixed gain, bypassed",FilterOrder.numbered(bp)[0])}
}
