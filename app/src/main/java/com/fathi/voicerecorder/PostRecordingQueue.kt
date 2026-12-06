package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.nio.file.Files

/** Saved recordings only. Queue consumption never removes or changes the audio file. */
internal class PostRecordingQueue(context: Context) {
    private val prefs=context.getSharedPreferences("post_recording",Context.MODE_PRIVATE)
    companion object { private val lock=Any() }
    fun enqueue(file: File) = synchronized(lock) {
        if(!eligible(file)) return@synchronized false
        val paths=prefs.getStringSet("pending",emptySet())!!.toMutableSet();paths.add(file.absolutePath)
        check(prefs.edit().putStringSet("pending",paths).commit()) { "Could not queue saved recording for enhancement" };true
    }
    fun take(): File? = synchronized(lock) {
        val paths=prefs.getStringSet("pending",emptySet())!!.toMutableSet()
        while(paths.isNotEmpty()) {
            val path=paths.sorted().first();paths.remove(path)
            check(prefs.edit().putStringSet("pending",paths).commit()) { "Could not acknowledge enhancement handoff" }
            val file=File(path)
            if(eligible(file)) return@synchronized file
        }
        null
    }
    private fun eligible(file: File): Boolean = try {
        file.isFile && !Files.isSymbolicLink(file.toPath()) && file.extension.equals("wav",true) &&
            file.canonicalFile.parentFile==RecorderService.recordingsDir().canonicalFile && WavIO.read(file).dataSize>0
    } catch(_: Exception) { false }
}
