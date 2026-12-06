package com.fathi.voicerecorder

import java.io.File
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** File-backed editing transaction. No DSP and no whole-file audio allocation. */
internal class EditDraft(
    private val original: File,
    draftRoot: File,
    private val journalCommit: (File, DraftJournal.Snapshot) -> Unit = DraftJournal::commit,
    private val deleteStage: (File) -> Boolean = { it.delete() }
) : Closeable {
    init { require(original.isFile) { "Original recording is unavailable" } }
    private val originalFormat = WavIO.read(original)
    private val originalIdentity = DraftJournal.identity(original)

    private val directory = File(draftRoot, "draft_" + UUID.randomUUID()).apply {
        check(mkdirs()) { "Could not create editing workspace" }
    }
    private var revision = 0L
    private var closed = false
    private val stages = sortedMapOf<Int, File>()
    private val jobs = mutableMapOf<File, Job>()
    private val stageIdentities = sortedMapOf<Int, DraftJournal.Identity>()
    init {
        try { journalCommit(directory, DraftJournal.Snapshot(originalIdentity, revision, emptyMap())) }
        catch (e: Exception) { DraftWorkspace.remove(directory); throw e }
    }
    data class Job internal constructor(val stage: Int, val revision: Long, val input: File, val output: File)

    @Synchronized fun begin(stage: Int): Job {
        check(!closed); require(stage >= 0)
        val input = stages.filterKeys { it < stage }.values.lastOrNull() ?: original
        return Job(stage, revision, input, File(directory, "pending_" + UUID.randomUUID() + ".wav")).also {
            jobs[it.output] = it
        }
    }

    /** Abandon one pending processor result without invalidating accepted audio. */
    @Synchronized fun discard(job: Job) {
        check(!closed)
        require(jobs[job.output] === job) { "Unknown or already consumed editing job" }
        jobs.remove(job.output)
        // Delete the entry itself, never a directory tree or linked target.
        if (Files.exists(job.output.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            check(job.output.delete()) { "Could not remove abandoned editing result" }
        }
    }

    /** A newer edit invalidates this result and every downstream result. */
    @Synchronized fun accept(job: Job, cancelled: () -> Boolean = { false }): Boolean {
        check(!closed)
        require(jobs[job.output] === job) { "Unknown or already consumed editing job" }
        require(job.output.parentFile == directory && !Files.isSymbolicLink(job.output.toPath())) { "Foreign editing result" }
        if (job.revision != revision) { jobs.remove(job.output);job.output.delete(); return false }
        val expectedInput = stageIdentities.filterKeys { it < job.stage }.values.lastOrNull() ?: originalIdentity
        check(job.input.canonicalPath == expectedInput.path && DraftJournal.identity(job.input,cancelled) == expectedInput) {
            "Draft input changed during processing"
        }
        val info = WavIO.read(job.output)
        require(info.dataSize > 0) { "Empty editing result" }
        require(info.sampleRate == originalFormat.sampleRate && info.channels == originalFormat.channels &&
            info.bits == originalFormat.bits && info.encoding == originalFormat.encoding) {
            "Editing stage changed the audio format; explicit format conversion is required"
        }
        val target = File(directory, "stage_" + job.stage + "_" + UUID.randomUUID() + ".wav")
        // Stage the new result first; a failed rename must not discard the accepted draft.
        Files.move(job.output.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        val next: Map<Int, DraftJournal.Identity>
        try {
            java.io.RandomAccessFile(target, "rw").use { it.fd.sync() }
            val identity = DraftJournal.identity(target,cancelled)
            next = stageIdentities.filterKeys { it < job.stage } + (job.stage to identity)
            journalCommit(directory, DraftJournal.Snapshot(originalIdentity, revision + 1, next))
        } catch (e: Exception) { target.delete(); throw e }
        // After commit, target is recoverable accepted audio. Never delete it in rollback cleanup.
        val obsolete = stages.keys.filter { it >= job.stage }.mapNotNull { stages.remove(it) }
        stageIdentities.clear(); stageIdentities.putAll(next)
        revision++
        stages[job.stage] = target
        jobs.remove(job.output)
        obsolete.forEach { file -> runCatching { deleteStage(file) } }
        return true
    }

    @Synchronized fun invalidateFrom(stage: Int) {
        check(!closed); require(stage >= 0)
        val next = stageIdentities.filterKeys { it < stage }
        journalCommit(directory, DraftJournal.Snapshot(originalIdentity, revision + 1, next))
        stageIdentities.clear(); stageIdentities.putAll(next)
        revision++
        val obsolete = stages.keys.filter { it >= stage }.mapNotNull { stages.remove(it) }
        // Logical invalidation is complete before cleanup. A locked stale file stays
        // isolated in this workspace and is retried by close, never used as input.
        obsolete.forEach { file -> runCatching { deleteStage(file) } }
    }

    @Synchronized fun inputBefore(stage: Int): File {check(!closed);return stages.filterKeys { it<stage }.values.lastOrNull() ?: original}

    @Synchronized fun latest(): File { check(!closed); return stages.values.lastOrNull() ?: original }

    /** Save as a distinct file. Never overwrites the recording or an existing output. */
    @Synchronized fun saveAs(destination: File, cancelled: () -> Boolean = { false }) {
        check(!closed)
        require(destination.canonicalFile != original.canonicalFile) { "Choose a new output filename" }
        val source = latest()
        val expected = stageIdentities.values.lastOrNull() ?: originalIdentity
        VerifiedAudioCopy.save(source, expected, destination, directory, cancelled)
    }

    @Synchronized override fun close() {
        if (closed) return
        DraftWorkspace.remove(directory)
        closed = true
        stages.clear();jobs.clear()
    }
}
