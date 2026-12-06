package com.fathi.voicerecorder

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.channels.Channels
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.READ

/** Explicit known legacy path only. Never creates directories or follows a target symlink.
 * Parent checks are best effort, not an atomic sandbox against concurrent directory swaps. */
internal object ModelInventoryFile {
    fun open(root: File, name: String): InputStream? {
        require(ModelStoragePolicy.installed.any { it.name == name })
        val folder = File(root, "\u0627\u0644\u0646\u0645\u0627\u0632\u062c")
        for (directory in listOf(root, folder)) {
            val path = directory.toPath()
            if (Files.isSymbolicLink(path)) throw IOException("Model inventory directory is a symbolic link")
            if (Files.notExists(path, NOFOLLOW_LINKS)) return null
            if (!Files.isDirectory(path, NOFOLLOW_LINKS)) throw IOException("Model inventory directory unavailable")
        }
        val path = File(folder, name).toPath()
        if (Files.isSymbolicLink(path)) throw IOException("Model inventory target is a symbolic link")
        if (Files.notExists(path, NOFOLLOW_LINKS)) return null
        if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) throw IOException("Model inventory target unavailable")
        return Channels.newInputStream(Files.newByteChannel(path, setOf(READ, NOFOLLOW_LINKS)))
    }
}
