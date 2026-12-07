package com.fathi.voicerecorder

/** Audio another app hands to Studio Pro through the Android share sheet.
 * Text only: the activity turns the intent into strings, and nothing is read or copied here. */
internal object SharedAudio {
    const val MAX_FILES = 64
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    /** True for the two share actions this app accepts. */
    fun accepts(action: String?): Boolean = action == ACTION_SEND || action == ACTION_SEND_MULTIPLE

    /** True when a shared address is a document the app may open: a provider document or a plain file path. */
    fun usable(address: String): Boolean {
        val scheme = address.substringBefore(':', missingDelimiterValue = "").lowercase()
        return (scheme == "content" || scheme == "file") && address.length > scheme.length + 1
    }

    /** Every file a share carries, in the order the sharing app gave them.
     * One stream, a list of streams and clip data can arrive together; blanks and repeats are dropped
     * and no more than [MAX_FILES] are taken. */
    fun order(single: String?, multiple: List<String>, clip: List<String>): List<String> {
        val all = ArrayList<String>(multiple.size + clip.size + 1)
        for (address in listOfNotNull(single) + multiple + clip) {
            if (address.isNotBlank() && usable(address)) all += address
        }
        return all.distinct().take(MAX_FILES)
    }

    /** Adds a new share to the files already waiting, newest last. A second share never replaces the first. */
    fun merge(existing: List<String>, incoming: List<String>): List<String> =
        (existing + incoming).filter { it.isNotBlank() && usable(it) }.distinct().take(MAX_FILES)
}
