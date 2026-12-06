package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StereoModelAdapterTest {
 private fun fixture():Pair<File,File>{val root=Files.createTempDirectory("stereomodel").toFile();val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(300){i->listOf(i/1000f,-i/1000f).forEach{out.writeInt(Integer.reverseBytes(it.toBits()))}};WavIO.header(out,2400,16000,2,32)};return root to input}
 @Test fun oppositePolarityStereoNeverAveragedToMono(){val(root,input)=fixture();try{val output=File(root,"result.wav");var calls=0;StereoModelAdapter.render(input,output){a,b,c->calls++;VerifiedAudioCopy.save(a,DraftJournal.identity(a,c),b,cancelled=c)};assertEquals(2,calls);assertArrayEquals(input.readBytes(),output.readBytes());assertEquals(2,WavIO.read(output).channels);assertEquals(setOf("input.wav","result.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
 @Test fun orderedDeepFilterZeroAttenuationPreservesStereoExactly(){val(root,raw)=fixture();try{
  // Existing fixture is 16k; write a matching 48k header without changing samples.
  RandomAccessFile(raw,"rw").use{WavIO.header(it,2400,48000,2,32)}
  var effects=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEEPFILTER));effects=effects.copy(items=effects.items.map{it.copy(deepFilter=it.deepFilter.copy(attenuationDb=0f))})
  OrderedEffectsRender.render(null,raw,root,effects).use{draft->val result=WavIO.read(draft.latest());assertEquals(2,result.channels);assertEquals(48000,result.sampleRate);assertArrayEquals(raw.readBytes(),draft.latest().readBytes())}
 }finally{root.deleteRecursively()}}
 @Test fun independentChannelOrderRetained(){val(root,input)=fixture();try{val output=File(root,"result.wav");var calls=0;StereoModelAdapter.render(input,output){a,b,c->calls++;LevelWavRender.render(a,b,if(calls==1)2.0 else 3.0,c)};val info=WavIO.read(output);RandomAccessFile(output,"r").use{it.seek(info.dataOffset+100*8);val bytes=ByteArray(8);it.readFully(bytes);val v=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);assertEquals(.2f,v.float,.000001f);assertEquals(-.3f,v.float,.000001f)}}finally{root.deleteRecursively()}}
 @Test fun changedDurationRefusesEntireStereoOutput(){val(root,input)=fixture();try{val output=File(root,"result.wav");try{StereoModelAdapter.render(input,output){a,b,_->RandomAccessFile(b,"rw").use{out->out.write(ByteArray(44));out.writeInt(0);WavIO.header(out,4,16000,1,32)}};fail()}catch(_:IllegalArgumentException){};assertFalse(output.exists());assertEquals(setOf("input.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
 @Test fun failedSecondChannelCleansAllScratch(){val(root,input)=fixture();try{val output=File(root,"result.wav");var calls=0;try{StereoModelAdapter.render(input,output){a,b,c->calls++;if(calls==2)error("channel failed");VerifiedAudioCopy.save(a,DraftJournal.identity(a,c),b,cancelled=c)};fail()}catch(_:IllegalStateException){};assertFalse(output.exists());assertEquals(setOf("input.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
 @Test fun orderedModelCompatibilityAcceptsStereoButKeepsRates(){for(kind in listOf(OrderedAudioEffects.Kind.DEEPFILTER,OrderedAudioEffects.Kind.FULLSUBNET,OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.SILERO)){val chain=OrderedAudioEffects().add(listOf(kind));val rate=if(kind==OrderedAudioEffects.Kind.DEEPFILTER)48000 else 16000;assertTrue(OrderedEffectsCompatibility.issues(chain,rate,2).isEmpty());assertTrue(OrderedEffectsCompatibility.issues(chain,44100,2).isNotEmpty())}}
}
