package com.fathi.voicerecorder.ui

/** Settings sentences that have to say the right cause, kept pure so a check can hold them. */
internal object SettingsCopy {
    /** A failed read of the device declarations is not the same as a device that declares nothing. */
    fun declarationsUnreadable(reason: String?): String =
        "Could not read the audio format declarations for this device, so no rates or qualities are offered here. " +
            (if (reason.isNullOrBlank()) "The device did not say why." else "Reason: " + reason + ".") +
            " Nothing was changed. Open this settings category again to read them again."

    /** Clearing the log cannot be undone, so the window says so before it happens. */
    const val CLEAR_LOG_QUESTION = "Clear the whole log? This cannot be undone."
}
