package com.fathi.voicerecorder

import java.io.File
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Preserve interrupted continuation audio under a visible unique name, never replace a file. */
internal object RecoveryFiles {
    fun preserve(addition: File): File {
        require(addition.isFile && !Files.isSymbolicLink(addition.toPath())) { "Additional recording unavailable" }
        val parent = addition.parentFile ?: error("Recovery directory unavailable")
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        var number = 1
        var target = File(parent, "recovered_recording_" + stamp + "." + addition.extension)
        while (target.exists() || Files.isSymbolicLink(target.toPath())) {
            target = File(parent, "recovered_recording_" + stamp + "_" + number++ + "." + addition.extension)
        }
        return try { Files.move(addition.toPath(),target.toPath());target }
        catch (_: Exception) { addition }
    }
}
