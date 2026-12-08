package com.fathi.voicerecorder

/** Historical inventory only. Never confers current verification or cleanup authority. */
internal object ModelInventoryHistory {
    class Snapshot(val capturedAtMillis: Long, observations: List<ModelPlacementInventory.Observation>) {
        val observations: List<ModelPlacementInventory.Observation> = java.util.Collections.unmodifiableList(ArrayList(observations))
        init {
            require(capturedAtMillis > 0 && observations.size <= 128)
            require(observations.all { it.artifact.length in 1..256 && it.location.length in 1..1024 && it.artifact.isNotBlank() && it.location.isNotBlank() })
            require(observations.map { it.artifact to it.location }.distinct().size == observations.size)
        }
    }
    enum class Kind { ADDED, NOT_OBSERVED, CHANGED, SAME }
    /** What changed, said in words, so no enum name reaches the user. */
    fun spoken(kind: Kind): String = when (kind) {
        Kind.ADDED -> "added"
        Kind.NOT_OBSERVED -> "not observed"
        Kind.CHANGED -> "changed"
        Kind.SAME -> "same"
    }
    data class Change(val artifact: String, val location: String, val kind: Kind,
                      val previous: ModelPlacementInventory.Observation?, val current: ModelPlacementInventory.Observation?)
    data class Comparison(val previousAtMillis: Long, val currentAtMillis: Long, val changes: List<Change>)

    fun capture(atMillis: Long, observations: List<ModelPlacementInventory.Observation>): Snapshot =
        Snapshot(atMillis, observations.toList())

    fun compare(previous: Snapshot, current: Snapshot): Comparison {
        require(current.capturedAtMillis >= previous.capturedAtMillis) { "Current inventory predates saved inventory" }
        val before = previous.observations.associateBy { it.artifact to it.location }
        val after = current.observations.associateBy { it.artifact to it.location }
        val keys = (before.keys + after.keys).sortedWith(compareBy({ it.first }, { it.second }))
        return Comparison(previous.capturedAtMillis, current.capturedAtMillis, keys.map { key ->
            val old = before[key]; val now = after[key]
            val kind = when {
                old == null -> Kind.ADDED
                now == null -> Kind.NOT_OBSERVED
                old != now -> Kind.CHANGED
                else -> Kind.SAME
            }
            Change(key.first, key.second, kind, old, now)
        })
    }
}
