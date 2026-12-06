package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
class CaptureEvidenceHistoryTest {
 private fun directory()=Files.createTempDirectory("capture-evidence").toFile()
 private fun entry(time:Long=1,kind:CaptureEvidenceHistory.Kind=CaptureEvidenceHistory.Kind.DECLARATION)=CaptureEvidenceHistory.Entry(time,kind,"environment-A","WAV / Arabic اسم","Declared only\nNot tested")
 @Test fun appendIsPrivateIndependentAndPreservesUnicode(){val dir=directory();val h=CaptureEvidenceHistory(dir);h.append(entry());h.append(entry(2,CaptureEvidenceHistory.Kind.CAPTURE_OBSERVATION));val page=h.list();assertEquals(2,page.entries.size);assertEquals(entry(2,CaptureEvidenceHistory.Kind.CAPTURE_OBSERVATION),page.entries[0]);assertEquals(entry(),page.entries[1]);assertEquals(0,page.corruptFiles);assertEquals(2,dir.listFiles()!!.size)}
 @Test fun corruptAndTruncatedHistoryIsExplicit(){val dir=directory();val h=CaptureEvidenceHistory(dir);h.append(entry());File(dir,"999_bad.evidence").writeText("bad");val page=h.list();assertEquals(1,page.corruptFiles);assertEquals(1,page.entries.size);assertEquals(2,page.totalFiles);assertTrue(h.list(1).truncated)}
 @Test fun longFieldsAndInvalidTimesAreRefusedBeforeWriting(){val dir=directory();val h=CaptureEvidenceHistory(dir);for(e in listOf(entry(0),entry().copy(summary="x".repeat(16385))))try{h.append(e);fail()}catch(_:IllegalArgumentException){};assertTrue(dir.listFiles()!!.isEmpty())}
 @Test fun unknownSchemaAndTrailingBytesAreNotTrusted(){val dir=directory();val h=CaptureEvidenceHistory(dir);h.append(entry());val file=dir.listFiles()!!.single();file.appendBytes(byteArrayOf(1));assertEquals(1,h.list().corruptFiles);assertTrue(h.list().entries.isEmpty())}
 @Test fun boundedPageUsesNumericTimeAcrossDigitBoundary(){val dir=directory();try{val h=CaptureEvidenceHistory(dir);h.append(entry(9));h.append(entry(10));assertEquals(listOf(10L),h.list(1).entries.map{it.time});assertTrue(h.list(1).truncated)}finally{dir.deleteRecursively()}}
 @Test fun linkedEntryAndDirectoryShapedEntryAreCountedUnreadable(){val dir=directory();val outside=Files.createTempFile("outside-evidence",".bin").toFile();try{val h=CaptureEvidenceHistory(dir);h.append(entry());outside.writeBytes(dir.listFiles()!!.single().readBytes());val link=File(dir,"2_link.evidence");Files.createSymbolicLink(link.toPath(),outside.toPath());File(dir,"3_directory.evidence").mkdir();val page=h.list();assertEquals(1,page.entries.size);assertEquals(2,page.corruptFiles);assertEquals(3,page.totalFiles);assertTrue(outside.isFile)}finally{dir.deleteRecursively();outside.delete()}}
 @Test fun linkedHistoryDirectoryCannotReadOrWrite(){val root=directory();try{val real=File(root,"real").apply{mkdir()};val link=File(root,"link");Files.createSymbolicLink(link.toPath(),real.toPath());val h=CaptureEvidenceHistory(link);try{h.append(entry());fail()}catch(_:IllegalStateException){};try{h.list();fail()}catch(_:java.io.IOException){};assertTrue(real.listFiles()!!.isEmpty())}finally{root.deleteRecursively()}}
}
