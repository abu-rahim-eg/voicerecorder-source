package com.fathi.voicerecorder

/** A count with its noun, so a screen reader never says "1 clips" or "1 filters". */
internal fun counted(n: Int, singular: String, plural: String = singular + "s"): String =
    n.toString() + " " + (if (n == 1) singular else plural)

internal fun clipCount(n: Int): String = counted(n, "clip")
internal fun filterCount(n: Int): String = counted(n, "filter")
