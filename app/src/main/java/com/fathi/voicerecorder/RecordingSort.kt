package com.fathi.voicerecorder

import java.util.Locale

/** Sort choices for the Recordings tab. NEWEST is the original order and the default. Pure, so it can be unit tested. */
internal enum class RecordingSort(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    NAME_AZ("Name A to Z"),
    NAME_ZA("Name Z to A"),
    LONGEST("Longest first"),
    SHORTEST("Shortest first");

    fun sort(list: List<Recording>): List<Recording> {
        val byName = compareBy<Recording> { it.name.lowercase(Locale.ROOT) }.thenBy { it.name }
        return when (this) {
            NEWEST -> list.sortedByDescending { it.lastModified }
            OLDEST -> list.sortedBy { it.lastModified }
            NAME_AZ -> list.sortedWith(byName)
            NAME_ZA -> list.sortedWith(byName.reversed())
            LONGEST -> list.sortedWith(compareByDescending<Recording> { it.durationMs }.thenByDescending { it.lastModified })
            SHORTEST -> list.sortedWith(compareBy<Recording> { it.durationMs }.thenByDescending { it.lastModified })
        }
    }

    fun next(): RecordingSort = values()[(ordinal + 1) % values().size]

    companion object {
        fun fromName(name: String?): RecordingSort = values().firstOrNull { it.name == name } ?: NEWEST
    }
}
