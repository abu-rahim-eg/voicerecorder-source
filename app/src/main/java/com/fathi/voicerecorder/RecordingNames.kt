package com.fathi.voicerecorder

import java.io.File

internal object RecordingNames {
    fun rename(original: File, requested: String, expectedSize: Long, expectedModified: Long): File? {
        val target = renamedFile(original, requested) ?: return null
        RecordingDelete.verify(original, expectedSize, expectedModified)
        java.nio.file.Files.move(original.toPath(), target.toPath())
        return target
    }

    fun renamedFile(original: File, requested: String): File? {
        val clean = requested.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || clean.startsWith("temp_") ||
            clean.any { it == '/' || it == '\\' || it.code < 32 }) return null
        val parent = original.parentFile ?: return null
        val extension = original.extension
        val target = File(parent, if (extension.isEmpty()) clean else "$clean.$extension")
        return if (!java.nio.file.Files.isSymbolicLink(target.toPath()) &&
            target.canonicalFile.parentFile == parent.canonicalFile) target else null
    }
}
