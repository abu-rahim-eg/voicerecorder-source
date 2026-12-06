package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
import java.nio.file.Files
import java.io.File
class AudioDecisionSnapshotsTest {
 private fun value()=AudioEditListFile.Decisions(DraftJournal.Identity("/audio/old.mp3",20,"a".repeat(64)),48000,2,AudioEditList.whole(100),OrderedAudioEffects())
 @Test fun duplicateNamesProduceSeparateExactCheckpoints(){val folder=Files.createTempDirectory("snapshots").toFile();try{val a=AudioDecisionSnapshots.save(folder,"Review",value());val b=AudioDecisionSnapshots.save(folder,"Review",value());assertNotEquals(a,b);assertEquals("Review",AudioDecisionSnapshots.title(a));assertEquals(value(),AudioEditListFile.read(a));assertEquals(value(),AudioEditListFile.read(b))}finally{folder.deleteRecursively()}}
 @Test fun unsafeNamesNeverEscapeFolder(){for(name in listOf("", "..", "a/b", "a\\b", "a\nb", "a".repeat(81))){try{AudioDecisionSnapshots.label(name);fail(name)}catch(_:IllegalArgumentException){}}}
 @Test fun itemCapNeverPrunesOldDecisions(){val folder=Files.createTempDirectory("snapshots").toFile();try{repeat(200){File(folder,"old$it.ved").writeText("keep")};try{AudioDecisionSnapshots.save(folder,"new",value());fail()}catch(_:IllegalArgumentException){};assertEquals(200,folder.list()!!.size);assertEquals("keep",File(folder,"old0.ved").readText())}finally{folder.deleteRecursively()}}
 @Test fun byteCapRefusesWithoutDeleting(){val folder=Files.createTempDirectory("snapshots").toFile();try{val old=File(folder,"big.ved");java.io.RandomAccessFile(old,"rw").use{it.setLength(AudioDecisionSnapshots.MAX_BYTES)};try{AudioDecisionSnapshots.save(folder,"new",value());fail()}catch(_:IllegalArgumentException){};assertEquals(AudioDecisionSnapshots.MAX_BYTES,old.length());assertEquals(1,folder.list()!!.size)}finally{folder.deleteRecursively()}}
 @Test fun symbolicSnapshotRefused(){val folder=Files.createTempDirectory("snapshots").toFile();try{val outside=File(folder,"outside").apply{writeText("keep")};Files.createSymbolicLink(File(folder,"link.ved").toPath(),outside.toPath());try{AudioDecisionSnapshots.save(folder,"new",value());fail()}catch(_:IllegalArgumentException){};assertEquals("keep",outside.readText())}finally{folder.deleteRecursively()}}
}
