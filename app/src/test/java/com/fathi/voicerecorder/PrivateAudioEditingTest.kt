package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

class PrivateAudioEditingTest {
 private fun wave(file:File){RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(100){out.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(out,400,48000,1,32)}}
 private fun run(action:(File,File,File)->Unit){val folder=Files.createTempDirectory("privateedit").toFile();try{val original=File(folder,"source.mp3").apply{writeText("encoded original")};val cache=File(folder,"cache").apply{mkdir()};action(folder,original,cache)}finally{folder.deleteRecursively()}}
 @Test fun decodeIsPrivateAndCloseOnlyRemovesOwnedDirectory()=run{folder,original,cache->
  val session=PrivateAudioEditing.open(original,cache,decode={_,out,_->wave(out)});val owned=session.directory
  assertTrue(session.input.canonicalPath.startsWith(cache.canonicalPath));assertArrayEquals(original.readBytes(),session.compressedCopy.readBytes());assertEquals(setOf("source.mp3","cache"),folder.list()!!.toSet())
  session.close();session.close();assertFalse(owned.exists());assertEquals("encoded original",original.readText())
 }
 @Test fun exactEncodedBytesPublishedSeparately()=run{folder,original,cache->PrivateAudioEditing.open(original,cache,decode={_,out,_->wave(out)}).use{s->
  val output=File(folder,"edited.mp3");s.export(output){out,_->out.writeText("encoded edited")};assertEquals("encoded edited",output.readText());assertEquals("encoded original",original.readText());assertEquals(setOf("decoded.wav","source.mp3"),s.directory.list()!!.toSet())
 }}
 @Test fun sourceChangedDuringEncodingRefusesPublication()=run{folder,original,cache->PrivateAudioEditing.open(original,cache,decode={_,out,_->wave(out)}).use{s->
  val output=File(folder,"edited.mp3");try{s.export(output){out,_->out.writeText("encoded edited");original.appendText(" changed")};fail()}catch(_:IllegalStateException){};assertFalse(output.exists());assertEquals(setOf("decoded.wav","source.mp3"),s.directory.list()!!.toSet())
 }}
 @Test fun failedEncoderCleansStageAndKeepsOriginal()=run{folder,original,cache->PrivateAudioEditing.open(original,cache,decode={_,out,_->wave(out)}).use{s->
  val output=File(folder,"edited.mp3");try{s.export(output){out,_->out.writeText("partial");error("encode failed")};fail()}catch(_:IllegalStateException){};assertFalse(output.exists());assertEquals(setOf("decoded.wav","source.mp3"),s.directory.list()!!.toSet());assertEquals("encoded original",original.readText())
 }}
 @Test fun decodeFailureCleansOwnedDirectory()=run{_,original,cache->try{PrivateAudioEditing.open(original,cache,decode={_,out,_->out.writeText("partial");error("codec failed")});fail()}catch(_:IllegalStateException){};assertTrue(cache.listFiles()!!.isEmpty())}
 @Test fun cancelledDecodeCleansOwnedDirectory()=run{_,original,cache->var stop=false;try{PrivateAudioEditing.open(original,cache,{stop},{_,out,_->wave(out);stop=true});fail()}catch(_:CancellationException){};assertTrue(cache.listFiles()!!.isEmpty())}
 @Test fun existingOutputNeverReplaced()=run{folder,original,cache->PrivateAudioEditing.open(original,cache,decode={_,out,_->wave(out)}).use{s->val output=File(folder,"edited.mp3").apply{writeText("keep")};try{s.export(output){out,_->out.writeText("replace")};fail()}catch(_:IllegalArgumentException){};assertEquals("keep",output.readText())}}
}
