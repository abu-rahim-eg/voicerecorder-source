package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID
class PrimaryCaptureRegistryTest{
 private fun entry()=PrimaryCaptureRegistry.Entry(UUID.randomUUID().toString(),"content://provider/new/123","اسم.wav",44,"a".repeat(64),1,"/private/new/recovery.wav")
 @Test fun roundTripPreservesUriAndRecoveryWithoutTouchingAudio(){val dir=Files.createTempDirectory("primary-registry").toFile();val r=PrimaryCaptureRegistry(dir);val e=entry();r.append(e);assertEquals(listOf(e),r.list().entries);assertEquals(0,r.list().unreadable);assertEquals(1,dir.listFiles()!!.size)}
 @Test fun duplicateIdentityDoesNotReplace(){val r=PrimaryCaptureRegistry(Files.createTempDirectory("primary-duplicate").toFile());val e=entry();r.append(e);try{r.append(e.copy(name="changed.wav"));fail()}catch(_:IllegalStateException){};assertEquals(e,r.list().entries.single())}
 @Test fun malformedOrTruncatedEntriesAreReported(){val dir=Files.createTempDirectory("primary-corrupt").toFile();File(dir,"bad.primary").writeText("bad");val page=PrimaryCaptureRegistry(dir).list();assertEquals(1,page.unreadable);assertTrue(page.entries.isEmpty())}
 @Test fun invalidMetadataCannotCreateRegistryEntry(){val dir=Files.createTempDirectory("primary-invalid").toFile();val r=PrimaryCaptureRegistry(dir);for(e in listOf(entry().copy(uri="file:///old.wav"),entry().copy(name="../old.wav"),entry().copy(bytes=0),entry().copy(sha256="no"))){try{r.append(e);fail()}catch(_:IllegalArgumentException){}};assertTrue(dir.listFiles()!!.isEmpty())}
}
