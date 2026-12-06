package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.*

class FullSubNetOfflineTest {
 private fun fixture(length:Int):Pair<File,File>{val root=Files.createTempDirectory("fullsubnet").toFile();val file=File(root,"voice.wav")
  RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(length){i->out.writeInt(Integer.reverseBytes((sin(i*.13)*.3).toFloat().toBits()))};WavIO.header(out,length*4L,16000,1,32)};return file to root}
 private class Identity:FullSubNetOffline.Engine {
  var fullFrames=0;var subFrames=0
  override fun fullband(input:FloatArray,frames:Int):FloatArray{assertEquals(257*frames,input.size);assertTrue(frames in 1..32);fullFrames+=frames;return FloatArray(input.size)}
  override fun subband(input:FloatArray,frames:Int):FloatArray{assertEquals(257*frames*32,input.size);assertTrue(input.all{it.isFinite()});subFrames+=frames;val compressed=(10*tanh(.05)).toFloat();return FloatArray(257*frames*2){if(it%2==0)compressed else 0f}}
 }
 // Float32 spectrum quantization is amplified at the final Hann edge for partial hops.
 // Check absolute error20micro-units, not bit identity; learned-model parity is separate.
 @Test fun identityMaskRestoresAudioAcrossPartialAndExactHopTails(){
  for(length in listOf(257,511,512,513,8193)){
   val(input,root)=fixture(length);val original=input.readBytes();val output=File(root,"out.wav");val engine=Identity()
   FullSubNetOffline.render(input,output,engine)
   assertEquals(length/256+3,engine.fullFrames);assertEquals(engine.fullFrames,engine.subFrames)
   val a=WavIO.read(input);val b=WavIO.read(output);assertEquals(a.dataSize,b.dataSize)
   RandomAccessFile(input,"r").use{x->RandomAccessFile(output,"r").use{y->x.seek(a.dataOffset);y.seek(b.dataOffset);repeat(length){assertEquals(Float.fromBits(Integer.reverseBytes(x.readInt())),Float.fromBits(Integer.reverseBytes(y.readInt())),.00002f)}}}
   assertArrayEquals(original,input.readBytes());assertEquals(setOf(input.name,output.name),root.list()!!.toSet())
  }
 }
 @Test fun failedEngineNeverPublishesOrLeavesScratch(){
  val(input,root)=fixture(600);val output=File(root,"out.wav")
  val engine=object:FullSubNetOffline.Engine{override fun fullband(input:FloatArray,frames:Int)=error("fail");override fun subband(input:FloatArray,frames:Int)=error("unused")}
  try{FullSubNetOffline.render(input,output,engine);fail()}catch(_:IllegalStateException){}
  assertFalse(output.exists());assertEquals(setOf(input.name),root.list()!!.toSet())
 }
}
