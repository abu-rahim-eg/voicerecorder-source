package com.fathi.voicerecorder

import java.io.*
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class ChannelPositionCleanupTest {
 private class Channel(private val inner:SeekableByteChannel):SeekableByteChannel by inner {
  var restorePosition=7L
  var failRestore=false
  val failure=IOException("restore failed")
  override fun position(newPosition:Long):SeekableByteChannel {if(failRestore && newPosition==restorePosition)throw failure;inner.position(newPosition);return this}
 }
 @Test fun parseFailureRemainsPrimaryWhenRestoreAlsoFails(){
  val f=File.createTempFile("bad-wav-cleanup",".wav").apply{writeBytes(ByteArray(44))}
  try{FileInputStream(f).use{stream->val c=Channel(stream.channel);c.position(7);c.failRestore=true
   try{WavIO.read(c);fail()}catch(e:IllegalArgumentException){assertEquals(1,e.suppressed.size);assertSame(c.failure,e.suppressed[0])};assertTrue(c.isOpen)
  }}finally{f.delete()}
 }
 private fun valid():File=Files.createTempFile("wav-cleanup",".wav").toFile().also{f->RandomAccessFile(f,"rw").use{out->out.write(ByteArray(46));WavIO.header(out,2,48000,1,16)}}
 @Test fun successfulParseStillSurfacesRestoreFailure(){val f=valid();try{FileInputStream(f).use{stream->val c=Channel(stream.channel);c.position(7);c.failRestore=true;try{WavIO.read(c);fail()}catch(e:IOException){assertSame(c.failure,e)};assertTrue(c.isOpen)}}finally{f.delete()}}
 @Test fun identityCancellationRemainsPrimaryWhenRestoreAlsoFails(){val f=valid();try{FileInputStream(f).use{stream->val c=Channel(stream.channel);DocumentWavSource(c).use{source->c.position(9);c.restorePosition=9
  try{source.identity{c.failRestore=true;true};fail()}catch(e:java.util.concurrent.CancellationException){assertEquals(1,e.suppressed.size);assertSame(c.failure,e.suppressed[0])}
 }}}finally{f.delete()}}
}
