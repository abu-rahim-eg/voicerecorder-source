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

    fun list(): List<Recording> {
        val dir = RecorderService.recordingsDir()
        return RecordingLibraryFiles.list(dir)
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
