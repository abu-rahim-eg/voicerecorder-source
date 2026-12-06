package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class TrimAudioTest {
 private fun make(frames:Int):java.io.File{val root=java.nio.file.Files.createTempDirectory("trim").toFile();val f=java.io.File(root,"s.wav")
  java.io.RandomAccessFile(f,"rw").use{r->r.write(ByteArray(44));val b=java.nio.ByteBuffer.allocate(frames*8).order(java.nio.ByteOrder.LITTLE_ENDIAN);for(i in 0 until frames){b.putFloat(i.toFloat());b.putFloat(-i.toFloat())};r.write(b.array());WavIO.header(r,frames*8L,8000,2,32)};return f}
 @Test fun cutKeepsExactFramesStereoAndOriginal(){val f=make(10000);val before=f.readBytes();val out=java.io.File(f.parentFile,"o.wav");TrimAudio.render(f,out,TrimPlan(10000,8000,800,9200))
  val info=WavIO.read(out);assertEquals(8400L,info.dataSize/info.frameSize);assertEquals(2,info.channels);assertEquals(32,info.bits);assertEquals(8000,info.sampleRate);assertArrayEquals(before,f.readBytes())
  val b=java.nio.ByteBuffer.wrap(out.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN);val o=info.dataOffset.toInt();assertEquals(800f,b.getFloat(o),0f);assertEquals(-800f,b.getFloat(o+4),0f);assertEquals(9199f,b.getFloat(o+8*8399),0f)}
 @Test fun untouchedPlanIsIdenticalAudio(){val f=make(5000);val out=java.io.File(f.parentFile,"o.wav");TrimAudio.render(f,out,TrimPlan(5000,8000));assertArrayEquals(f.readBytes(),out.readBytes())}
 @Test fun rangeOutsideFileRefused(){val f=make(1000);try{TrimAudio.render(f,java.io.File(f.parentFile,"o.wav"),0,1001);fail()}catch(_:IllegalArgumentException){};assertFalse(java.io.File(f.parentFile,"o.wav").exists())}
 @Test fun existingOutputRefused(){val f=make(1000);val o=java.io.File(f.parentFile,"o.wav");o.writeText("x");try{TrimAudio.render(f,o,0,500);fail()}catch(_:IllegalArgumentException){};assertEquals("x",o.readText())}
}
