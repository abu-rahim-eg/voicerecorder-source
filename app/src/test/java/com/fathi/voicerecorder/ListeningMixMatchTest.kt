package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class ListeningMixMatchTest {
 private fun wav(file:File,values:FloatArray){RandomAccessFile(file,"rw").use{out->WavIO.header(out,values.size*4L,16000,1,32);out.seek(44);for(value in values){val bits=value.toBits();repeat(4){out.write(bits ushr(it*8))}}}}
 @Test fun listeningAttenuationMeasuresActualMixAndNeverChangesSaveOrResidual(){
  val dir=Files.createTempDirectory("listen-match").toFile()
  try{val a=File(dir,"a.wav");val b=File(dir,"b.wav");wav(a,floatArrayOf(.8f,-.8f,.4f,-.4f));wav(b,floatArrayOf(.2f,-.2f,.1f,-.1f));val beforeA=a.readBytes();val beforeB=b.readBytes()
   for(mix in listOf(0,50,100)){val gains=ListeningMixMatch.gains(a,b,mix);val expected=1f-.75f*mix/100f;assertEquals(expected,gains.first,1e-6f);assertEquals(1f,gains.second,1e-6f)
    AlignedPreviewPcm(a,b).use{pair->assertArrayEquals(pair.read(0,4,AlignedPreviewPcm.Side.REMOVED,mix),pair.read(0,4,AlignedPreviewPcm.Side.REMOVED,mix,gains.first,gains.second),0f)}
    val one=File(dir,"one$mix.wav");val two=File(dir,"two$mix.wav");AlignedPreviewPcm.save(a,b,one,mix);AlignedPreviewPcm.save(a,b,two,mix);assertArrayEquals(one.readBytes(),two.readBytes())
   };assertArrayEquals(beforeA,a.readBytes());assertArrayEquals(beforeB,b.readBytes())
  }finally{dir.deleteRecursively()}
 }
 @Test fun zeroAndCancellationAndResetAreExplicit(){val dir=Files.createTempDirectory("listen-zero").toFile();try{val a=File(dir,"a.wav");val b=File(dir,"b.wav");wav(a,floatArrayOf(0f,0f));wav(b,floatArrayOf(.1f,.2f));assertEquals(1f to 1f,ListeningMixMatch.gains(a,b,100));try{ListeningMixMatch.gains(a,b,50){true};fail()}catch(_:java.util.concurrent.CancellationException){};val previous=LiveDenoise(true,true,47,-32,LiveDenoise.Engine.WEBRTC_NSX,3);val reset=WebrtcControls.resetLive(previous);assertTrue(reset.enabled);assertEquals(previous.engine,reset.engine);assertEquals(-32,reset.suppressionDb);assertEquals(100,reset.amount);assertEquals(2,reset.policy);assertFalse(reset.bypass);assertEquals(4,WebrtcControls.policies.size)}finally{dir.deleteRecursively()}}
}
