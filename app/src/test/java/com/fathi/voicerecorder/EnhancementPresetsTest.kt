package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files

/** A named preset must come back exactly, and a preset naming a filter this build dropped must say so and keep the rest. */
class EnhancementPresetsTest {
 private fun chain():OrderedAudioEffects{
  val added=OrderedAudioEffects().addInPlace(listOf(OrderedAudioEffects.Kind.EQ,OrderedAudioEffects.Kind.EQ))
  return added.copy(items=listOf(added.items[0],added.items[1].copy(mix=40)))
 }
 private fun raw(name:String,entries:List<Pair<String,ByteArray>>):ByteArray{
  val out=ByteArrayOutputStream()
  DataOutputStream(out).use{d->
   d.writeInt(0x454E5031);d.writeInt(1);d.writeUTF(name);d.writeInt(entries.size);d.writeBoolean(false)
   entries.forEach{(kind,bytes)->d.writeUTF(kind);d.writeInt(bytes.size);d.write(bytes)}
  }
  return out.toByteArray()
 }
 @Test fun aChainWithTwoCopiesOfTheSameFilterComesBackExactly(){
  val original=chain()
  assertEquals(2,original.items.count{it.kind==OrderedAudioEffects.Kind.EQ})
  val loaded=EnhancementPresets.decode(EnhancementPresets.encode(EnhancementPreset("Two equalizers",original)))
  assertEquals(original,loaded.chain)
  assertEquals("Two equalizers",loaded.name)
  assertTrue(loaded.complete)
  assertNull(loaded.note())
 }
 @Test fun aPresetThatNamesAFilterThisBuildDoesNotHaveKeepsTheRest(){
  val item=OrderedAudioEffects().addInPlace(listOf(OrderedAudioEffects.Kind.EQ)).items.single()
  val body=OrderedEffectsFile.encode(OrderedAudioEffects(listOf(item)))
  val loaded=EnhancementPresets.decode(raw("Old chain",listOf(OrderedAudioEffects.Kind.EQ.name to body,"OLD_ENGINE" to body)))
  assertEquals(1,loaded.chain.items.size)
  assertEquals(listOf("OLD_ENGINE"),loaded.missing)
  assertFalse(loaded.complete)
  assertTrue(loaded.note()!!.contains("OLD_ENGINE"))
 }
 @Test fun eachPresetIsItsOwnFileAndDeleteRemovesOnlyThatOne(){
  val base=Files.createTempDirectory("presets").toFile()
  EnhancementPresets.save(base,"Room",chain())
  EnhancementPresets.save(base,"Room!",chain())
  assertEquals(2,EnhancementPresets.folder(base).listFiles()!!.size)
  assertEquals(setOf("Room","Room!"),EnhancementPresets.list(base).map{it.name}.toSet())
  assertTrue(EnhancementPresets.delete(base,"Room!"))
  assertEquals(listOf("Room"),EnhancementPresets.list(base).map{it.name})
 }
 @Test fun anEmptyChainIsRefusedAndNothingIsWritten(){
  val base=Files.createTempDirectory("presets-empty").toFile()
  try{EnhancementPresets.save(base,"Nothing",OrderedAudioEffects());fail()}catch(_:IllegalArgumentException){}
  assertFalse(EnhancementPresets.folder(base).exists())
  assertTrue(EnhancementPresets.list(base).isEmpty())
 }
}
