package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
import java.util.concurrent.CancellationException
class MultitrackSourcesTest {
 private val hash="a".repeat(64)
 private val observed=MultitrackSources.Observed(MultitrackProject.ContentIdentity(444,hash),100,48000,1)
 private fun project(identity:MultitrackProject.ContentIdentity?=observed.identity)=MultitrackProject("Session",48000,listOf(MultitrackProject.Source("s","/recordings/original.wav",100,48000,1,identity)),emptyList())
 @Test fun statusDistinguishesReadyUnpinnedChangedFormatAndMissing() {
  fun status(p:MultitrackProject,r:MultitrackSources.Resolver)=MultitrackSources.inspect(p,r).single().status
  assertEquals(MultitrackSources.Status.READY,status(project(),MultitrackSources.Resolver{_,_->observed}))
  assertEquals(MultitrackSources.Status.UNPINNED,status(project(null),MultitrackSources.Resolver{_,_->observed}))
  assertEquals(MultitrackSources.Status.CHANGED,status(project(),MultitrackSources.Resolver{_,_->observed.copy(identity=observed.identity.copy(sha256="b".repeat(64)))}))
  assertEquals(MultitrackSources.Status.FORMAT_MISMATCH,status(project(),MultitrackSources.Resolver{_,_->observed.copy(frames=101)}))
  assertEquals(MultitrackSources.Status.MISSING,status(project(),MultitrackSources.Resolver{_,_->throw FileNotFoundException()}))
  assertEquals(MultitrackSources.Status.UNAVAILABLE,status(project(),MultitrackSources.Resolver{_,_->throw SecurityException()}))
 }
 @Test fun relinkIsExplicitPreservesTimelineAndPersistsIdentity() {
  val p=project(null);val q=MultitrackSources.relink(p,"s","content://provider/تسجيل",MultitrackSources.Resolver{ref,_->assertEquals("content://provider/تسجيل",ref);observed})
  assertEquals("/recordings/original.wav",p.sources.single().reference);assertEquals(observed.identity,q.sources.single().identity);assertEquals(p.tracks,q.tracks)
  assertEquals(q,MultitrackProjectFile.decode(MultitrackProjectFile.encode(q).inputStream()))
  try {MultitrackSources.relink(p,"s","/different",MultitrackSources.Resolver{_,_->observed.copy(rate=16000)});fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun cancellationPropagatesWithoutRelink() {
  try {MultitrackSources.inspect(project(),MultitrackSources.Resolver{_,_->throw CancellationException()});fail()}catch(_:CancellationException){}
  try {MultitrackSources.relink(project(),"s","/new",MultitrackSources.Resolver{_,_->fail();observed}){true};fail()}catch(_:CancellationException){}
 }
 @Test fun localWavInspectsInPlaceAndDetectsSameLengthChangedAudio() {
  val root=Files.createTempDirectory("project-source").toFile();val source=File(root,"تسجيل.wav")
  RandomAccessFile(source,"rw").use{it.write(ByteArray(444));WavIO.header(it,400,48000,1,32)}
  val p=MultitrackSources.relink(project(null),"s",source.absolutePath,MultitrackSources.localWav);val before=source.readBytes()
  assertEquals(MultitrackSources.Status.READY,MultitrackSources.inspect(p,MultitrackSources.localWav).single().status)
  assertArrayEquals(before,source.readBytes());assertEquals(1,root.list()!!.size)
  RandomAccessFile(source,"rw").use{it.seek(44);it.writeInt(1)}
  assertEquals(MultitrackSources.Status.CHANGED,MultitrackSources.inspect(p,MultitrackSources.localWav).single().status)
 }
 @Test fun legacyProjectLoadsWithoutInventingVerifiedIdentity() {
  val b=ByteArrayOutputStream();DataOutputStream(b).apply{writeInt(0x56524d31);writeInt(1);writeUTF("Legacy");writeInt(48000);writeDouble(0.0);writeInt(1);writeUTF("s");writeUTF("/legacy.wav");writeLong(100);writeInt(48000);writeInt(1);writeInt(0);flush()}
  val p=MultitrackProjectFile.decode(b.toByteArray().inputStream());assertNull(p.sources.single().identity)
  assertEquals(MultitrackSources.Status.UNPINNED,MultitrackSources.inspect(p,MultitrackSources.Resolver{_,_->observed}).single().status)
 }
}
