package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class EditDraftTest {
    private fun root() = Files.createTempDirectory("draft-test").toFile()
    private fun wav(file: File, value: Int = 1): File {
        RandomAccessFile(file,"rw").use {
            it.setLength(0);it.write(ByteArray(44));it.write(byteArrayOf(value.toByte(),0))
            WavIO.header(it,2,44100,1,16)
        };return file
    }
    @Test fun cancelDoesNotChangeOriginal() {
        val root=root();val original=wav(File(root,"original.wav"));val bytes=original.readBytes()
        EditDraft(original,root).use { draft ->
            val job=draft.begin(0);wav(job.output,2);assertTrue(draft.accept(job))
            assertFalse(draft.latest()==original)
        }
        assertArrayEquals(bytes,original.readBytes());assertEquals(listOf("original.wav"),root.list()!!.toList())
    }
    @Test fun earlierChangeInvalidatesDownstreamAndStaleResult() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val later=draft.begin(2);assertEquals(draft.latest(),later.input);wav(later.output,3)
            draft.invalidateFrom(0)
            assertFalse(draft.accept(later));assertFalse(later.output.exists());assertEquals(original,draft.latest())
        }
    }
    @Test fun savesSeparateValidatedOutputWithoutOverwrite() {
        val r=root();val original=wav(File(r,"a.wav"));val originalBytes=original.readBytes()
        EditDraft(original,r).use { draft ->
            val job=draft.begin(0);wav(job.output,9);draft.accept(job)
            val target=File(r,"result.wav");draft.saveAs(target);assertEquals(2L,WavIO.read(target).dataSize)
            val bytes=target.readBytes()
            try { draft.saveAs(target);fail("must not overwrite") } catch (_:IllegalArgumentException) {}
            try { draft.saveAs(original);fail("must not overwrite original") } catch (_:IllegalArgumentException) {}
            assertArrayEquals(bytes,target.readBytes());assertArrayEquals(originalBytes,original.readBytes())
        }
    }
    @Test fun malformedResultNotAccepted() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val job=draft.begin(0);job.output.writeText("bad")
            try { draft.accept(job);fail("must reject malformed WAV") } catch (_:IllegalArgumentException) {}
            assertEquals(original,draft.latest())
        }
    }
    @Test fun parallelResultsCannotMasqueradeAsNewestEdit() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val a=draft.begin(0);val b=draft.begin(0);wav(a.output,2);wav(b.output,3)
            assertTrue(draft.accept(a));val accepted=draft.latest()
            assertFalse(draft.accept(b));assertEquals(accepted,draft.latest())
        }
    }
    @Test fun failedStaleCleanupCannotCorruptAcceptedStageOrder() {
        val r=root();val original=wav(File(r,"a.wav"));val before=original.readBytes()
        EditDraft(original,r) { false }.use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val obsolete=draft.latest()
            val later=draft.begin(2);wav(later.output,3);draft.accept(later)
            val replacement=draft.begin(0);wav(replacement.output,4)
            assertTrue(draft.accept(replacement));val accepted=draft.latest()
            assertTrue(obsolete.exists());assertNotEquals(obsolete,accepted)
            assertEquals(accepted,draft.begin(3).input)
            assertEquals(4,accepted.readBytes()[44].toInt())
            draft.invalidateFrom(0);assertEquals(original,draft.latest())
        }
        assertArrayEquals(before,original.readBytes())
        assertEquals(listOf("a.wav"),r.list()!!.toList())
    }
    @Test fun saveCannotTargetDisposableWorkspace() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val temporary=draft.begin(0).output
            try { draft.saveAs(temporary);fail("must save outside workspace") }
            catch (_:IllegalArgumentException) {}
            assertFalse(temporary.exists())
        }
    }
    @Test fun stageCannotSilentlyChangeRateDepthOrStereo() {
        val r=root();val original=wav(File(r,"a.wav"));val before=original.readBytes()
        EditDraft(original,r).use { draft ->
            for ((rate,channels,bits) in listOf(Triple(48000,1,16),Triple(44100,2,16),Triple(44100,1,24))) {
                val job=draft.begin(0)
                RandomAccessFile(job.output,"rw").use { out ->
                    val size=channels*bits/8;out.write(ByteArray(44+size));if (size%2!=0) out.write(0)
                    WavIO.header(out,size.toLong(),rate,channels,bits)
                }
                try { draft.accept(job);fail("must reject implicit format change") }
                catch (_:IllegalArgumentException) {}
                assertEquals(original,draft.latest())
                assertTrue(DraftJournal.discover(r).single().snapshot!!.stages.isEmpty())
            }
        }
        assertArrayEquals(before,original.readBytes())
    }
    @Test fun malformedOriginalDoesNotCreateDisposableWorkspace() {
        val r=root();val original=File(r,"bad.wav").apply { writeText("bad") }
        try { EditDraft(original,r);fail("must reject invalid original") }
        catch (_:IllegalArgumentException) {}
        assertEquals(listOf("bad.wav"),r.list()!!.toList())
    }

    @Test fun cancelledAcceptanceLeavesPreviousCommittedAudio() {
        val r=root();val original=wav(File(r,"a.wav"));val bytes=original.readBytes()
        EditDraft(original,r).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val accepted=draft.latest();val replacement=draft.begin(0);wav(replacement.output,3)
            var checks=0
            try { draft.accept(replacement) { ++checks >= 3 };fail("must cancel target hashing") }
            catch (_:java.util.concurrent.CancellationException) {}
            assertEquals(accepted,draft.latest())
            val recovered=DraftJournal.discover(r).single().snapshot!!
            assertEquals(accepted.canonicalPath,recovered.stages[0]!!.path)
            assertEquals(1,accepted.parentFile!!.listFiles()!!.count { it.name.startsWith("stage_") })
            assertArrayEquals(bytes,original.readBytes())
        }
    }
    @Test fun cancelledSaveCreatesNoOutputOrTemporaryFile() {
        val r=root();val original=wav(File(r,"a.wav"));val target=File(r,"saved.wav")
        EditDraft(original,r).use { draft ->
            try { draft.saveAs(target) { true };fail("must cancel save") }
            catch (_:java.util.concurrent.CancellationException) {}
            assertFalse(target.exists());assertFalse(r.list()!!.any { it.startsWith(".draft_save_") })
            assertEquals(original,draft.latest())
        }
    }
    @Test fun initialJournalFailureCleansOnlyNewWorkspace() {
        val r=root();val original=wav(File(r,"a.wav"));val bytes=original.readBytes()
        try { EditDraft(original,r,journalCommit={ _, _ -> error("injected journal failure") });fail("must report failure") }
        catch (_:IllegalStateException) {}
        assertEquals(listOf("a.wav"),r.list()!!.toList());assertArrayEquals(bytes,original.readBytes())
    }
    @Test fun symbolicPendingOutputCannotBePromoted() {
        val r=root();val original=wav(File(r,"a.wav"));val outside=wav(File(r,"external.wav"),3)
        EditDraft(original,r).use { draft ->
            val job=draft.begin(0);Files.createSymbolicLink(job.output.toPath(),outside.toPath())
            try { draft.accept(job);fail("must reject linked pending output") }
            catch (_:IllegalArgumentException) {}
            assertEquals(original,draft.latest());assertTrue(outside.isFile)
        }
    }

    @Test fun closingDraftNeverTraversesLinkedDirectory() {
        val r=root();val original=wav(File(r,"a.wav"));val outside=File(r,"kept").apply { mkdir() }
        val kept=wav(File(outside,"recording.wav"),7);val before=kept.readBytes()
        val draft=EditDraft(original,r);val workspace=draft.begin(0).output.parentFile!!
        Files.createSymbolicLink(File(workspace,"linked_directory").toPath(),outside.toPath())
        draft.close()
        assertFalse(workspace.exists());assertTrue(outside.isDirectory);assertArrayEquals(before,kept.readBytes())
        assertTrue(original.isFile)
    }
    @Test fun workspaceCleanupRemovesBrokenLinkWithoutFollowingIt() {
        val r=root();val workspace=File(r,"draft_test").apply { mkdir() }
        Files.createSymbolicLink(File(workspace,"broken").toPath(),File(r,"missing").toPath())
        DraftWorkspace.remove(workspace);assertFalse(workspace.exists());assertTrue(r.isDirectory)
    }

    @Test fun copiedJobCannotRedirectAcceptanceOrDeleteCommittedAudio() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first)
            val accepted=draft.latest();val before=accepted.readBytes();val next=draft.begin(1)
            val forged=next.copy(output=accepted,revision=0)
            try { draft.accept(forged);fail("must reject copied job before stale cleanup") }
            catch (_:IllegalArgumentException) {}
            assertArrayEquals(before,accepted.readBytes());assertEquals(accepted,draft.latest())
            wav(next.output,3);assertTrue(draft.accept(next))
        }
    }
    @Test fun jobCannotBeCommittedTwiceOrHaveStageRewritten() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val job=draft.begin(0);wav(job.output,2)
            try { draft.accept(job.copy(stage=-1));fail("must reject changed stage") }
            catch (_:IllegalArgumentException) {}
            assertTrue(draft.accept(job));val accepted=draft.latest()
            try { draft.accept(job);fail("must reject consumed job") }
            catch (_:IllegalArgumentException) {}
            assertTrue(accepted.isFile);assertEquals(accepted,draft.latest())
        }
    }

    @Test fun discardPendingResultKeepsAcceptedAudioAndOtherJob() {
        val r=root();val original=wav(File(r,"a.wav"))
        EditDraft(original,r).use { draft ->
            val first=draft.begin(0);wav(first.output,2);draft.accept(first);val accepted=draft.latest()
            val cancelled=draft.begin(1);wav(cancelled.output,3)
            val remaining=draft.begin(1);wav(remaining.output,4)
            draft.discard(cancelled);assertFalse(cancelled.output.exists());assertEquals(accepted,draft.latest())
            try { draft.accept(cancelled);fail("must reject discarded job") }
            catch (_:IllegalArgumentException) {}
            assertTrue(draft.accept(remaining));assertEquals(4,draft.latest().readBytes()[44].toInt())
        }
    }
    @Test fun discardLinkedPendingResultNeverDeletesLinkTarget() {
        val r=root();val original=wav(File(r,"a.wav"));val outside=wav(File(r,"external.wav"),7)
        EditDraft(original,r).use { draft ->
            val job=draft.begin(0);Files.createSymbolicLink(job.output.toPath(),outside.toPath())
            draft.discard(job);assertFalse(Files.exists(job.output.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS))
            assertTrue(outside.isFile);assertEquals(7,outside.readBytes()[44].toInt());assertEquals(original,draft.latest())
        }
    }
}
