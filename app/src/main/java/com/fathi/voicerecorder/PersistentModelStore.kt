package com.fathi.voicerecorder

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CancellationException

/**
 * Immutable pinned data only, never executable libraries. Existing user files are never replaced.
 * A new download goes into the English models folder under the Studio Pro root. A copy an earlier
 * version installed in the app-private home stays readable there and is reused exactly as it is.
 */
internal class PersistentModelStore(private val root: File, private val legacyRoot: File? = null) {
    enum class Status { MISSING, VERIFIED, INVALID, UNAVAILABLE }
    companion object {
        /** The folder state said in words, so no enum name reaches the user. */
        fun spoken(status: Status): String = when (status) {
        Status.MISSING -> "missing"
        Status.VERIFIED -> "verified"
        Status.INVALID -> "damaged"
        Status.UNAVAILABLE -> "cannot be read"
        }
    }
    private fun modelsFolder() = File(root, MODELS)
    /** Where a model may already be: the English folder first, then the Arabic folder an earlier version used in the same root, then the app-private one. */
    private fun modelFolders(): List<File> {
        val out = mutableListOf(modelsFolder())
        for (candidate in listOf(File(root, LEGACY_MODELS), legacyRoot?.let { File(it, LEGACY_MODELS) })) {
            if (candidate != null && out.none { it.absolutePath == candidate.absolutePath }) out += candidate
        }
        return out
    }
    /** Read-only open check. Never creates, overwrites or removes a user file. */
    fun inspect(name: String,size: Int,sha: String,cancelled: () -> Boolean = {false}): Status {
        require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))
        PinnedModelBytes.validateMetadata(size,sha)
        if(cancelled()) throw CancellationException("Model inspection cancelled")
        return try {
            if(Files.isSymbolicLink(root.toPath())) return Status.INVALID
            var broken = false
            for (folder in modelFolders()) {
                if (Files.isSymbolicLink(folder.toPath())) { broken = true; continue }
                val file = File(folder, name)
                if (!file.exists()) continue
                if (Files.isSymbolicLink(file.toPath()) || !file.isFile) { broken = true; continue }
                try { file.inputStream().use { PinnedModelBytes.read(it,size,sha,cancelled) }; return Status.VERIFIED }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { broken = true }
            }
            if (broken) Status.INVALID else Status.MISSING
        } catch(e: CancellationException) {throw e}
        catch(_:SecurityException) {Status.UNAVAILABLE}
        catch(_:Exception) {Status.INVALID}
    }
    @Synchronized fun load(name: String, size: Int, sha: String, seed: () -> InputStream, cancelled: () -> Boolean = {false}): ByteArray {
        require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))
        PinnedModelBytes.validateMetadata(size,sha)
        if(cancelled()) throw CancellationException("Model loading cancelled")
        check(!Files.isSymbolicLink(root.toPath())) { "Model root must not be a symbolic link" }
        val models = modelsFolder()
        val target = File(models, name)
        fun checked(file: File) = file.inputStream().use { PinnedModelBytes.read(it, size, sha, cancelled) }
        // A verified copy in any known folder is reused where it is: never copied, never replaced, and no folder is created for it.
        for (folder in modelFolders()) {
            val existing = File(folder, name)
            if (!existing.exists() && !Files.isSymbolicLink(existing.toPath())) continue
            check(existing.isFile && !Files.isSymbolicLink(existing.toPath())) { "Existing model is not a regular file; unchanged" }
            return try { checked(existing) } catch (e: CancellationException) { throw e }
            catch (e: Exception) { throw IllegalStateException("Existing model failed integrity checks; kept unchanged: " + existing.name, e) }
        }
        check(root.isDirectory || root.mkdirs()) { "Model folder unavailable" }
        val tools = File(root, TOOLS)
        for (folder in listOf(models, tools)) {
            check(!Files.isSymbolicLink(folder.toPath()) && (folder.isDirectory || folder.mkdir())) { "Model/tools folder unavailable" }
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
    companion object {
        /** The English section inside the Studio Pro root. */
        const val MODELS = "models"
        const val TOOLS = "tools"
        /** The name earlier versions used inside the app-private home. Read only, never created here. */
        const val LEGACY_MODELS = "\u0627\u0644\u0646\u0645\u0627\u0632\u062c"
        fun modelsDir(root: File) = File(root, MODELS)
    }
}
