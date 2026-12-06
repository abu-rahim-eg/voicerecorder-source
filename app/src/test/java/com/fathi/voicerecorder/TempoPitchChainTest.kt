package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class TempoPitchChainTest {
 private val K=OrderedAudioEffects.Kind.TEMPO_PITCH
 private fun sine(frames:Int,amp:Float=.5f,ch:Int=2):File{val root=java.nio.file.Files.createTempDirectory("tp").toFile();val f=File(root,"s.wav")
  java.io.RandomAccessFile(f,"rw").use{r->r.write(ByteArray(44));val b=java.nio.ByteBuffer.allocate(frames*ch*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);for(i in 0 until frames){val v=(amp*Math.sin(2*Math.PI*440*i/16000.0)).toFloat();repeat(ch){b.putFloat(v)}};r.write(b.array());WavIO.header(r,frames.toLong()*ch*4,16000,ch,32)};return f}
 @Test fun schemaRoundTrip(){val c=OrderedAudioEffects().add(listOf(K));val ch=c.replace(c.items.single().copy(tempoPercent=125,pitchQuarters=-5,keepPitch=false));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))}
 @Test fun v7FileLoadsDefaults(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val b=OrderedEffectsFile.encode(c);val old=b.copyOf(b.size-44-245-13-4-9);old[7]=7;assertEquals(c,OrderedEffectsFile.decode(old))}
 @Test fun timelineChangingAndTimeEdits(){val i=OrderedAudioEffects().add(listOf(K)).items.single();assertEquals(OrderedAudioEffects.Category.TIME,K.category);assertFalse(OrderedEffectsCompatibility.preservesTimeline(i))}
 @Test fun rangeRefused(){val c=OrderedAudioEffects().add(listOf(K));for(i in listOf(c.items.single().copy(tempoPercent=49),c.items.single().copy(tempoPercent=201),c.items.single().copy(pitchQuarters=49))){try{c.replace(i);fail()}catch(_:IllegalArgumentException){}}}
 @Test fun fasterTempoShortensStereoFloatKept(){val f=sine(16000*2);val out=File(f.parentFile,"o.wav");val r=TempoPitchAudio.render(f,out,TempoPitchParams.clamped(1.25f,0f));val info=WavIO.read(out);assertEquals(32,info.bits);assertEquals(2,info.channels);val frames=info.dataSize/info.frameSize;assertEquals(r.outputFrames,frames);assertTrue("frames "+frames,frames in 24000L..27500L);assertEquals(0L,r.clippedSamples)}
 @Test fun pitchOnlyKeepsLength(){val f=sine(16000*2);val out=File(f.parentFile,"o.wav");val r=TempoPitchAudio.render(f,out,TempoPitchParams.clamped(1f,3f));assertTrue(r.outputFrames in 30000L..34000L)}
 @Test fun overFullScaleIsClippedAndCounted(){val f=sine(8000,amp=1.5f,ch=1);val out=File(f.parentFile,"o.wav");val r=TempoPitchAudio.render(f,out,TempoPitchParams.clamped(1.1f,0f));assertTrue(r.clippedSamples>0);val b=java.nio.ByteBuffer.wrap(out.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN);val info=WavIO.read(out);var peak=0f;for(i in 0 until (info.dataSize/4).toInt())peak=maxOf(peak,Math.abs(b.getFloat(info.dataOffset.toInt()+i*4)));assertTrue(peak<=1.0001f)}
 @Test fun originalUntouchedExistingOutputRefusedAndCancelLeavesNothing(){val f=sine(16000);val before=f.readBytes();val o=File(f.parentFile,"o.wav");try{TempoPitchAudio.render(f,o,TempoPitchParams.clamped(1.5f,0f),{true});fail()}catch(_:java.util.concurrent.CancellationException){};assertFalse(o.exists());assertEquals(listOf("s.wav"),f.parentFile.list()!!.toList());assertArrayEquals(before,f.readBytes());o.writeText("x");try{TempoPitchAudio.render(f,o,TempoPitchParams.clamped(1.5f,0f));fail()}catch(_:IllegalArgumentException){}}
}
