package com.fathi.voicerecorder

import java.io.File

/** The end he set in the preview window, for one source file. A render of that file stops there, the same way playback does.
 * It belongs to the open window: it is not saved with the file, not saved with the project, and forgotten when the window closes. */
internal object RenderEnd {
    @Volatile private var path: String? = null
    @Volatile private var endMs: Long = 0L

    private fun canonical(sourcePath: String?): String? =
        sourcePath?.let { runCatching { File(it).canonicalPath }.getOrNull() }

    /** Called by the preview window whenever its end field changes. A zero or negative end means no bound. */
    fun setPath(sourcePath: String?, endMs: Long) {
        path = canonical(sourcePath)
        this.endMs = if (endMs > 0L) endMs else 0L
    }

    /** The window is closing: the bound goes with it, but only if it is still this window's. */
    fun clear(sourcePath: String?) {
        val mine = canonical(sourcePath)
        if (mine != null && mine == path) { path = null; endMs = 0L }
    }

    /** The end set for this source in milliseconds, or zero when this file has no bound. */
    fun endFor(source: File): Long {
        val p = runCatching { source.canonicalPath }.getOrNull() ?: return 0L
        return if (p == path) endMs else 0L
    }

    /** How many frames of this source a render may produce: the end, or the whole file when none is set. */
    fun framesFor(source: File, sampleRate: Int, totalFrames: Long): Long {
        require(sampleRate > 0) { "Sample rate must be positive" }
        require(totalFrames > 0L) { "Source has no audio" }
        val ms = endFor(source)
        if (ms <= 0L) return totalFrames
        return (ms * sampleRate / 1000L).coerceIn(1L, totalFrames)
    }
}
