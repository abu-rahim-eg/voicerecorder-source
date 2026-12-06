package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class FileTrimTest {
 private fun wav(frames:Int,ch:Int=2):File{val d=java.nio.file.Files.createTempDirectory("ft").toFile();val f=File(d,"rec.wav")
  val s=ShortArray(frames*ch){(it/ch).toShort()};TempoPitchJob.writeWav16(f,TempoPitchJob.Pcm(8000,ch,s));return f}
 @Test fun planForReadsLengthAndRate(){val f=wav(4000);val p=FileTrim.planFor(f);assertEquals(4000L,p.totalFrames);assertEquals(8000,p.rate)}
 @Test fun runKeepsExactRangeAndStereo(){val f=wav(4000);val p=FileTrim.planFor(f).setCutStartMs(100).setCutEndMs(50);val out=FileTrim.run(f,f.parentFile,p)!!
  TempoPitchWavReader(out).use{r->assertEquals(2,r.channels);assertEquals(p.keptFrames,r.frames);val s=r.readFrames(0,3);assertEquals(800,s[0].toInt());assertEquals(800,s[1].toInt());assertEquals(801,s[2].toInt())
   val last=r.readFrames(r.frames-1,1);assertEquals(3599,last[0].toInt())}
  assertEquals("rec_trim_100ms_50ms.wav",out.name)}
 @Test fun originalUntouchedAndSecondRunGetsNewName(){val f=wav(4000);val before=f.readBytes();val p=FileTrim.planFor(f).moveStart(100);val a=FileTrim.run(f,f.parentFile,p)!!;val b=FileTrim.run(f,f.parentFile,p)!!;assertNotEquals(a.name,b.name);assertArrayEquals(before,f.readBytes())}
 @Test fun nothingCutRefused(){val f=wav(4000);try{FileTrim.run(f,f.parentFile,FileTrim.planFor(f));fail()}catch(_:IllegalArgumentException){}}
 @Test fun changedFileRefused(){val f=wav(4000);val p=FileTrim.planFor(f).moveStart(10);val g=wav(5000);try{FileTrim.run(g,g.parentFile,p);fail()}catch(_:IllegalArgumentException){}}
 @Test fun cancelledLeavesNoFile(){val f=wav(4000);val p=FileTrim.planFor(f).moveStart(10);assertNull(FileTrim.run(f,f.parentFile,p,isCancelled={true}));assertEquals(listOf("rec.wav"),f.parentFile.list()!!.toList())}
 @Test fun readRangeClipsToFile(){val f=wav(4000);val pcm=FileTrim.readRange(f,3900L until 5000L);assertEquals(100*2,pcm.samples.size);assertEquals(3900,pcm.samples[0].toInt());assertEquals(0,FileTrim.readRange(f,5000L until 6000L).samples.size)}
 @Test fun readRangeHonoursMaxFrames(){val f=wav(4000);assertEquals(50*2,FileTrim.readRange(f,0L until 4000L,50).samples.size)}
}
