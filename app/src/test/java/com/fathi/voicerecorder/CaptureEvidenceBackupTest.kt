package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class CaptureEvidenceBackupTest {
 private val e=CaptureEvidenceHistory.Entry(1,CaptureEvidenceHistory.Kind.DECLARATION,"old-env","WAV","Declaration only اسم")
 @Test fun roundTripPreservesProvenanceAndRestoreIsIdempotent(){val bytes=ByteArrayOutputStream();CaptureEvidenceBackup.export(listOf(e),bytes);val read=CaptureEvidenceBackup.read(ByteArrayInputStream(bytes.toByteArray()));assertEquals(listOf(e),read);val h=CaptureEvidenceHistory(Files.createTempDirectory("evidence-restore").toFile());assertEquals(1,CaptureEvidenceBackup.restore(h,read));assertEquals(0,CaptureEvidenceBackup.restore(h,read));assertEquals(e.kind,h.list().entries.single().kind);assertEquals("old-env",h.list().entries.single().environment);assertTrue(h.list().entries.single().summary.startsWith("Imported evidence"))}
 @Test fun invalidBackupDoesNotBecomeEntries(){for(bytes in listOf(byteArrayOf(1,2),ByteArrayOutputStream().also{DataOutputStream(it).apply{writeInt(0x56524531);writeInt(1001)}}.toByteArray()))try{CaptureEvidenceBackup.read(ByteArrayInputStream(bytes));fail()}catch(_:Exception){}}
 @Test fun invalidLaterEntryCannotPartiallyImport(){val h=CaptureEvidenceHistory(Files.createTempDirectory("evidence-invalid").toFile());try{CaptureEvidenceBackup.restore(h,listOf(e,e.copy(time=0)));fail()}catch(_:IllegalArgumentException){};assertTrue(h.list().entries.isEmpty())}
 @Test fun oversizedImportedSummaryCannotPartiallyImport(){val h=CaptureEvidenceHistory(Files.createTempDirectory("evidence-large").toFile());try{CaptureEvidenceBackup.restore(h,listOf(e,e.copy(summary="x".repeat(16384))));fail()}catch(_:IllegalArgumentException){};assertTrue(h.list().entries.isEmpty())}
 @Test fun unreadableHistoryRefusesRestore(){val dir=Files.createTempDirectory("evidence-corrupt").toFile();File(dir,"broken.evidence").writeText("broken");val h=CaptureEvidenceHistory(dir);try{CaptureEvidenceBackup.restore(h,listOf(e));fail()}catch(_:IllegalArgumentException){};assertEquals(1,h.list().totalFiles)}
 @Test fun reexportedImportRemainsOneLabeledCopy(){val h=CaptureEvidenceHistory(Files.createTempDirectory("evidence-repeat").toFile());CaptureEvidenceBackup.restore(h,listOf(e));val out=ByteArrayOutputStream();CaptureEvidenceBackup.export(h.list().entries,out);assertEquals(0,CaptureEvidenceBackup.restore(h,CaptureEvidenceBackup.read(ByteArrayInputStream(out.toByteArray()))));assertEquals(1,h.list().entries.size)}
 @Test fun trailingDataRefused(){val out=ByteArrayOutputStream();CaptureEvidenceBackup.export(listOf(e),out);out.write(1);try{CaptureEvidenceBackup.read(ByteArrayInputStream(out.toByteArray()));fail()}catch(_:IllegalArgumentException){}}
}
