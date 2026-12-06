package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

class AudioToolsPreparationTest {
 private fun wave(file:File,rate:Int=48000,channels:Int=2){RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(100*channels){out.writeInt(Integer.reverseBytes(.125f.toBits()))};WavIO.header(out,100L*channels*4,rate,channels,32)}}
 private fun fixture():Triple<File,File,File>{val folder=Files.createTempDirectory("tools").toFile();val source=File(folder,"source.m4a").apply{writeText("encoded source")};val root=File(folder,"cache").apply{mkdir()};return Triple(folder,source,root)}
 @Test fun preservesDecodedRateChannelsAndOriginal(){val(folder,source,root)=fixture();try{val before=source.readBytes();val result=AudioToolsPreparation.render(source,root,decode={_,out,_->wave(out)});val info=WavIO.read(result.file);assertEquals(48000,info.sampleRate);assertEquals(2,info.channels);assertEquals(source.parentFile,result.file.parentFile);assertArrayEquals(before,source.readBytes());assertTrue(root.listFiles()!!.isEmpty());assertEquals("wav",result.ext)}finally{folder.deleteRecursively()}}
 @Test fun unsupportedDecoderPublishesNothing(){val(folder,source,root)=fixture();try{try{AudioToolsPreparation.render(source,root,decode={_,_,_->error("codec unavailable")});fail()}catch(_:IllegalStateException){};assertEquals(setOf(source.name,"cache"),folder.list()!!.toSet());assertTrue(root.listFiles()!!.isEmpty())}finally{folder.deleteRecursively()}}
 @Test fun changedSourceRefusesPublication(){val(folder,source,root)=fixture();try{try{AudioToolsPreparation.render(source,root,decode={input,out,_->wave(out);input.appendText(" changed")});fail()}catch(_:IllegalStateException){};assertEquals(setOf(source.name,"cache"),folder.list()!!.toSet());assertTrue(root.listFiles()!!.isEmpty())}finally{folder.deleteRecursively()}}
 @Test fun cancellationCleansDecodedFile(){val(folder,source,root)=fixture();var stop=false;try{try{AudioToolsPreparation.render(source,root,{stop},{_,out,_->wave(out);stop=true});fail()}catch(_:CancellationException){};assertEquals(setOf(source.name,"cache"),folder.list()!!.toSet());assertTrue(root.listFiles()!!.isEmpty())}finally{folder.deleteRecursively()}}
 @Test fun rejectsMultichannelWithoutDownmix(){val(folder,source,root)=fixture();try{try{AudioToolsPreparation.render(source,root,decode={_,out,_->wave(out,48000,6)});fail()}catch(_:IllegalArgumentException){};assertEquals(setOf(source.name,"cache"),folder.list()!!.toSet());assertTrue(root.listFiles()!!.isEmpty())}finally{folder.deleteRecursively()}}
}
