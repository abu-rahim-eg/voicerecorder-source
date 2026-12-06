package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
class BalanceAudioTest {
 private val K=OrderedAudioEffects.Kind.BALANCE
 private fun wav(frames:Int,ch:Int,l:Float=.5f,r:Float=-.25f):File{val root=java.nio.file.Files.createTempDirectory("bal").toFile();val f=File(root,"s.wav")
  java.io.RandomAccessFile(f,"rw").use{raf->raf.write(ByteArray(44));val b=ByteBuffer.allocate(frames*ch*4).order(ByteOrder.LITTLE_ENDIAN)
   repeat(frames){b.putFloat(l);if(ch==2)b.putFloat(r)};raf.write(b.array());WavIO.header(raf,frames.toLong()*ch*4,16000,ch,32)}
  return f}
 private fun read(f:File):FloatArray{val info=WavIO.read(f);val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);return FloatArray((info.dataSize/4).toInt()){b.getFloat(info.dataOffset.toInt()+it*4)}}
 @Test fun lawMatchesTrackBalance(){assertEquals(1.0,BalanceAudio.leftGain(0),0.0);assertEquals(1.0,BalanceAudio.rightGain(0),0.0)
  assertEquals(0.7,BalanceAudio.leftGain(30),1e-12);assertEquals(1.0,BalanceAudio.rightGain(30),0.0)
  assertEquals(0.0,BalanceAudio.rightGain(-100),1e-12);assertEquals(1.0,BalanceAudio.leftGain(-100),0.0)}
 @Test fun spokenForm(){assertEquals("center",BalanceAudio.describe(0));assertEquals("30 percent left",BalanceAudio.describe(-30));assertEquals("100 percent right",BalanceAudio.describe(100))}
 @Test fun rightBalanceQuietsLeftOnly(){val f=wav(100,2);val o=File(f.parentFile,"o.wav");BalanceAudio.render(f,o,50);val s=read(o);assertEquals(2,WavIO.read(o).channels);assertEquals(32,WavIO.read(o).bits)
  assertEquals(.25f,s[0],1e-6f);assertEquals(-.25f,s[1],1e-6f);assertEquals(200,s.size)}
 @Test fun leftBalanceQuietsRightOnly(){val f=wav(10,2);val o=File(f.parentFile,"o.wav");BalanceAudio.render(f,o,-100);val s=read(o);assertEquals(.5f,s[0],1e-6f);assertEquals(0f,s[1],1e-6f)}
 @Test fun centerIsBitExact(){val f=wav(64,2);val o=File(f.parentFile,"o.wav");BalanceAudio.render(f,o,0);assertArrayEquals(read(f),read(o),0f)}
 @Test fun monoRefusedAndOutOfRangeRefused(){val f=wav(10,1);try{BalanceAudio.render(f,File(f.parentFile,"o.wav"),10);fail()}catch(_:IllegalArgumentException){}
  val s=wav(10,2);try{BalanceAudio.render(s,File(s.parentFile,"o2.wav"),101);fail()}catch(_:IllegalArgumentException){}}
 @Test fun originalUntouchedExistingOutputRefusedCancelLeavesNothing(){val f=wav(1000,2);val before=f.readBytes();val o=File(f.parentFile,"o.wav")
  try{BalanceAudio.render(f,o,10,{true});fail()}catch(_:java.util.concurrent.CancellationException){}
  assertFalse(o.exists());assertTrue(f.parentFile.listFiles()!!.none{it.name.endsWith(".part")});assertArrayEquals(before,f.readBytes())
  BalanceAudio.render(f,o,10);try{BalanceAudio.render(f,o,10);fail()}catch(_:IllegalArgumentException){}}
 @Test fun schemaRoundTripAndRange(){val c=OrderedAudioEffects().add(listOf(K));val ch=c.replace(c.items.single().copy(balancePercent=-37));assertEquals(ch,OrderedEffectsFile.decode(OrderedEffectsFile.encode(ch)))
  for(v in listOf(-101,101)){try{c.replace(c.items.single().copy(balancePercent=v));fail()}catch(_:IllegalArgumentException){}}}
 @Test fun v8FileLoadsCenter(){val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val b=OrderedEffectsFile.encode(c);val old=b.copyOf(b.size-44-245-4-13);old[7]=8;assertEquals(c,OrderedEffectsFile.decode(old))}
 @Test fun monoSourceWithBalanceIsReportedStereoSourceIsFine(){val c=OrderedAudioEffects().add(listOf(K));val on=c.replace(c.items.single().copy(balancePercent=20))
  assertTrue(OrderedEffectsCompatibility.issues(on,16000,1).single().contains("stereo"));assertTrue(OrderedEffectsCompatibility.issues(on,16000,2).isEmpty());assertTrue(OrderedEffectsCompatibility.issues(c,16000,1).isEmpty())}
 @Test fun keepsTimelineAndNeedsNoWetMix(){val i=OrderedAudioEffects().add(listOf(K)).items.single();assertTrue(OrderedEffectsCompatibility.preservesTimeline(i));assertEquals(OrderedAudioEffects.Category.LEVEL,K.category);assertTrue(K in FilterMenuCoverage.named)}
}
