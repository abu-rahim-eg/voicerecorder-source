package com.fathi.voicerecorder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as D
import java.util.concurrent.CancellationException

/** The one folder he picks for the large models, so they survive the app being deleted.
 * Exact file names only. Never searches the device, never moves or deletes an existing file. */
internal object ModelFolder {
    private const val PREF = "model_folder"

    private fun prefs(context: Context) = context.getSharedPreferences(PREF, 0)

    fun selected(context: Context): Uri? = prefs(context).getString("tree", null)?.let(Uri::parse)

    /** Keeps the read and write grant, so a model can also be saved into this folder later. */
    fun choose(context: Context, tree: Uri) {
        val resolver = context.contentResolver
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val root = D.buildDocumentUriUsingTree(tree, D.getTreeDocumentId(tree))
        resolver.query(root, arrayOf(D.Document.COLUMN_MIME_TYPE, D.Document.COLUMN_FLAGS), null, null, null)?.use { cursor ->
            check(cursor.moveToFirst() && cursor.getString(0) == D.Document.MIME_TYPE_DIR) { "That is not a folder. Choose a folder for the models." }
        } ?: error("That folder could not be opened. Choose it again.")
        check(prefs(context).edit().putString("tree", tree.toString()).commit()) { "Could not save the models folder choice" }
        AppLog.log("Models folder chosen: " + describe(context))
    }

    fun clear(context: Context) {
        check(prefs(context).edit().remove("tree").commit()) { "Could not clear the models folder choice" }
    }

    /** What he hears when the folder is described: its own name, or that nothing is chosen. */
    fun describe(context: Context): String {
        val tree = selected(context) ?: return "no models folder chosen yet"
        val id = runCatching { D.getTreeDocumentId(tree) }.getOrNull() ?: return "no models folder chosen yet"
        val name = id.substringAfterLast(':').substringAfterLast('/').ifBlank { id.substringAfterLast('/') }
        return if (name.isBlank()) "the folder you chose" else "the folder named " + name
    }

    private fun children(context: Context, tree: Uri): Uri = D.buildChildDocumentsUriUsingTree(tree, D.getTreeDocumentId(tree))

    /** The exact-name document at the top of the chosen folder, or null. Never a partial or fuzzy match. */
    fun find(context: Context, name: String, cancelled: () -> Boolean = { false }): Uri? {
        val tree = selected(context) ?: return null
        if (cancelled()) throw CancellationException("Model folder scan cancelled")
        context.contentResolver.query(children(context, tree), arrayOf(D.Document.COLUMN_DOCUMENT_ID, D.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cancelled()) throw CancellationException("Model folder scan cancelled")
                if (cursor.getString(1) == name) return D.buildDocumentUriUsingTree(tree, cursor.getString(0))
            }
        } ?: throw java.io.IOException("The models folder could not be read. Choose it again.")
        return null
    }

    /** True when a document with this exact name and size is in the folder. Cheap enough for start-up. */
    fun has(context: Context, name: String, bytes: Int, cancelled: () -> Boolean = { false }): Boolean {
        val uri = find(context, name, cancelled) ?: return false
        return context.contentResolver.query(uri, arrayOf(D.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
            cursor.moveToFirst() && !cursor.isNull(0) && cursor.getLong(0) == bytes.toLong()
        } ?: false
    }

    /** Reads and verifies a model straight from the folder. No copy is written anywhere. */
    fun read(context: Context, name: String, bytes: Int, sha: String, cancelled: () -> Boolean = { false }): ByteArray? {
        val uri = find(context, name, cancelled) ?: return null
        val stream = context.contentResolver.openInputStream(uri) ?: throw java.io.IOException("The model " + name + " could not be opened from the models folder.")
        val data = stream.use { PinnedModelBytes.read(it, bytes, sha, cancelled) }
        AppLog.log("Model read from the chosen models folder: " + name + ", " + data.size + " bytes")
        return data
    }

    /** Saves a verified model into the folder. An existing file is never overwritten. */
    fun save(context: Context, name: String, bytes: ByteArray, sha: String, cancelled: () -> Boolean = { false }): Uri {
        val tree = selected(context) ?: error("Choose a models folder first")
        if (cancelled()) throw CancellationException("Model save cancelled")
        find(context, name, cancelled)?.let { existing ->
            val same = context.contentResolver.openInputStream(existing)?.use { PinnedModelBytes.read(it, bytes.size, sha, cancelled) }
            if (same != null) return existing
            error("The models folder already holds a different file named " + name + ". Rename or remove it, then download again.")
        }
        val resolver = context.contentResolver
        val parent = D.buildDocumentUriUsingTree(tree, D.getTreeDocumentId(tree))
        val made = D.createDocument(resolver, parent, "application/octet-stream", name) ?: error("The model could not be created in the models folder")
        var complete = false
        try {
            var empty = false
            resolver.query(made, arrayOf(D.Document.COLUMN_SIZE, D.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
                empty = cursor.moveToFirst() && !cursor.isNull(0) && cursor.getLong(0) == 0L && cursor.getString(1) == name
            }
            check(empty) { "The models folder returned an existing file; nothing was written" }
            resolver.openOutputStream(made, "w")?.use { out -> out.write(bytes); out.flush() } ?: error("The model could not be written into the models folder")
            if (cancelled()) throw CancellationException("Model save cancelled")
            val written = resolver.openInputStream(made)?.use { PinnedModelBytes.read(it, bytes.size, sha, cancelled) }
                ?: error("The saved model could not be read back")
            check(written.size == bytes.size) { "The saved model does not match its pin" }
            complete = true
            AppLog.log("Model saved into the chosen models folder: " + name + ", " + bytes.size + " bytes")
            return made
        } finally {
            if (!complete) runCatching { D.deleteDocument(resolver, made) }
        }
    }
}
