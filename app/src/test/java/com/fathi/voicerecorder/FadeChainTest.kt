package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class FadeChainTest {
 @Test fun schemaRoundTripKeepsFade(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.FADE));val i=c.items.single();val changed=c.replace(i.copy(fade=FileFade.Params(30,5000,FileFade.Curve.EQUAL_POWER)));assertEquals(changed,OrderedEffectsFile.decode(OrderedEffectsFile.encode(changed)))}
 @Test fun v5FileLoadsDefaultFade(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val bytes=OrderedEffectsFile.encode(c);val old=bytes.copyOf(bytes.size-44-245-13-4-9-16-9);old[7]=5;assertEquals(c,OrderedEffectsFile.decode(old))}
 @Test fun fadeComesAfterGainInOrder(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.FADE));assertEquals(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.FADE),c.items.map{it.kind})}
 @Test fun tooLongFadeRefused(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.FADE));try{c.replace(c.items.single().copy(fade=FileFade.Params(10001,0,FileFade.Curve.LINEAR)));fail()}catch(_:IllegalArgumentException){}}
 @Test fun floatRenderFadesFirstAndLastFramesKeepsMiddleAndStereo(){
  val root=java.nio.file.Files.createTempDirectory("fade-chain").toFile();val input=java.io.File(root,"s.wav")
  java.io.RandomAccessFile(input,"rw").use{r->r.write(ByteArray(44));val b=java.nio.ByteBuffer.allocate(8000*8).order(java.nio.ByteOrder.LITTLE_ENDIAN);repeat(8000){b.putFloat(.5f);b.putFloat(-.25f)};r.write(b.array());WavIO.header(r,8000*8L,8000,2,32)}
  val original=input.readBytes();val out=java.io.File(root,"o.wav");FadeAudio.render(input,out,FileFade.Params(20,20,FileFade.Curve.LINEAR))
  val info=WavIO.read(out);assertEquals(2,info.channels);assertEquals(8000L,info.dataSize/info.frameSize);assertEquals(32,info.bits);assertArrayEquals(original,input.readBytes())
  val b=java.nio.ByteBuffer.wrap(out.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN);val o=info.dataOffset.toInt()
  assertEquals(0f,b.getFloat(o),0f);assertEquals(.5f,b.getFloat(o+4000*8),0f);assertEquals(-.25f,b.getFloat(o+4000*8+4),0f)
  assertTrue(b.getFloat(o+8*80)<.5f);assertTrue(b.getFloat(o+8*7999)<.05f)
 }
}
