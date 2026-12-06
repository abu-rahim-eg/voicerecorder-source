package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.ByteBuffer
import java.nio.ByteOrder
class Pcm24PreparationTest {
 private fun run(samples:List<Float>,channels:Int=1,action:(File,File)->Unit){val root=Files.createTempDirectory("pcm24").toFile();try{val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{o->o.write(ByteArray(44));samples.forEach{o.writeInt(Integer.reverseBytes(it.toBits()))};WavIO.header(o,samples.size*4L,48000,channels,32)};action(input,File(root,"out.wav"))}finally{root.deleteRecursively()}}
 @Test fun exactQuantizationAndOddMonoPadding()=run(listOf(-1f,0f,1f)){input,out->Pcm24Preparation.render(input,out);val info=WavIO.read(out);assertEquals(24,info.bits);assertEquals(9L,info.dataSize);assertEquals(54L,out.length());assertArrayEquals(byteArrayOf(0,0,-128,0,0,0,-1,-1,127,0),out.readBytes().copyOfRange(44,54))}
 @Test fun stereoOrderAndRatePreserved()=run(listOf(.5f,-.5f,.25f,-.25f),2){input,out->Pcm24Preparation.render(input,out);val info=WavIO.read(out);assertEquals(2,info.channels);assertEquals(48000,info.sampleRate);assertEquals(12L,info.dataSize);val bytes=out.readBytes();assertEquals(64,bytes[46].toInt());assertEquals(-64,bytes[49].toInt())}
 @Test fun overrangeAndNonfiniteRefusedWithoutPublishedPartial(){for(value in listOf(1.01f,Float.NaN,Float.POSITIVE_INFINITY))run(listOf(value)){input,out->try{Pcm24Preparation.render(input,out);fail()}catch(_:IllegalArgumentException){};assertFalse(out.exists());assertEquals(1,input.parentFile.list()!!.size)}}
 @Test fun existingDestinationUnchanged()=run(listOf(.5f)){input,out->out.writeText("keep");try{Pcm24Preparation.render(input,out);fail()}catch(_:IllegalArgumentException){};assertEquals("keep",out.readText())}
 @Test fun cancellationCleansPartial()=run(listOf(.5f)){input,out->try{Pcm24Preparation.render(input,out){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertFalse(out.exists());assertEquals(1,input.parentFile.list()!!.size)}
 @Test fun pcm24ReexportPreservesIntegerSamplesExactly()=run(listOf(.5f,-.25f,1f)){input,out->Pcm24Preparation.render(input,out);val again=File(out.parentFile,"again.wav");Pcm24Preparation.render(out,again);assertArrayEquals(out.readBytes(),again.readBytes())}
 @Test fun pcm16To24ShiftsExactly()=run(listOf(.5f)){input,out->val pcm=File(out.parentFile,"pcm16.wav");Pcm16Preparation.render(input,pcm);Pcm24Preparation.render(pcm,out);assertArrayEquals(byteArrayOf(0,0,64),out.readBytes().copyOfRange(44,47))}
}
