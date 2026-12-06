package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.FileVisitResult
import java.nio.file.attribute.BasicFileAttributes
import java.io.IOException

/** Delete only workspace entries. Symbolic links are removed, never traversed. */
internal object DraftWorkspace {
    fun remove(directory: File) {
        val root=directory.toPath()
        if (!Files.exists(root,java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(root,object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                Files.delete(file)
                return FileVisitResult.CONTINUE
            }
            override fun postVisitDirectory(dir: Path, exception: IOException?): FileVisitResult {
                if (exception != null) throw exception
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }
}
