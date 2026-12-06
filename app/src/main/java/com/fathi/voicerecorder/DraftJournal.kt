package com.fathi.voicerecorder

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties

/** Accepted-audio snapshot journal. Does not serialize processor settings or resume DSP jobs. */
internal object DraftJournal {
    data class Identity(val path: String, val length: Long, val sha256: String)
    data class Snapshot(val original: Identity, val revision: Long, val stages: Map<Int, Identity>)
    data class Inspection(val directory: File, val snapshot: Snapshot?, val issue: String?)
    private const val MANIFEST = "accepted.properties"
    private const val MAX_INVENTORY_BYTES = 256 * 1024

    fun identity(file: File, cancelled: () -> Boolean = { false }): Identity {
        val digest = MessageDigest.getInstance("SHA-256")
        require(file.isFile) { "File unavailable for integrity check" }
        val before = file.length()
        val modified = file.lastModified()
        var count = 0L
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                if (cancelled()) throw java.util.concurrent.CancellationException("File verification cancelled")
                val n = input.read(buffer); if (n < 0) break
                check(n.toLong() <= before-count) { "Draft file grew during integrity check" }
                count += n; digest.update(buffer, 0, n)
            }
        }
        check(file.isFile && count == before && before == file.length() && modified == file.lastModified()) { "Draft file changed during integrity check" }
        return Identity(file.canonicalPath, before, digest.digest().joinToString("") { "%02x".format(it) })
    }

    fun commit(directory: File, snapshot: Snapshot) {
        val properties = Properties().apply {
            setProperty("version", "1"); setProperty("revision", snapshot.revision.toString())
            fun put(prefix: String, value: Identity) {
                setProperty("$prefix.path", value.path); setProperty("$prefix.length", value.length.toString())
                setProperty("$prefix.sha256", value.sha256)
            }
            put("original", snapshot.original)
            setProperty("stages", snapshot.stages.keys.sorted().joinToString(","))
            snapshot.stages.forEach { (stage, value) -> put("stage.$stage", value) }
        }
        require(snapshot.revision >= 0 && snapshot.stages.size <= 1024 && snapshot.stages.keys.all { it >= 0 }) {
            "Invalid draft revision or stage count"
        }
        val encoded=java.io.ByteArrayOutputStream().also { properties.store(it,null) }.toByteArray()
        require(encoded.size <= MAX_INVENTORY_BYTES) { "Draft inventory too large" }
        val temporary = File.createTempFile("journal_", ".pending", directory)
        try {
            FileOutputStream(temporary).use { output -> output.write(encoded); output.fd.sync() }
            Files.move(temporary.toPath(), File(directory, MANIFEST).toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
    }

    /** Read-only and fail-closed: callers must not present unvalidated/orphan audio as accepted. */
    fun inspect(directory: File, cancelled: () -> Boolean = { false }): Inspection = try {
        val manifest = File(directory, MANIFEST)
        require(directory.isDirectory && !Files.isSymbolicLink(directory.toPath()) &&
            manifest.isFile && !Files.isSymbolicLink(manifest.toPath()) && manifest.length() <= MAX_INVENTORY_BYTES) {
            "Draft inventory missing, linked or too large"
        }
        val bytes=java.io.ByteArrayOutputStream()
        FileInputStream(manifest).use { input ->
            val buffer=ByteArray(8192)
            while (true) {
                if (cancelled()) throw java.util.concurrent.CancellationException("Draft inspection cancelled")
                val count=input.read(buffer);if (count < 0) break
                require(count <= MAX_INVENTORY_BYTES-bytes.size()) { "Draft inventory too large" }
                bytes.write(buffer,0,count)
            }
        }
        val properties = object : Properties() {
            override fun put(key: Any, value: Any): Any? {
                require(!containsKey(key)) { "Duplicate draft inventory field" }
                return super.put(key,value)
            }
        }.apply { bytes.toByteArray().inputStream().use { load(it) } }
        require(properties.getProperty("version") == "1") { "Unsupported draft inventory" }
        fun read(prefix: String): Identity {
            val path = requireNotNull(properties.getProperty("$prefix.path"))
            val length = requireNotNull(properties.getProperty("$prefix.length")).toLong()
            val hash = requireNotNull(properties.getProperty("$prefix.sha256"))
            require(length >= 0 && hash.matches(Regex("[0-9a-f]{64}"))) { "Invalid draft identity" }
            return Identity(path, length, hash)
        }
        val original = read("original")
        require(identity(File(original.path),cancelled) == original) { "Original recording changed or unavailable" }
        val originalFormat = WavIO.read(File(original.path))
        val revision = requireNotNull(properties.getProperty("revision")).toLong()
        require(revision >= 0) { "Invalid draft revision" }
        val keys = requireNotNull(properties.getProperty("stages")).let {
            if (it.isEmpty()) emptyList() else it.split(',').map(String::toInt)
        }
        require(keys.size <= 1024 && keys.distinct().size == keys.size && keys.all { it >= 0 }) {
            "Invalid draft stages"
        }
        val stages = keys.associateWith { stage ->
            val expected = read("stage.$stage"); val file = File(expected.path)
            require(file.canonicalFile.parentFile == directory.canonicalFile && file.name.startsWith("stage_")) {
                "Draft stage outside workspace"
            }
            val format = WavIO.read(file)
            require(format.dataSize > 0 && identity(file,cancelled) == expected) { "Draft stage corrupt or changed" }
            require(format.sampleRate == originalFormat.sampleRate && format.channels == originalFormat.channels &&
                format.bits == originalFormat.bits && format.encoding == originalFormat.encoding) {
                "Draft stage format does not match original"
            }
            expected
        }
        Inspection(directory, Snapshot(original, revision, stages), null)
    } catch (e: java.util.concurrent.CancellationException) { throw e }
    catch (e: Exception) { Inspection(directory, null, e.message ?: "Draft recovery failed") }

    /** Scans only immediate draft directories. Never deletes abandoned files automatically. */
    fun discover(root: File, cancelled: () -> Boolean = { false }): List<Inspection> = root.listFiles()?.filter {
        it.isDirectory && !Files.isSymbolicLink(it.toPath()) && it.name.startsWith("draft_")
    }?.map { inspect(it,cancelled) } ?: emptyList()
}
