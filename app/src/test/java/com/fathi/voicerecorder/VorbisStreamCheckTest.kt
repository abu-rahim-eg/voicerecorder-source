package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
class VorbisStreamCheckTest {
 private fun fixture(name:String):File{val f=Files.createTempFile("vorbis-check",".ogg").toFile();javaClass.getResourceAsStream("/vorbis/$name.ogg")!!.use{input->f.outputStream().use{input.copyTo(it)}};return f}
 @Test fun genuineHostMonoAndStereoMatchIdentityAndFrames(){for((name,ch) in listOf("mono" to 1,"stereo" to 2)){val f=fixture(name);try{VorbisStreamCheck.verify(f,48000,ch,48000)}finally{f.delete()}}}
 @Test fun wrongCodecShapeDurationAndTruncationRejected(){val f=fixture("stereo");try{for((rate,ch,frames) in listOf(Triple(44100,2,48000L),Triple(48000,1,48000L),Triple(48000,2,47000L))){try{VorbisStreamCheck.verify(f,rate,ch,frames);fail()}catch(_:IllegalStateException){}};val bytes=f.readBytes();f.writeBytes(bytes.copyOf(bytes.size-1));try{VorbisStreamCheck.verify(f,48000,2,48000);fail()}catch(_:java.io.EOFException){}}finally{f.delete()}}
 @Test fun damagedPageChecksumRejected(){val f=fixture("mono");try{val bytes=f.readBytes();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();f.writeBytes(bytes);try{VorbisStreamCheck.verify(f,48000,1,48000);fail()}catch(_:IllegalStateException){}}finally{f.delete()}}
}
