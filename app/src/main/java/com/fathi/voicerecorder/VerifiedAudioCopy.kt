package com.fathi.voicerecorder

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Publishes a checked separate copy. Never changes or replaces the source/destination. */
internal object VerifiedAudioCopy {
    fun save(source: File, expected: DraftJournal.Identity, destination: File,
             forbiddenDirectory: File? = null, cancelled: () -> Boolean = { false }) {
        require(destination.canonicalFile != source.canonicalFile && !destination.exists() &&
            !Files.isSymbolicLink(destination.toPath())) { "Choose a new output filename" }
        if (forbiddenDirectory != null) require(!destination.canonicalFile.toPath()
                .startsWith(forbiddenDirectory.canonicalFile.toPath())) { "Save outside the temporary editing workspace" }
        check(DraftJournal.identity(source,cancelled) == expected) { "Draft source changed before save" }
        WavIO.read(source)
        val parent=destination.absoluteFile.parentFile ?: error("Output directory missing")
        check(parent.isDirectory) { "Output directory missing" }
        val temporary=File.createTempFile(".draft_save_", ".wav",parent)
        try {
            source.inputStream().use { input -> FileOutputStream(temporary).use { output ->
                val buffer=ByteArray(64*1024);var copied=0L
                while (true) {
                    if (cancelled()) throw CancellationException("Audio save cancelled")
                    val n=input.read(buffer);if (n < 0) break
                    if (n > 0) {
                        check(n.toLong() <= expected.length-copied) { "Draft source grew while saving" }
                        output.write(buffer,0,n);copied+=n
                    }
                }
                check(copied == expected.length) { "Draft source shrank while saving" }
                output.fd.sync()
            } }
            WavIO.read(temporary)
            val copied=DraftJournal.identity(temporary,cancelled)
            check(copied.length == expected.length && copied.sha256 == expected.sha256) { "Draft source changed while saving" }
            if (cancelled()) throw CancellationException("Audio save cancelled")
            Files.move(temporary.toPath(),destination.toPath())
        } finally { temporary.delete() }
    }
}

/** Exports only a freshly revalidated accepted audio snapshot, never unfinished processor settings. */
internal object DraftRecovery {
    fun exportLatest(directory: File, destination: File, cancelled: () -> Boolean = { false }) {
        val inspection=DraftJournal.inspect(directory,cancelled)
        val snapshot=inspection.snapshot ?: error(inspection.issue ?: "Draft unavailable")
        val latest=snapshot.stages.toSortedMap().values.lastOrNull() ?: snapshot.original
        // Protect the original even if a caller supplied a different path through an alias.
        require(destination.canonicalPath != snapshot.original.path) { "Choose a separate output file" }
        VerifiedAudioCopy.save(File(latest.path),latest,destination,directory,cancelled)
    }
}
