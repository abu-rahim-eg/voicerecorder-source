package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
class CrossfadeAudioTest {
 private fun wav(root:File,name:String,frames:Int,value:(Int,Int)->Float):File{val f=File(root,name);RandomAccessFile(f,"rw").use{o->o.write(ByteArray(44));for(i in 0 until frames)for(c in 0..1)o.writeInt(Integer.reverseBytes(value(i,c).toBits()));WavIO.header(o,frames.toLong()*8,8000,2,32)};return f}
 private fun floats(f:File):FloatArray{val i=WavIO.read(f);val b=java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN);return FloatArray((i.dataSize/4).toInt()){b.getFloat(i.dataOffset.toInt()+it*4)}}
 @Test fun linearJoinIsShorterAndStereoKept(){
  val root=java.nio.file.Files.createTempDirectory("xf").toFile()
  try{val src=wav(root,"in.wav",16000){i,c->if(i<8000)(if(c==0)1f else -1f) else 0f}
   val out=File(root,"out.wav");CrossfadeAudio.render(src,out,CrossfadeAudio.Params(1000,100,false))
   val f=floats(out);assertEquals((16000-800)*2,f.size)
   assertEquals(1f,f[0],0f);assertEquals(-1f,f[1],0f);assertEquals(1f,f[(7199)*2],0f)
   for(k in 0 until 800){val g=1f-(k+1f)/801f;assertEquals(g,f[(7200+k)*2],1e-5f);assertEquals(-g,f[(7200+k)*2+1],1e-5f)}
   assertEquals(0f,f[8000*2],0f)
  }finally{root.deleteRecursively()}}
 @Test fun equalPowerKeepsPowerAndRefusesWithoutRoom(){
  val root=java.nio.file.Files.createTempDirectory("xf").toFile()
  try{val src=wav(root,"in.wav",16000){_,_->1f}
   val out=File(root,"out.wav");CrossfadeAudio.render(src,out,CrossfadeAudio.Params(1000,100,true));val f=floats(out)
   for(k in 0 until 800){val (a,b)=CrossfadeAudio.gains(k.toLong(),800,true);assertEquals(1f,a*a+b*b,1e-5f);assertEquals(a+b,f[(7200+k)*2],1e-5f)}
   for(bad in listOf(CrossfadeAudio.Params(50,100,true),CrossfadeAudio.Params(1950,100,true))){try{CrossfadeAudio.render(src,File(root,"bad"+bad.pointMs+".wav"),bad);fail()}catch(_:IllegalArgumentException){}}
  }finally{root.deleteRecursively()}}
 @Test fun chainFileKeepsCrossfadeAndOldVersionsGetDefaults(){
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.CROSSFADE));val item=chain.items.single().copy(crossfade=CrossfadeAudio.Params(2345,321,false))
  val c=chain.replace(item);val back=OrderedEffectsFile.decode(OrderedEffectsFile.encode(c))
  assertEquals(CrossfadeAudio.Params(2345,321,false),back.items.single().crossfade);assertEquals("Crossfade at a point",OrderedAudioEffects.Kind.CROSSFADE.label)
  assertFalse(QuickFilters.changesLength(OrderedAudioEffects.Kind.GAIN));assertTrue(QuickFilters.changesLength(OrderedAudioEffects.Kind.CROSSFADE))
  assertFalse(OrderedEffectsCompatibility.preservesTimeline(item));assertTrue(FilterMenuCoverage.uncovered().isEmpty())}
}
