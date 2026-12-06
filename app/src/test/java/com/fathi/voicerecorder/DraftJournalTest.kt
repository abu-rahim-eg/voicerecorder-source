package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class DraftJournalTest {
    private fun root() = Files.createTempDirectory("journal-test").toFile()
    private fun wav(file: File, value: Int = 1): File {
        RandomAccessFile(file,"rw").use {
            it.setLength(0);it.write(ByteArray(44));it.write(byteArrayOf(value.toByte(),0))
            WavIO.header(it,2,44100,1,16)
        }; return file
    }
    @Test fun recoveryFindsOnlyLastCommittedSnapshotWithoutLiveObject() {
        val root=root();val original=wav(File(root,"original.wav"))
        val draft=EditDraft(original,root)
        val first=draft.begin(0);wav(first.output,2);assertTrue(draft.accept(first))
        val committed=draft.latest();val pending=draft.begin(1);wav(pending.output,9)
        val inspected=DraftJournal.discover(root).single()
        assertNull(inspected.issue);assertEquals(committed.canonicalPath,inspected.snapshot!!.stages[0]!!.path)
        assertEquals(setOf(0),inspected.snapshot.stages.keys)
        assertTrue(pending.output.exists())
        draft.close();assertTrue(DraftJournal.discover(root).isEmpty())
    }
    @Test fun corruptStageFailsClosedWithoutDeletingEvidence() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,2);draft.accept(job)
            val accepted=draft.latest();wav(accepted,3)
            val result=DraftJournal.discover(root).single()
            assertNull(result.snapshot);assertNotNull(result.issue);assertTrue(accepted.exists())
        }
    }
    @Test fun changedOriginalCannotBeMistakenForSameInput() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use {
            wav(original,7)
            val result=DraftJournal.discover(root).single()
            assertNull(result.snapshot);assertTrue(result.issue!!.contains("Original"))
        }
    }
    @Test fun invalidationIsDurableEvenWhenCleanupFails() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root) { false }.use { draft ->
            val job=draft.begin(0);wav(job.output,2);draft.accept(job)
            val old=draft.latest();draft.invalidateFrom(0)
            val result=DraftJournal.discover(root).single()
            assertNull(result.issue);assertTrue(result.snapshot!!.stages.isEmpty());assertTrue(old.exists())
        }
    }
    @Test fun malformedOrAbsentInventoryNeverPromotesOrphanAudio() {
        val root=root();val directory=File(root,"draft_abandoned").apply { mkdirs() }
        val orphan=wav(File(directory,"stage_0_orphan.wav"))
        assertNull(DraftJournal.discover(root).single().snapshot)
        File(directory,"accepted.properties").writeText("version=999")
        assertNull(DraftJournal.discover(root).single().snapshot);assertTrue(orphan.exists())
    }
    @Test fun workspaceBoundaryAndStageHashAreEnforced() {
        val root=root();val original=wav(File(root,"original.wav"))
        val directory=File(root,"draft_bad").apply { mkdirs() }
        val outside=wav(File(root,"stage_0_external.wav"))
        DraftJournal.commit(directory,DraftJournal.Snapshot(DraftJournal.identity(original),1,
            mapOf(0 to DraftJournal.identity(outside))))
        assertNull(DraftJournal.inspect(directory).snapshot);assertTrue(outside.exists())
    }
    @Test fun tamperedDraftCannotBeSavedUnderAcceptedResultName() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,2);draft.accept(job);wav(draft.latest(),3)
            val destination=File(root,"result.wav")
            try { draft.saveAs(destination);fail("must reject changed stage") }
            catch (_:IllegalStateException) {}
            assertFalse(destination.exists());assertEquals(1,original.readBytes()[44].toInt())
        }
    }
    @Test fun changedProcessingInputCannotBeCommittedAsCurrentResult() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,2);wav(original,3)
            try { draft.accept(job);fail("must reject changed input") }
            catch (_:IllegalStateException) {}
            assertEquals(original,draft.latest());assertTrue(job.output.exists())
        }
    }
    @Test fun recoveredCommittedAudioExportsSeparatelyWithoutOriginalMutation() {
        val root=root();val original=wav(File(root,"original.wav"));val originalBytes=original.readBytes()
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,8);draft.accept(job)
            val directory=DraftJournal.discover(root).single().directory
            val target=File(root,"recovered.wav")
            DraftRecovery.exportLatest(directory,target)
            assertArrayEquals(draft.latest().readBytes(),target.readBytes())
            assertArrayEquals(originalBytes,original.readBytes())
            val old=target.readBytes()
            try { DraftRecovery.exportLatest(directory,target);fail("must not overwrite") }
            catch (_:IllegalArgumentException) {}
            assertArrayEquals(old,target.readBytes())
        }
    }
    @Test fun cancelledRecoveryExportKeepsSnapshotAndLeavesNoOutput() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use {
            val directory=DraftJournal.discover(root).single().directory;val target=File(root,"recovered.wav")
            try { DraftRecovery.exportLatest(directory,target) { true };fail("must cancel") }
            catch (_:java.util.concurrent.CancellationException) {}
            assertFalse(target.exists());assertNull(DraftJournal.inspect(directory).issue)
            assertFalse(root.list()!!.any { name -> name.startsWith(".draft_save_") })
        }
    }
    @Test fun corruptRecoveryExportCannotPublishAnything() {
        val root=root();val original=wav(File(root,"original.wav"))
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,8);draft.accept(job);wav(draft.latest(),7)
            val directory=DraftJournal.discover(root).single().directory;val target=File(root,"recovered.wav")
            try { DraftRecovery.exportLatest(directory,target);fail("must reject") }
            catch (_:IllegalStateException) {}
            assertFalse(target.exists());assertTrue(draft.latest().exists())
        }
    }
    @Test fun failedAcceptanceJournalKeepsPriorSnapshotAndLiveStage() {
        val root=root();val original=wav(File(root,"original.wav"));var failCommit=false
        EditDraft(original,root,journalCommit={ directory,snapshot ->
            if (failCommit) throw java.io.IOException("injected journal failure")
            DraftJournal.commit(directory,snapshot)
        }).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val accepted=draft.latest();val before=DraftJournal.discover(root).single().snapshot
            val next=draft.begin(0);wav(next.output,3);failCommit=true
            try { draft.accept(next);fail("must report failed commit") } catch (_:java.io.IOException) {}
            assertEquals(accepted,draft.latest());assertTrue(accepted.exists())
            assertEquals(before,DraftJournal.discover(root).single().snapshot)
        }
    }
    @Test fun failedInvalidationJournalCannotForgetAcceptedStages() {
        val root=root();val original=wav(File(root,"original.wav"));var failCommit=false
        EditDraft(original,root,journalCommit={ directory,snapshot ->
            if (failCommit) throw java.io.IOException("injected journal failure")
            DraftJournal.commit(directory,snapshot)
        }).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val accepted=draft.latest();val before=DraftJournal.discover(root).single().snapshot
            failCommit=true
            try { draft.invalidateFrom(0);fail("must report failed commit") } catch (_:java.io.IOException) {}
            assertEquals(accepted,draft.latest());assertTrue(accepted.exists())
            assertEquals(before,DraftJournal.discover(root).single().snapshot)
        }
    }
    @Test fun recoveryRejectsSelfConsistentButImplicitlyConvertedStage() {
        val root=root();val original=wav(File(root,"original.wav"))
        val directory=File(root,"draft_mismatch").apply { mkdirs() }
        val changed=wav(File(directory,"stage_0_changed.wav"))
        RandomAccessFile(changed,"rw").use { WavIO.header(it,2,48000,1,16) }
        DraftJournal.commit(directory,DraftJournal.Snapshot(DraftJournal.identity(original),1,
            mapOf(0 to DraftJournal.identity(changed))))
        assertNull(DraftJournal.inspect(directory).snapshot);assertTrue(changed.exists())
    }
    @Test fun cancelledIntegrityReadIsNotMisreportedAsCorruptDraft() {
        val root=root();val original=wav(File(root,"original.wav"));val bytes=original.readBytes()
        EditDraft(original,root).use {
            val directory=DraftJournal.discover(root).single().directory
            try { DraftJournal.inspect(directory) { true };fail("must cancel") }
            catch (_:java.util.concurrent.CancellationException) {}
            assertNull(DraftJournal.inspect(directory).issue)
            assertArrayEquals(bytes,original.readBytes())
        }
    }
    @Test fun cancelledHashDoesNotModifyInputOrReturnPartialIdentity() {
        val root=root();val file=File(root,"large.bin").apply { writeBytes(ByteArray(150000)) }
        var checks=0;val before=file.readBytes()
        try { DraftJournal.identity(file) { ++checks > 1 };fail("must cancel") }
        catch (_:java.util.concurrent.CancellationException) {}
        assertArrayEquals(before,file.readBytes())
    }

    @Test fun sameLengthChangeDuringHashIsRejected() {
        val directory=Files.createTempDirectory("identity-change").toFile()
        val file=File(directory,"audio.wav").apply { writeBytes(ByteArray(150000)) }
        val modified=file.lastModified();var checks=0
        try {
            DraftJournal.identity(file) {
                if (++checks==2) {
                    java.io.RandomAccessFile(file,"rw").use { it.seek(70000);it.write(1) }
                    assertTrue(file.setLastModified(modified+10000))
                }
                false
            }
            fail("must reject changed timestamp even with same length")
        } catch (_:IllegalStateException) {}
        assertEquals(150000L,file.length())
    }
    @Test fun growingInputIsRejectedBeforeReturningIdentity() {
        val directory=Files.createTempDirectory("identity-grow").toFile()
        val file=File(directory,"audio.wav").apply { writeBytes(ByteArray(150000)) };var checks=0
        try {
            DraftJournal.identity(file) {
                if (++checks==2) file.appendBytes(ByteArray(65536))
                false
            }
            fail("must reject file growth")
        } catch (_:IllegalStateException) {}
        assertEquals(215536L,file.length())
    }

    @Test fun duplicateInventoryFieldFailsClosedWithoutDeletingEvidence() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use {
            val directory=DraftJournal.discover(r).single().directory
            val manifest=File(directory,"accepted.properties");manifest.appendText("\nrevision=7\n")
            val before=manifest.readBytes();val result=DraftJournal.inspect(directory)
            assertNull(result.snapshot);assertTrue(result.issue!!.contains("Duplicate"));assertArrayEquals(before,manifest.readBytes())
        }
    }
    @Test fun oversizedInventoryCommitKeepsPreviousJournal() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use {
            val directory=DraftJournal.discover(r).single().directory
            val before=File(directory,"accepted.properties").readBytes()
            val identity=DraftJournal.identity(original).copy(path="a".repeat(300000))
            try { DraftJournal.commit(directory,DraftJournal.Snapshot(identity,1,emptyMap()));fail("must reject") }
            catch (_:IllegalArgumentException) {}
            assertArrayEquals(before,File(directory,"accepted.properties").readBytes());assertNull(DraftJournal.inspect(directory).issue)
            assertFalse(directory.list()!!.any { it.endsWith(".pending") })
        }
    }
    @Test fun linkedInventoryCannotBeReadAsWorkspaceAuthority() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use {
            val directory=DraftJournal.discover(r).single().directory
            val manifest=File(directory,"accepted.properties");val outside=File(r,"external.properties")
            manifest.copyTo(outside);assertTrue(manifest.delete());Files.createSymbolicLink(manifest.toPath(),outside.toPath())
            assertNull(DraftJournal.inspect(directory).snapshot);assertTrue(outside.isFile)
        }
    }

    @Test fun growingSourceDuringCopyCannotPublishOrLeaveTemporaryOutput() {
        val r=root();val source=wav(File(r,"a.wav"));val identity=DraftJournal.identity(source)
        val target=File(r,"saved.wav");var checks=0
        try {
            VerifiedAudioCopy.save(source,identity,target,cancelled={
                if (++checks==3) source.appendBytes(ByteArray(65536))
                false
            });fail("must reject source growth during copy")
        } catch (_:IllegalStateException) {}
        assertFalse(target.exists());assertFalse(r.list()!!.any { it.startsWith(".draft_save_") })
        assertTrue(source.length()>identity.length)
    }
    @Test fun shrinkingSourceDuringCopyCannotPublishOrLeaveTemporaryOutput() {
        val r=root();val source=wav(File(r,"a.wav"));val identity=DraftJournal.identity(source)
        val target=File(r,"saved.wav");var checks=0
        try {
            VerifiedAudioCopy.save(source,identity,target,cancelled={
                if (++checks==3) RandomAccessFile(source,"rw").use { it.setLength(44) }
                false
            });fail("must reject source shrink during copy")
        } catch (_:IllegalStateException) {}
        assertFalse(target.exists());assertFalse(r.list()!!.any { it.startsWith(".draft_save_") })
        assertEquals(44L,source.length())
    }
}
