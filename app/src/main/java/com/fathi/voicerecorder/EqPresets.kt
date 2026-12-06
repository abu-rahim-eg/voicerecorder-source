package com.fathi.voicerecorder

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Explicit named preset storage. Caller chooses its own app directory and confirms replacement in UI. */
internal class EqPresets(private val directory: File) {
    data class Entry(val name: String, val file: File)

    companion object {
        private const val MAX_BYTES=1024*1024
        internal fun readBounded(input: InputStream): String {
            val bytes=ByteArrayOutputStream();val chunk=ByteArray(8192);var total=0
            while(true) {
                val n=input.read(chunk)
                if(n<0) break
                if(n==0) continue
                require(n<=MAX_BYTES-total) { "Preset exceeds byte limit" }
                bytes.write(chunk,0,n);total+=n
            }
            return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
        }
    }
    private fun checkDirectory() {
        require(!Files.isSymbolicLink(directory.toPath())) { "Linked preset directory is not supported" }
    }
    private fun file(name: String): File {
        checkDirectory()
        require(name.isNotBlank() && name == name.trim() && name != "." && name != ".." &&
            name.none { it == '/' || it == '\\' || it.code < 32 }) { "Invalid preset name" }
        val file = File(directory, "$name.eqpreset")
        require(!Files.isSymbolicLink(file.toPath()) && file.canonicalFile.parentFile == directory.canonicalFile) { "Preset outside directory" }
        return file
    }

    @Synchronized fun list(): List<Entry> {
        checkDirectory()
        return StoredDirectoryFiles.list(directory).filter {
            it.isFile && !Files.isSymbolicLink(it.toPath()) && it.extension == "eqpreset"
        }.map { Entry(it.nameWithoutExtension,it) }.sortedBy { it.name }
    }

    @Synchronized fun load(name: String): EqSnapshot {
        val target = file(name)
        require(target.isFile && target.length() <= 1024 * 1024) { "Preset missing or too large" }
        return target.inputStream().use { EqSnapshot.decode(readBounded(it)) }
    }

    /** Name collision returns false; never silently selects a different name or replaces. */
    @Synchronized fun saveNew(name: String, snapshot: EqSnapshot): Boolean {
        val target = file(name)
        if (target.exists()) return false
        ensureDirectory()
        val temporary = stage(snapshot)
        try {
            Files.move(temporary.toPath(), target.toPath())
            return true
        } catch (_: java.nio.file.FileAlreadyExistsException) { return false }
        finally { temporary.delete() }
    }

    /** Expected checksum comes from the exact preset the user chose to replace, not a guessed file. */
    @Synchronized fun replace(name: String, expected: DraftJournal.Identity, snapshot: EqSnapshot): Boolean {
        val target = file(name)
        if (!target.isFile || DraftJournal.identity(target) != expected) return false
        val temporary = stage(snapshot)
        try {
            if (DraftJournal.identity(target) != expected) return false
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
            return true
        } finally { temporary.delete() }
    }

    private fun ensureDirectory() { checkDirectory();check(directory.isDirectory || directory.mkdirs()) { "Preset directory unavailable" } }
    private fun stage(snapshot: EqSnapshot): File {
        checkDirectory()
        val encoded = snapshot.encode().toByteArray(Charsets.UTF_8)
        require(encoded.size<=MAX_BYTES) { "Preset exceeds byte limit" }
        val temporary = File.createTempFile("preset_", ".pending", directory)
        try {
            FileOutputStream(temporary).use { it.write(encoded);it.fd.sync() }
            temporary.inputStream().use { EqSnapshot.decode(readBounded(it)) }
            return temporary
        } catch (e: Exception) { temporary.delete();throw e }
    }
}
