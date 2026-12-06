package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
import java.util.concurrent.CancellationException
class MultitrackWavRenderTest {
 private fun fixture(bits:Int=32):Pair<MultitrackProject,File> {
  val root=Files.createTempDirectory("mixdown").toFile();val source=File(root,"تسجيل.wav")
  RandomAccessFile(source,"rw").use {out->out.write(ByteArray(44));repeat(5001){when(bits){16->{out.write(0);out.write(64)};24->{out.write(0);out.write(0);out.write(64)};else->out.writeInt(Integer.reverseBytes(.5f.toBits()))}};if(bits==24)out.write(0);WavIO.header(out,5001L*(bits/8),48000,1,bits)}
  val initial=MultitrackProject("Session",48000,listOf(MultitrackProject.Source("s",source.absolutePath,5001,48000,1)),listOf(MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("c","s",0,5001,3),MultitrackProject.Clip("d","s",0,5001,3)),gainDb=6.020599913279624)))
  return MultitrackSources.relink(initial,"s",source.absolutePath,MultitrackSources.localWav) to root
 }
 @Test fun streamedMixPreservesSourcesAndUnclippedMasterAcrossBlockBoundaries() {
  for(bits in listOf(16,24,32)) {
   val(p,root)=fixture(bits);val source=File(p.sources[0].reference);val before=source.readBytes();val out=File(root,"master.wav")
   val report=MultitrackWavRender.render(p,out);assertEquals(5004L,report.frames);assertEquals(2.0,report.samplePeak,0.0);assertEquals(10002L,report.overrangeSamples)
   val info=WavIO.read(out);assertEquals(2,info.channels);assertEquals(32,info.bits)
   RandomAccessFile(out,"r").use {input->input.seek(info.dataOffset);repeat(10008){i->assertEquals(if(i<6)0f else 2f,Float.fromBits(Integer.reverseBytes(input.readInt())),0f)}}
   assertArrayEquals(before,source.readBytes());assertEquals(2,root.list()!!.size)
  }
 }
 @Test fun collisionAndChangedSourceCannotPublishOrOverwrite() {
  val(p,root)=fixture();val out=File(root,"out.wav").apply{writeText("existing")}
  try{MultitrackWavRender.render(p,out);fail()}catch(_:IllegalArgumentException){};assertEquals("existing",out.readText());out.delete()
  RandomAccessFile(File(p.sources[0].reference),"rw").use{it.seek(44);it.writeInt(1)}
  try{MultitrackWavRender.render(p,out);fail()}catch(_:IllegalStateException){};assertFalse(out.exists());assertFalse(root.list()!!.any{it.startsWith(".multitrack_")})
 }
 @Test fun lateDestinationAndCancellationLeaveOnlyTheirOwnFiles() {
  for(collision in listOf(false,true)) {
   val(p,root)=fixture();val out=File(root,"out.wav");val before=File(p.sources[0].reference).readBytes();var triggered=false
   try{MultitrackWavRender.render(p,out,cancelled={if(!triggered && root.list()!!.any{it.startsWith(".multitrack_")}){triggered=true;if(collision)out.writeText("external")};triggered && !collision});fail()}catch(_:CancellationException){assertFalse(collision)}catch(_:java.nio.file.FileAlreadyExistsException){assertTrue(collision)}
   assertTrue(triggered);assertFalse(root.list()!!.any{it.startsWith(".multitrack_")});assertArrayEquals(before,File(p.sources[0].reference).readBytes());if(collision)assertEquals("external",out.readText())else assertFalse(out.exists())
  }
 }
 @Test fun sourceMutationDuringRenderFailsPostVerificationWithoutPublishing() {
  val(p,root)=fixture();val out=File(root,"out.wav");var changed=false
  try{MultitrackWavRender.render(p,out,cancelled={if(!changed && root.list()!!.any{it.startsWith(".multitrack_")}){changed=true;RandomAccessFile(File(p.sources[0].reference),"rw").use{it.seek(44);it.writeInt(1)}};false});fail()}catch(_:IllegalStateException){}
  assertTrue(changed);assertFalse(out.exists());assertFalse(root.list()!!.any{it.startsWith(".multitrack_")})
 }
}
