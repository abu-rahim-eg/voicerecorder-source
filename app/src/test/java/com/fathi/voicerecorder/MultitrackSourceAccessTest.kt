package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class MultitrackSourceAccessTest {
 private fun fixture():Triple<MultitrackProject,File,File> {
  val root=Files.createTempDirectory("provider-mix").toFile();val audio=File(root,"outside.wav")
  RandomAccessFile(audio,"rw").use{out->out.write(ByteArray(44));repeat(2500){out.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(out,10000,48000,1,32)}
  val p=MultitrackProject("Session",48000,listOf(MultitrackProject.Source("s","content://provider/audio/1",2500,48000,1)),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("c","s",0,2500,0)))))
  return Triple(p,root,audio)
 }
 @Test fun providerReferencesResolveAndMixWithoutLocalSourceCopies() {
  val(initial,root,audio)=fixture();val before=audio.readBytes();var opened=0;var closed=0
  val opener=MultitrackSourceAccess.Opener {ref->assertEquals("content://provider/audio/1",ref);opened++;val stream=FileInputStream(audio);DocumentWavSource(stream.channel){closed++;stream.close()}}
  val p=MultitrackSources.relink(initial,"s",initial.sources[0].reference,MultitrackSourceAccess.resolver(opener))
  val out=File(root,"master.wav");val report=MultitrackWavRender.renderWithSources(p,out,opener)
  assertEquals(2500L,report.frames);assertEquals(.25,report.samplePeak,0.0);assertEquals(opened,closed);assertTrue(opened>1)
  assertArrayEquals(before,audio.readBytes());assertEquals(setOf("outside.wav","master.wav"),root.list()!!.toSet());assertEquals(initial.sources[0].reference,p.sources[0].reference)
 }
 @Test fun providerFailureIsNotReplacedByHiddenLocalFallback() {
  val(p,root,_)=fixture();var calls=0;val out=File(root,"master.wav")
  try{MultitrackWavRender.renderWithSources(p,out,MultitrackSourceAccess.Opener{calls++;throw IOException("Provider unavailable")});fail()}catch(_:IllegalStateException){}
  assertEquals(1,calls);assertFalse(out.exists());assertEquals(1,root.list()!!.size)
 }
 @Test fun sourceReaderClosesProviderHandleEvenWhenRequestedRangeFails() {
  val(p,_,audio)=fixture();var closed=false
  val reader=MultitrackSourceAccess.reader(MultitrackSourceAccess.Opener{val stream=FileInputStream(audio);DocumentWavSource(stream.channel){closed=true;stream.close()}})
  try{reader.read(p.sources[0],Long.MAX_VALUE,1);fail()}catch(_:IllegalArgumentException){}
  assertTrue(closed)
 }
}
