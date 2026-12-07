package com.fathi.voicerecorder

/** One message for a whole multi-file import. Every skipped file is named once, with its reason, and the count is
 * said out loud, so a run that skips several files never turns into one message per file. */
internal object MultiImportSummary {
    fun text(copied: Int, total: Int, notCopied: List<String>): String {
        require(copied in 0..total && total >= 0)
        val done = "Copied " + copied + " of " + total + " files into the recordings folder."
        if (notCopied.isEmpty()) return done
        val lead = if (notCopied.size == 1) "One file was not copied: " else notCopied.size.toString() + " files were not copied: "
        return done + " " + lead + notCopied.joinToString("; ") + "."
    }
}
