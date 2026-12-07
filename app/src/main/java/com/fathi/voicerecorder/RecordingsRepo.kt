package com.fathi.voicerecorder

import android.media.MediaMetadataRetriever
import java.io.File

data class Recording(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val ext: String,
    val durationMs: Long
)

object RecordingsRepo {
    internal fun duration(f: File): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            try { r.release() } catch (e: Exception) { AppLog.error("Metadata reader release failed",e) }
        }
    }

    /** The folders the library reads: the Studio Pro recordings folder first, then the older folder so nothing disappears. */
    fun folders(): List<File> {
        val primary = RecorderService.recordingsDir()
        val legacy = StudioPro.legacyRecordings()
        return listOf(primary) + if (legacy.isDirectory && legacy.canonicalFile != primary.canonicalFile) listOf(legacy) else emptyList()
    }

    fun list(): List<Recording> {
        val seen = LinkedHashMap<String, File>()
        var failure: java.io.IOException? = null
        for (dir in folders()) {
            try {
                RecordingLibraryFiles.list(dir).forEach { seen.putIfAbsent(it.absolutePath, it) }
            } catch (e: java.io.IOException) {
                if (failure == null) failure = e
            }
        }
        if (seen.isEmpty()) failure?.let { throw it }
        return seen.values.sortedByDescending { it.lastModified() }
            .map {
                Recording(it, it.name, it.length(), it.lastModified(), it.extension.lowercase(java.util.Locale.ROOT), duration(it))
            }
    }

    fun rename(rec: Recording, newName: String): Boolean {
        return try {
            val target = RecordingNames.rename(rec.file, newName, rec.sizeBytes, rec.lastModified) ?: return false
            AppLog.log("Local recording renamed: "+rec.name+" to "+target.name)
            true
        } catch (e: Exception) {
            AppLog.error("Could not rename recording", e)
            false
        }
    }

    fun delete(rec: Recording): Boolean = try {
        AppLog.log("Delete local recording requested: "+rec.name)
        RecordingDelete.remove(rec.file,rec.sizeBytes,rec.lastModified).also{if(it)AppLog.log("Local recording deleted: "+rec.name)else AppLog.error("Local recording deletion refused or unavailable: "+rec.name)}
    }catch(e:Exception){AppLog.error("Could not delete local recording",e);false}
}
