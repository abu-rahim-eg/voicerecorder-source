package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID
class PrimaryPublicationJournalTest{
 private fun e()=PrimaryPublicationJournal.Entry(UUID.randomUUID().toString(),PrimaryPublicationJournal.Phase.PENDING,"content://tree/a","/private/new.wav","new.wav",100,"a".repeat(64),1)
 @Test fun durablePhasesKeepOneIdentityAndUri(){val d=Files.createTempDirectory("primary-journal").toFile();val j=PrimaryPublicationJournal(d);val e=e();j.start(e);assertEquals(e,j.list().entries.single());j.advance(e.id,PrimaryPublicationJournal.Phase.CREATED,"content://tree/new");j.advance(e.id,PrimaryPublicationJournal.Phase.VERIFIED,"content://tree/new");j.advance(e.id,PrimaryPublicationJournal.Phase.REGISTERED,"content://tree/new");assertEquals(PrimaryPublicationJournal.Phase.REGISTERED,PrimaryPublicationJournal(d).list().entries.single().phase)}
 @Test fun skipAndChangedUriRefusedWithoutAdvancing(){val j=PrimaryPublicationJournal(Files.createTempDirectory("primary-phase").toFile());val e=e();j.start(e);try{j.advance(e.id,PrimaryPublicationJournal.Phase.VERIFIED,"content://new");fail()}catch(_:IllegalArgumentException){};j.advance(e.id,PrimaryPublicationJournal.Phase.CREATED,"content://new");try{j.advance(e.id,PrimaryPublicationJournal.Phase.VERIFIED,"content://other");fail()}catch(_:IllegalArgumentException){};assertEquals(PrimaryPublicationJournal.Phase.CREATED,j.list().entries.single().phase)}
 @Test fun corruptionReportedAndDuplicateStartCannotReplace(){val dir=Files.createTempDirectory("primary-bad").toFile();val j=PrimaryPublicationJournal(dir);val e=e();j.start(e);try{j.start(e);fail()}catch(_:IllegalStateException){};File(dir,"broken.publication").writeText("bad");assertEquals(1,j.list().unreadable);assertEquals(e,j.list().entries.single())}
}
