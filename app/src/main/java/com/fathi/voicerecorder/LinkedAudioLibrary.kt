package com.fathi.voicerecorder

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/** Persistent read-only document references. Never fabricates filesystem paths or copies audio. */
internal class LinkedAudioLibrary(private val context: Context) {
    data class Entry(val uri: Uri,val name: String,val folder: Boolean)
    private val preferences=context.getSharedPreferences("linked_audio",Context.MODE_PRIVATE)
    fun list(): List<Entry> = (preferences.getStringSet("uris",emptySet()) ?: emptySet()).mapNotNull { encoded ->
        runCatching { val parts=encoded.split('|',limit=3);require(parts.size==3);Entry(Uri.parse(Uri.decode(parts[2])),Uri.decode(parts[1]),parts[0]=="folder") }.getOrNull()
    }.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
    fun add(uri: Uri,folder: Boolean) {
        require(uri.scheme=="content") { "Choose a document from the system picker" }
        context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val label=if(folder) {
            val root=DocumentsContract.buildDocumentUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri))
            context.contentResolver.query(root,arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst())it.getString(0) else null }
        } else context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst())it.getString(0) else null }
        val name=label ?: if(folder) "Linked folder" else "Linked audio"
        val entries=list().filterNot { it.uri==uri }+Entry(uri,name,folder)
        store(entries)
    }
    fun remove(uri: Uri) { store(list().filterNot { it.uri==uri }) }
    private fun store(entries: List<Entry>) {
        val encoded=entries.map { (if(it.folder) "folder" else "file")+"|"+Uri.encode(it.name)+"|"+Uri.encode(it.uri.toString()) }.toSet()
        check(preferences.edit().putStringSet("uris",encoded).commit()) { "Could not save library links" }
    }
    /** Direct children only, capped to keep provider queries and UI bounded. */
    fun children(folder: Uri,cancelled: ()->Boolean={false}): List<Entry> {
        fun checkCancel(){if(cancelled())throw java.util.concurrent.CancellationException("Linked folder listing cancelled")}
        checkCancel()
        val id=if(DocumentsContract.isDocumentUri(context,folder))DocumentsContract.getDocumentId(folder) else DocumentsContract.getTreeDocumentId(folder)
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(folder,id)
        val result=mutableListOf<Entry>()
        context.contentResolver.query(children,arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE),null,null,null)?.use { cursor ->
            var scanned=0
            while(true) {
                checkCancel()
                if(!cursor.moveToNext())break
                require(scanned++<1000) { "Folder has too many entries. Choose a smaller subfolder." }
                val name=cursor.getString(1) ?: "Unnamed document";val mime=cursor.getString(2) ?: ""
                val isFolder=mime==DocumentsContract.Document.MIME_TYPE_DIR
                if(isFolder || mime.startsWith("audio/") || name.substringAfterLast('.').lowercase(java.util.Locale.ROOT) in setOf("wav","flac","mp3","m4a","ogg","amr","opus")) result.add(Entry(DocumentsContract.buildDocumentUriUsingTree(folder,cursor.getString(0)),name,isFolder))
            }
        } ?: error("Folder provider did not return a listing")
        checkCancel()
        return result.sortedWith(compareByDescending<Entry> { it.folder }.thenBy { it.name.lowercase(java.util.Locale.ROOT) })
    }
}
