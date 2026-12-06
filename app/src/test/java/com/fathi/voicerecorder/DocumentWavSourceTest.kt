package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class DocumentWavSourceTest {
 private fun file(bits:Int):File=File(Files.createTempDirectory("document-wav").toFile(),"تسجيل.wav").also {file->RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(8){when(bits){16->{out.write(0);out.write(64)};24->{out.write(0);out.write(0);out.write(64)};else->out.writeInt(Integer.reverseBytes(.5f.toBits()))}};WavIO.header(out,8L*(bits/8),48000,1,bits)}}
 @Test fun seekableDocumentReadsAllDepthsInPlaceWithoutCopy() {
  for(bits in listOf(16,24,32)) {
   val file=file(bits);val before=file.readBytes();val stream=FileInputStream(file);stream.channel.position(7)
   assertEquals(WavIO.read(file),WavIO.read(stream.channel));assertEquals(7L,stream.channel.position())
   DocumentWavSource(stream.channel).use {source->val identity=source.identity();assertEquals(before.size.toLong(),identity.bytes);assertEquals(DraftJournal.identity(file).sha256,identity.sha256);assertArrayEquals(floatArrayOf(.5f,.5f,.5f),source.read(2,3),0f)}
   assertFalse(stream.channel.isOpen);assertArrayEquals(before,file.readBytes());assertEquals(1,file.parentFile.list()!!.size)
  }
 }
 @Test fun cancellationRestoresPositionAndInvalidRangeDoesNotRead() {
  val file=file(32);FileInputStream(file).use{input->DocumentWavSource(input.channel).use{source->input.channel.position(9);try{source.identity{true};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals(9L,input.channel.position());try{source.read(Long.MAX_VALUE,1);fail()}catch(_:IllegalArgumentException){};assertEquals(9L,input.channel.position())}}
 }
 @Test fun malformedProviderWavFailsWithoutChangingBytesOrClosingCallerChannel() {
  val file=File.createTempFile("bad-document",".wav").apply{writeBytes(ByteArray(44))};val before=file.readBytes()
  FileInputStream(file).use{input->input.channel.position(3);try{WavIO.read(input.channel);fail()}catch(_:IllegalArgumentException){};assertEquals(3L,input.channel.position());assertTrue(input.channel.isOpen)}
  assertArrayEquals(before,file.readBytes())
 }
 @Test fun headerChangeAfterOpeningCannotBePinnedWithStaleFormat(){
  val file=file(16)
  FileInputStream(file).use{input->DocumentWavSource(input.channel).use{source->
   RandomAccessFile(file,"rw").use{out->WavIO.header(out,16,24000,1,16)}
   try{source.identity();fail()}catch(_:IllegalStateException){}
   assertEquals(24000,WavIO.read(file).sampleRate)
  }}
 }

 @Test fun cancellationDuringEofProbeRestoresCallerPosition(){val f=file(16);var stop=false;try{FileInputStream(f).use{stream->
  val c=object:java.nio.channels.SeekableByteChannel by stream.channel {override fun read(buffer:java.nio.ByteBuffer):Int {val n=stream.channel.read(buffer);if(n<0)stop=true;return n}}
  DocumentWavSource(c).use{source->c.position(9);try{source.identity{stop};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals(9L,c.position());assertTrue(stop)}
 }}finally{f.parentFile.deleteRecursively()}}
}
