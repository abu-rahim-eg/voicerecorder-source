package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

class Pcm16PreparationTest {
 private fun root()=Files.createTempDirectory("pcm16").toFile()
 private fun wave(root:File,samples:List<Float>,channels:Int=1):File=File(root,"input.wav").also{file->RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));samples.forEach{out.writeInt(Integer.reverseBytes(it.toBits()))};WavIO.header(out,samples.size*4L,44100,channels,32)}}
 private fun samples(file:File):List<Int>{val info=WavIO.read(file);return RandomAccessFile(file,"r").use{it.seek(info.dataOffset);List((info.dataSize/2).toInt()){_->java.lang.Short.reverseBytes(it.readShort()).toInt()}}}
 @Test fun preservesRateChannelsFramesAndFullScaleEndpoints(){val root=root();try{val input=wave(root,listOf(-1f,1f,-.5f,.5f,0f,0f),2);val before=input.readBytes();val output=File(root,"result.wav");val report=Pcm16Preparation.render(input,output);assertEquals(3L,report.frames);assertEquals(2,report.channels);assertEquals(44100,report.rate);assertEquals(listOf(-32768,32767,-16384,16384,0,0),samples(output));assertArrayEquals(before,input.readBytes());assertEquals(16,WavIO.read(output).bits)}finally{root.deleteRecursively()}}
 @Test fun pcm16UnityIsExact(){val root=root();try{val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));listOf(-32768,-1234,0,1234,32767).forEach{out.writeShort(java.lang.Short.reverseBytes(it.toShort()).toInt())};WavIO.header(out,10,48000,1,16)};val output=File(root,"result.wav");Pcm16Preparation.render(input,output);assertArrayEquals(input.readBytes(),output.readBytes())}finally{root.deleteRecursively()}}
 @Test fun pcm24IsExplicitlyQuantized(){val root=root();try{val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));listOf(-8388608,-4194304,0,4194304,8388607).forEach{v->repeat(3){out.write(v ushr (it*8))}};out.write(0);WavIO.header(out,15,48000,1,24)};val output=File(root,"result.wav");Pcm16Preparation.render(input,output);assertEquals(listOf(-32768,-16384,0,16384,32767),samples(output))}finally{root.deleteRecursively()}}
 @Test fun overrangeRefusedWithoutClippedPublication(){val root=root();try{val input=wave(root,listOf(1.1f));val output=File(root,"result.wav");try{Pcm16Preparation.render(input,output);fail()}catch(_:IllegalArgumentException){};assertFalse(output.exists());assertEquals(setOf("input.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
 @Test fun explicitGainMakesOverrangeRepresentable(){val root=root();try{val input=wave(root,listOf(2f));val output=File(root,"result.wav");Pcm16Preparation.render(input,output,-6.020599913279624);assertEquals(listOf(32767),samples(output))}finally{root.deleteRecursively()}}
 @Test fun nonfiniteAndPositiveGainRefused(){val root=root();try{val input=wave(root,listOf(Float.NaN));for(gain in listOf(0.0,1.0,Double.NaN)){val output=File(root,"result.wav");try{Pcm16Preparation.render(input,output,gain);fail()}catch(_:IllegalArgumentException){};assertFalse(output.exists())}}finally{root.deleteRecursively()}}
 @Test fun cancellationPublishesNothing(){val root=root();try{val input=wave(root,List(20000){.5f});val output=File(root,"result.wav");try{Pcm16Preparation.render(input,output,cancelled={true});fail()}catch(_:CancellationException){};assertFalse(output.exists());assertEquals(setOf("input.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
 @Test fun existingOutputIsNeverReplaced(){val root=root();try{val input=wave(root,listOf(.5f));val output=File(root,"result.wav").apply{writeText("keep")};try{Pcm16Preparation.render(input,output);fail()}catch(_:IllegalArgumentException){};assertEquals("keep",output.readText())}finally{root.deleteRecursively()}}
}
