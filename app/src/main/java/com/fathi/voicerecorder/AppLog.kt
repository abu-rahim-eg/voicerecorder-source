package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private val lines = mutableListOf<String>()
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private var file: File? = null
    private var bounded: BoundedLogFile? = null
    private val nl = System.lineSeparator()

    @Synchronized fun init(ctx: Context) {
        val f = File(ctx.filesDir, "app.log")
        file = f
        bounded = BoundedLogFile(f)
        try { synchronized(lines) { lines.clear();lines.addAll(bounded!!.recentLines()) } }
        catch (_: Exception) { }

    }

    @Synchronized fun log(msg: String) {
        val line = fmt.format(Date()) + "  " + msg.replace('\n', ' ').replace('\r', ' ').take(4000)
        synchronized(lines) {
            lines.add(line)
            if (lines.size > 1000) lines.removeAt(0)
        }
        try { bounded?.append(line) } catch (_: Exception) {}
    }

    fun error(msg: String, t: Throwable? = null) = log("ERROR: " + msg + " " + ErrorSummary.describe(t))

    fun all(): String = synchronized(lines) { lines.joinToString(nl) }

    /** Newest first, because a reader who listens to the log wants the last event first. */
    fun allNewestFirst(): String = synchronized(lines) { lines.asReversed().joinToString(nl) }

    /** The last errors, newest first. Used by the spoken diagnostics action. */
    fun lastErrors(limit: Int = 20): String = synchronized(lines) {
        val found = errorsOf(lines, limit)
        if (found.isEmpty()) "No errors in the log" else found.joinToString(nl)
    }

    /** Pure helper so the newest-first error selection can be tested without a device. */
    fun errorsOf(source: List<String>, limit: Int): List<String> =
        source.asReversed().filter { it.contains("ERROR:") }.take(limit.coerceIn(1, 200))

    @Synchronized fun clear() {
        synchronized(lines) { lines.clear() }
        try { bounded?.clear() } catch (_: Exception) {}
    }

    fun exportToFile(dir: File): File {
        if (!dir.exists()) dir.mkdirs()
        val f = File(dir, "app-log.txt")
        f.writeText(all())
        return f
    }
}
