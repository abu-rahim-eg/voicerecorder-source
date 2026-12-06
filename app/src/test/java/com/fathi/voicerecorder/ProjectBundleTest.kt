package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class ProjectBundleTest {
 private fun dir()=java.nio.file.Files.createTempDirectory("pb").toFile()
 private fun sha(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)}
 private fun project(d:File,withIdentity:Boolean):Triple<MultitrackProject,File,File>{
  val a=File(d,"a.wav");a.writeBytes(ByteArray(3000){(it%251).toByte()});val u=File(d,"u.wav");u.writeBytes(ByteArray(2000){7})
  fun src(id:String,f:File)=MultitrackProject.Source(id,f.absolutePath,1000,48000,1,if(withIdentity)MultitrackProject.ContentIdentity(f.length(),sha(f.readBytes())) else null)
  val p=MultitrackProject("Show",48000,listOf(src("sa",a),src("su",u)),listOf(MultitrackProject.Track("t1","T1",listOf(MultitrackProject.Clip("c1","sa",0,1000,0)))))
  return Triple(p,a,u)
 }
 private val open={ref:String->File(ref).inputStream()}
 @Test fun zipRoundTripWithAudioAndUnusedLeftOut(){
  val d=dir();val (p,_,_)=project(d,true);val zip=File(d,"Show.zip")
  val r=ProjectBundle.write(p,zip,open,false);assertEquals(1,r.sourcesIncluded);assertEquals(1,r.sourcesLeftOut);assertEquals(3000L,r.audioBytes)
  val out=File(d,"x");val back=ProjectBundle.read(zip,out)
  assertEquals(1,back.sources.size);assertEquals(File(out,"sa.wav").absolutePath,back.sources[0].reference);assertEquals(3000L,File(out,"sa.wav").length())
  assertEquals(p.tracks,back.tracks);d.deleteRecursively()
 }
 @Test fun includeUnusedKeepsEverything(){
  val d=dir();val (p,_,_)=project(d,false);val zip=File(d,"S.zip")
  val r=ProjectBundle.write(p,zip,open,true);assertEquals(2,r.sourcesIncluded);assertEquals(0,r.sourcesLeftOut)
  assertEquals(2,ProjectBundle.read(zip,File(d,"y")).sources.size);d.deleteRecursively()
 }
 @Test fun neverReplacesAndLeavesNoPartialFile(){
  val d=dir();val (p,_,_)=project(d,false);val zip=File(d,"S.zip");zip.writeText("old")
  assertThrows(IllegalArgumentException::class.java){ProjectBundle.write(p,zip,open,false)};assertEquals("old",zip.readText())
  val bad={_:String->throw java.io.IOException("gone")}
  val z2=File(d,"T.zip");assertThrows(java.io.IOException::class.java){ProjectBundle.write(p,z2,bad,false)}
  assertFalse(z2.exists());assertTrue(d.listFiles()!!.none{it.name.endsWith(".part")});d.deleteRecursively()
 }
 @Test fun changedSourceIsRefused(){
  val d=dir();val (p,a,_)=project(d,true);a.writeBytes(ByteArray(3000){1})
  assertThrows(IllegalStateException::class.java){ProjectBundle.write(p,File(d,"S.zip"),open,false)};d.deleteRecursively()
 }
 @Test fun cancelStops(){
  val d=dir();val (p,_,_)=project(d,false)
  assertThrows(java.util.concurrent.CancellationException::class.java){ProjectBundle.write(p,File(d,"S.zip"),open,false){true}}
  assertFalse(File(d,"S.zip").exists());d.deleteRecursively()
 }
 @Test fun backupsKeepNewestN(){
  val d=dir();val t=File(d,"S.zip")
  for(i in 1..5){t.writeText("v"+i);if(i<5)ProjectBackups.rotate(t,3)}
  // writing v5 after rotating v4 etc: simulate each save as rotate then write
  d.listFiles()!!.forEach{it.delete()}
  for(i in 1..5){ProjectBackups.rotate(t,3);t.writeText("v"+i)}
  assertEquals("v5",t.readText());assertEquals("v4",File(t.path+".bak1").readText());assertEquals("v3",File(t.path+".bak2").readText());assertEquals("v2",File(t.path+".bak3").readText())
  assertFalse(File(t.path+".bak4").exists());assertThrows(IllegalArgumentException::class.java){ProjectBackups.rotate(t,0)};d.deleteRecursively()
 }
 @Test fun optionsDefaultsRememberAndReset(){
  val s=ProjectSaveOptions.Store(RenderOptions.Memory()){File("/def/Projects")}
  val c=s.load();assertTrue(c.zip);assertFalse(c.includeUnused);assertEquals(3,c.keep);assertFalse(c.autoSave);assertEquals(File("/def/Projects"),s.folder())
  s.save(ProjectSaveOptions.Choice(false,true,9,true,15));assertEquals(ProjectSaveOptions.Choice(false,true,9,true,15),s.load())
  s.setRemember(false);assertEquals(ProjectSaveOptions.Choice(),s.load());s.setRemember(true);s.resetChoices();assertEquals(ProjectSaveOptions.Choice(),s.load())
  assertEquals(20,ProjectSaveOptions.normalized(ProjectSaveOptions.Choice(keep=99)).keep);assertEquals("vrm",ProjectSaveOptions.extension(ProjectSaveOptions.Choice(zip=false)))
 }
 @Test fun zipSlipNamesAreRefused(){
  val d=dir();val zip=File(d,"evil.zip")
  java.util.zip.ZipOutputStream(zip.outputStream()).use{z->z.putNextEntry(java.util.zip.ZipEntry("audio/../../x.wav"));z.write(1);z.closeEntry()}
  assertThrows(IllegalArgumentException::class.java){ProjectBundle.read(zip,File(d,"o"))};assertFalse(File(d,"x.wav").exists());d.deleteRecursively()
 }
}

class ProjectSaverTest {
 private fun dir()=java.nio.file.Files.createTempDirectory("ps").toFile()
 private fun project(d:File):MultitrackProject{
  val a=File(d,"a.wav");a.writeBytes(ByteArray(500){3})
  return MultitrackProject("Untitled project",48000,listOf(MultitrackProject.Source("sa",a.absolutePath,100,48000,1)),listOf(MultitrackProject.Track("t1","T1",listOf(MultitrackProject.Clip("c1","sa",0,100,0)))))
 }
 private val open={ref:String->File(ref).inputStream()}
 @Test fun savesZipThenSameNameKeepsBackupsAndOpensBack(){
  val d=dir();val folder=File(d,"Projects");val p=project(d);val c=ProjectSaveOptions.Choice(keep=2)
  val (f1,_)=ProjectSaver.saveTo(folder,"My Show",c,p,open);assertEquals("My Show.zip",f1.name)
  ProjectSaver.saveTo(folder,"My Show",c,p,open);ProjectSaver.saveTo(folder,"My Show",c,p,open);ProjectSaver.saveTo(folder,"My Show",c,p,open)
  assertTrue(File(folder,"My Show.zip.bak1").exists());assertTrue(File(folder,"My Show.zip.bak2").exists());assertFalse(File(folder,"My Show.zip.bak3").exists())
  assertTrue(folder.listFiles()!!.none{it.name.startsWith(".save_")})
  val opened=ProjectSaver.openFile(f1);assertEquals("My Show",opened.name);assertTrue(File(opened.sources[0].reference).exists())
  assertEquals(1,ProjectSaver.list(folder).size);d.deleteRecursively()
 }
 @Test fun projectFileOnlyKeepsReferences(){
  val d=dir();val folder=File(d,"P");val p=project(d)
  val (f,r)=ProjectSaver.saveTo(folder,"Only",ProjectSaveOptions.Choice(zip=false),p,open);assertEquals("Only.vrm",f.name);assertEquals(0L,r.audioBytes)
  assertEquals(p.sources[0].reference,ProjectSaver.openFile(f).sources[0].reference);d.deleteRecursively()
 }
 @Test fun badFolderRefusedAndSummarySpoken(){
  val d=dir();assertThrows(IllegalArgumentException::class.java){ProjectSaver.saveTo(File("rel"),"x",ProjectSaveOptions.Choice(),project(d),open)}
  val (f,r)=ProjectSaver.saveTo(File(d,"Q"),"x",ProjectSaveOptions.Choice(),project(d),open)
  assertTrue(ProjectSaveOptions.summary(ProjectSaveOptions.Choice(),f,r,1).startsWith("Saved x.zip"));d.deleteRecursively()
 }
}
