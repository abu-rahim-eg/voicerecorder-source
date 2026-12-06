package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class FileCrossfadeTest {
 private fun wav(frames:Int,ch:Int=2,value:(Int)->Short={ (it%1000).toShort() }):File{val d=java.nio.file.Files.createTempDirectory("xf").toFile();val f=File(d,"rec.wav")
  TempoPitchJob.writeWav16(f,TempoPitchJob.Pcm(8000,ch,ShortArray(frames*ch){value(it/ch)}));return f}
 private fun p(total:Long=8000,point:Long=4000,len:Long=800,c:CrossfadePlan.Curve=CrossfadePlan.Curve.EQUAL_POWER)=CrossfadePlan(total,8000,point,len,c)
 @Test fun fileGetsShorterByTheFadeLength(){assertEquals(7200L,p().outputFrames);assertEquals(100L,p().lengthMs);assertEquals(3200L until 4000L,p().joinInOutput)}
 @Test fun refusesTooLittleAudioOnEitherSide(){for(a in listOf(Triple(8000L,500L,800L),Triple(8000L,7500L,800L),Triple(8000L,4000L,0L)))try{CrossfadePlan(a.first,8000,a.second,a.third);fail()}catch(_:IllegalArgumentException){}}
 @Test fun maxLengthIsTheShorterSide(){assertEquals(500L,CrossfadePlan.maxLengthFrames(8000,500));assertEquals(500L,CrossfadePlan.maxLengthFrames(8000,7500))}
 @Test fun equalPowerKeepsPowerAndLinearKeepsSum(){val e=p(len=1000);for(i in listOf(0L,300L,999L)){val(a,b)=e.gains(i);assertEquals(1.0,(a*a+b*b).toDouble(),1e-5)};val l=p(len=1000,c=CrossfadePlan.Curve.LINEAR);for(i in listOf(0L,300L,999L)){val(a,b)=l.gains(i);assertEquals(1.0,(a+b).toDouble(),1e-5)}}
 @Test fun gainsStartNearBeforeEndNearAfter(){val(a0,b0)=p().gains(0);assertTrue(a0>.99f&&b0<.02f);val(a1,b1)=p().gains(799);assertTrue(a1<.02f&&b1>.99f)}
 @Test fun mixOfIdenticalMonoLinearIsIdentity(){val l=p(len=100,c=CrossfadePlan.Curve.LINEAR);val s=ShortArray(100){1000};val m=l.mix(s,s,1);for(x in m)assertTrue(Math.abs(x-1000)<=1)}
 @Test fun mixClipsInsteadOfWrapping(){val e=p(len=10,c=CrossfadePlan.Curve.EQUAL_POWER);val s=ShortArray(10){32767};val m=e.mix(s,s,1);for(x in m)assertTrue(x>0)}
 @Test fun runWritesShorterFileKeepingOutsidesExactStereo(){val f=wav(8000);val before=f.readBytes();val plan=p();val out=FileCrossfade.run(f,f.parentFile,plan)!!
  TempoPitchWavReader(out).use{r->assertEquals(2,r.channels);assertEquals(7200L,r.frames);val a=r.readFrames(0,2);assertEquals(0,a[0].toInt());assertEquals(0,a[1].toInt());val head=r.readFrames(3199,1);assertEquals(199,head[0].toInt())
   val tail=r.readFrames(4000,1);assertEquals((4800%1000).toShort(),tail[0])}
  assertArrayEquals(before,f.readBytes());assertEquals("rec_xfade_100ms_at_500ms.wav",out.name)}
 @Test fun joinBlendsTheTwoSides(){val f=wav(8000,1){if(it<4000)10000 else -10000};val out=FileCrossfade.run(f,f.parentFile,p(c=CrossfadePlan.Curve.LINEAR))!!
  TempoPitchWavReader(out).use{r->val j=r.readFrames(3200,800);assertTrue(j[0]>9000);assertTrue(j[799]<-9000);assertTrue(Math.abs(j[400].toInt())<300)}}
 @Test fun cancelLeavesNoFileAndChangedFileRefused(){val f=wav(8000);assertNull(FileCrossfade.run(f,f.parentFile,p(),isCancelled={true}));assertEquals(listOf("rec.wav"),f.parentFile.list()!!.toList());val g=wav(9000);try{FileCrossfade.run(g,g.parentFile,p());fail()}catch(_:IllegalArgumentException){}}
 @Test fun previewHasThreeSecondsEachSideClippedAtEdges(){val f=wav(8000*10);val plan=CrossfadePlan(80000,8000,40000,800);val pcm=FileCrossfade.preview(f,plan);assertEquals((3*8000+800+3*8000)*2,pcm.samples.size)
  val near=CrossfadePlan(80000,8000,1000,800);assertEquals((200+800+24000)*2,FileCrossfade.preview(f,near).samples.size)}
}
