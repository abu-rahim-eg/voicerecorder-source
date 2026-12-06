package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class NoiseTemplatesTest {
 private fun root():File=java.nio.file.Files.createTempDirectory("nt").toFile()
 @Test fun startersBuildAndNamesAreFixed(){
  assertTrue(NoiseTemplates.STARTERS.any{it.name=="Room hiss"})
  for(s in NoiseTemplates.STARTERS){val t=NoiseTemplates.starter(s.name);assertEquals(s.kinds,t.items.map{it.kind})}
 }
 @Test fun saveListLoadDeleteRoundTrip(){
  val r=root();val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.HUM,OrderedAudioEffects.Kind.NOISE_GATE))
  NoiseTemplates.save(r,"My hiss",chain)
  assertEquals(listOf("My hiss"),NoiseTemplates.list(r))
  assertEquals(listOf(OrderedAudioEffects.Kind.HUM,OrderedAudioEffects.Kind.NOISE_GATE),NoiseTemplates.load(r,"My hiss").items.map{it.kind})
  assertTrue(NoiseTemplates.delete(r,"My hiss"));assertTrue(NoiseTemplates.list(r).isEmpty())
  assertTrue(runCatching{NoiseTemplates.load(r,"My hiss")}.isFailure)
 }
 @Test fun refusesEmptyListStarterNameAndBlankName(){
  val r=root();val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.HUM))
  assertTrue(runCatching{NoiseTemplates.save(r,"x",OrderedAudioEffects())}.isFailure)
  assertTrue(runCatching{NoiseTemplates.save(r,"room hiss",chain)}.isFailure)
  assertTrue(runCatching{NoiseTemplates.save(r,"  ",chain)}.isFailure)
 }
 @Test fun addToAppendsWithNewIdsAndKeepsExisting(){
  val base=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.EQ))
  val t=NoiseTemplates.starter("Room hiss");val q=NoiseTemplates.addTo(base,t)
  assertEquals(3,q.items.size);assertEquals(base.items[0],q.items[0]);assertEquals(3,q.items.map{it.id}.distinct().size)
  assertTrue(t.items.none{a->q.items.any{it.id==a.id}})
  val again=NoiseTemplates.addTo(q,t);assertEquals(5,again.items.size)
 }
 @Test fun addToRefusesMoreThan64(){
  var c=OrderedAudioEffects();repeat(32){c=c.add(listOf(OrderedAudioEffects.Kind.HUM,OrderedAudioEffects.Kind.CLICK))}
  assertEquals(64,c.items.size)
  assertTrue(runCatching{NoiseTemplates.addTo(c,NoiseTemplates.starter("Mains hum"))}.isFailure)
 }
}
