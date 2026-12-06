package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class RenderOptionsTest {
 private fun store()=RenderOptions.Store(RenderOptions.Memory()){File("/def/Renders")}
 @Test fun defaultsAndRememberOffGivesDefaults(){
  val s=store();assertTrue(s.remember());assertEquals(RenderOptions.Choice(),s.load());assertEquals(File("/def/Renders"),s.folder());assertTrue(s.isDefaultFolder())
  s.save(RenderOptions.Choice(FrozenFileExport.Format.MP3,44100,256));assertEquals(FrozenFileExport.Format.MP3,s.load().format);assertEquals(256,s.load().quality)
  s.setRemember(false);assertEquals(RenderOptions.Choice(),s.load())
 }
 @Test fun saveIsIgnoredWhenNotRemembering(){
  val s=store();s.setRemember(false);s.save(RenderOptions.Choice(FrozenFileExport.Format.AAC,48000,192));s.setRemember(true)
  assertEquals(FrozenFileExport.Format.WAV,s.load().format)
 }
 @Test fun badQualityAndRateFallBack(){
  val c=RenderOptions.normalized(RenderOptions.Choice(FrozenFileExport.Format.MP3,12345,999))
  assertEquals(192,c.quality);assertEquals(0,c.rate)
  assertEquals(0,RenderOptions.normalized(RenderOptions.Choice(FrozenFileExport.Format.WAV,0,77)).quality)
 }
 @Test fun cyclesCoverEverything(){
  var f=RenderOptions.DEFAULT_FORMAT;val seen=mutableSetOf<FrozenFileExport.Format>()
  repeat(FrozenFileExport.Format.values().size){seen.add(f);f=RenderOptions.nextFormat(f)};assertEquals(FrozenFileExport.Format.values().size,seen.size);assertEquals(RenderOptions.DEFAULT_FORMAT,f)
  var r=0;repeat(4){r=RenderOptions.nextRate(r)};assertEquals(0,r)
  assertEquals(128,RenderOptions.nextQuality(FrozenFileExport.Format.MP3,320))
 }
 @Test fun folderChoiceValidatedAndResettable(){
  val s=store();assertThrows(IllegalArgumentException::class.java){s.setFolder("relative/x")}
  s.setFolder("/sdcard/Mine");assertEquals(File("/sdcard/Mine"),s.folder());assertFalse(s.isDefaultFolder());s.resetFolder();assertEquals(File("/def/Renders"),s.folder())
 }
 @Test fun namesAreCleanAndNeverOverwrite(){
  assertEquals("a b c",RenderOptions.cleanName("a/b:c"));assertEquals("Render",RenderOptions.cleanName("  ../ "));assertEquals("New project",RenderOptions.defaultName("Untitled project"))
  val d=java.nio.file.Files.createTempDirectory("r").toFile()
  val first=RenderOptions.target(d,"Mix","wav");first.writeText("x");val second=RenderOptions.target(d,"Mix","wav");assertEquals("Mix (2).wav",second.name);second.writeText("y")
  assertEquals("Mix (3).wav",RenderOptions.target(d,"Mix","wav").name);d.deleteRecursively()
 }
 @Test fun resetAllRestoresEverything(){
  val s=store();s.setFolder("/x/y");s.setRemember(false);s.resetAll();assertTrue(s.remember());assertTrue(s.isDefaultFolder())
 }
}
