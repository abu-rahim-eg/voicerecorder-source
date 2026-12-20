package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class ExportConversionNoticeTest {
 @Test fun unchangedStereoFloatStatesNoDownmix(){val s=ExportConversionNotice.describe(FrozenFileExport.Format.WAV,48000,48000,2,0);assertTrue(s.contains("stays 48 kilohertz"));assertTrue(s.contains("No downmix"));assertTrue(s.contains("32-bit float"))}
 @Test fun changedRateAndIntegerPrecisionAreExplicit(){val s=ExportConversionNotice.describe(FrozenFileExport.Format.FLAC24,44100,48000,2,8);assertTrue(s.contains("44100 hertz to 48 kilohertz"));assertTrue(s.contains("quantized to 24-bit"));assertTrue(s.contains("level 8"))}
 @Test fun lossyBitrateIsNotPcmDepth(){val s=ExportConversionNotice.describe(FrozenFileExport.Format.MP3,48000,48000,1,320);assertTrue(s.contains("Lossy re-encoding at 320 kilobits a second"));assertFalse(s.contains("24-bit"))}
 @Test fun actualRateExportPreservesStereoAndSelectedRate(){val root=Files.createTempDirectory("rateexport").toFile();try{val input=File(root,"in.wav");RandomAccessFile(input,"rw").use{o->o.write(ByteArray(44));repeat(441){o.writeInt(Integer.reverseBytes(.5f.toBits()));o.writeInt(Integer.reverseBytes((-.5f).toBits()))};WavIO.header(o,441*8L,44100,2,32)};val out=File(root,"out.wav");FrozenFileExport.renderAtRate(input,out,FrozenFileExport.Format.WAV,0,root,48000);val info=WavIO.read(out);assertEquals(48000,info.sampleRate);assertEquals(2,info.channels);assertEquals(480L,info.dataSize/info.frameSize);assertTrue(input.exists());assertEquals(setOf("in.wav","out.wav"),root.list()!!.toSet())}finally{root.deleteRecursively()}}
}
