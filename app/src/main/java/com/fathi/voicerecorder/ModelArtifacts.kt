package com.fathi.voicerecorder

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Integrity layer only. No bundled model, network request, license approval or inference engine. */
internal class ModelArtifacts(private val root: File) {
    data class Spec(val filename: String, val bytes: Long, val sha256: String,
                    val sourceUrl: String, val revision: String, val license: String) {
        init {
            require(filename.isNotBlank() && filename != "." && filename != ".." &&
                filename.none { it == '/' || it == '\\' || it.code < 32 }) { "Invalid model filename" }
            require(bytes > 0 && sha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid model integrity metadata" }
            val source = try { java.net.URI(sourceUrl) } catch (_: Exception) { null }
            require(source != null && source.scheme == "https" && !source.host.isNullOrBlank() &&
                source.rawUserInfo == null && source.fragment == null && revision.isNotBlank() && license.isNotBlank()) {
                "Model source, revision and license must be pinned"
            }
        }
    }
    enum class Status { MISSING, VALID, INVALID }

    private fun target(spec: Spec): File = File(root,spec.filename).also {
        require(it.canonicalFile.parentFile == root.canonicalFile && !Files.isSymbolicLink(it.toPath())) {
            "Model path outside storage"
        }
    }

    fun inspect(spec: Spec, cancelled: () -> Boolean = { false }): Status {
        val file=target(spec)
        if (!file.exists()) return Status.MISSING
        if (!file.isFile || file.length() != spec.bytes) return Status.INVALID
        return if (file.inputStream().use { hash(it,spec.bytes,cancelled) } == spec.sha256)
            Status.VALID else Status.INVALID
    }

    /** Caller owns fetching from the reviewed source. Existing good files are never redownloaded here. */
    @Synchronized fun install(spec: Spec, cancelled: () -> Boolean = { false }, open: () -> InputStream): Boolean {
        if (inspect(spec,cancelled) == Status.VALID) return false
        check(root.isDirectory || root.mkdirs()) { "Model storage unavailable" }
        val file=target(spec)
        val temporary=File.createTempFile("model_", ".pending",root)
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            open().use { input -> FileOutputStream(temporary).use { output ->
                val buffer=ByteArray(64*1024);var copied=0L
                while (true) {
                    if (cancelled()) throw CancellationException("Model installation cancelled")
                    val n=input.read(buffer)
                    if (n < 0) break
                    if (n == 0) continue
                    require(n.toLong() <= spec.bytes-copied) { "Model exceeds expected size" }
                    output.write(buffer,0,n);digest.update(buffer,0,n);copied+=n
                }
                require(copied == spec.bytes && hex(digest.digest()) == spec.sha256) { "Model integrity mismatch" }
                output.fd.sync()
            } }
            if (cancelled()) throw CancellationException("Model installation cancelled")
            Files.move(temporary.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            return true
        } finally { temporary.delete() }
    }

    private fun hash(input: InputStream, size: Long, cancelled: () -> Boolean): String {
        val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(64*1024);var count=0L
        while (true) {
            if (cancelled()) throw CancellationException("Model verification cancelled")
            val n=input.read(buffer);if (n < 0) break
            if (n == 0) continue
            require(n.toLong() <= size-count) { "Model changed during verification" }
            count+=n;digest.update(buffer,0,n)
        }
        require(count == size) { "Model changed during verification" }
        return hex(digest.digest())
    }
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
