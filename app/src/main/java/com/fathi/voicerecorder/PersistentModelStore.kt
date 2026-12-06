package com.fathi.voicerecorder

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Immutable pinned data only, never executable libraries. Existing user files are never replaced. */
internal class PersistentModelStore(private val root: File) {
    enum class Status { MISSING, VERIFIED, INVALID, UNAVAILABLE }
    /** Read-only open check. Never creates, overwrites or removes a user file. */
    fun inspect(name: String,size: Int,sha: String,cancelled: () -> Boolean = {false}): Status {
        require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))
        PinnedModelBytes.validateMetadata(size,sha)
        if(cancelled()) throw CancellationException("Model inspection cancelled")
        return try {
            if(Files.isSymbolicLink(root.toPath())) return Status.INVALID
            val folder=File(root,"النمازج")
            if(Files.isSymbolicLink(folder.toPath())) return Status.INVALID
            val file=File(folder,name)
            if(Files.isSymbolicLink(file.toPath())) return Status.INVALID
            if(!file.exists()) return Status.MISSING
            if(!file.isFile) return Status.INVALID
            file.inputStream().use { PinnedModelBytes.read(it,size,sha,cancelled) }
            Status.VERIFIED
        } catch(e: CancellationException) {throw e}
        catch(_:SecurityException) {Status.UNAVAILABLE}
        catch(_:Exception) {Status.INVALID}
    }
    @Synchronized fun load(name: String, size: Int, sha: String, seed: () -> InputStream, cancelled: () -> Boolean = {false}): ByteArray {
        require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))
        PinnedModelBytes.validateMetadata(size,sha)
        if(cancelled()) throw CancellationException("Model loading cancelled")
        check(!Files.isSymbolicLink(root.toPath())) { "Model root must not be a symbolic link" }
        check(root.isDirectory || root.mkdirs()) { "Model folder unavailable" }
        val models = File(root, "النمازج")
        val tools = File(root, "الادوات")
        for (folder in listOf(models, tools)) {
            check(!Files.isSymbolicLink(folder.toPath()) && (folder.isDirectory || folder.mkdir())) { "Model/tools folder unavailable" }
        }
        val target = File(models, name)
        fun checked(file: File) = file.inputStream().use { PinnedModelBytes.read(it, size, sha, cancelled) }
        if (target.exists() || Files.isSymbolicLink(target.toPath())) {
            check(target.isFile && !Files.isSymbolicLink(target.toPath())) { "Existing model is not a regular file; unchanged" }
            return try { checked(target) } catch (e: CancellationException) { throw e }
            catch (e: Exception) { throw IllegalStateException("Existing model failed integrity checks; kept unchanged: " + target.name, e) }
        }
        if(cancelled()) throw CancellationException("Model loading cancelled")
        val bytes = seed().use { PinnedModelBytes.read(it, size, sha, cancelled) }
        val temporary = File.createTempFile(".model_", ".part", models)
        try {
            java.io.FileOutputStream(temporary).use { out -> out.write(bytes); out.fd.sync() }
            checked(temporary)
            if (cancelled()) throw CancellationException("Model save cancelled")
            // No REPLACE_EXISTING. A concurrent creator wins; its bytes must still validate.
            try { Files.move(temporary.toPath(), target.toPath()) }
            catch (e: java.nio.file.FileAlreadyExistsException) {
                check(!Files.isSymbolicLink(target.toPath()) && target.isFile)
                return checked(target)
            }
            return bytes
        } finally { temporary.delete() }
    }
}
