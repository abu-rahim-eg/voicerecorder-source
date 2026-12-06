package com.fathi.voicerecorder

/** Which chain filters the file options menu names explicitly. Every filter of the all-filters
 * window must appear here, either with its own window or as a named settings-and-preview entry. */
internal object FilterMenuCoverage {
    val dedicated: Set<OrderedAudioEffects.Kind> = setOf(
        OrderedAudioEffects.Kind.ROOM, OrderedAudioEffects.Kind.SILERO, OrderedAudioEffects.Kind.HUM,
        OrderedAudioEffects.Kind.CLICK, OrderedAudioEffects.Kind.BREATH, OrderedAudioEffects.Kind.PLOSIVE,
        OrderedAudioEffects.Kind.EQ, OrderedAudioEffects.Kind.COMPRESSOR, OrderedAudioEffects.Kind.DEESSER,
        OrderedAudioEffects.Kind.SATURATION, OrderedAudioEffects.Kind.LIMITER, OrderedAudioEffects.Kind.NORMALIZE,
        OrderedAudioEffects.Kind.GAPS, OrderedAudioEffects.Kind.FADE, OrderedAudioEffects.Kind.TRIM,
        OrderedAudioEffects.Kind.CROSSFADE, OrderedAudioEffects.Kind.TEMPO_PITCH
    )
    /** Named entries that open the all-filters window with only this filter selected. */
    val named: List<OrderedAudioEffects.Kind> = listOf(
        OrderedAudioEffects.Kind.DEEPFILTER, OrderedAudioEffects.Kind.FULLSUBNET, OrderedAudioEffects.Kind.GTCRN,
        OrderedAudioEffects.Kind.NOISE_GATE, OrderedAudioEffects.Kind.MULTIBAND,
        OrderedAudioEffects.Kind.GAIN, OrderedAudioEffects.Kind.BALANCE, OrderedAudioEffects.Kind.PAN_RANGE, OrderedAudioEffects.Kind.PEAK_MATCH,
        OrderedAudioEffects.Kind.SILENCE, OrderedAudioEffects.Kind.DELETE
    )
    fun forCategory(c: OrderedAudioEffects.Category) = named.filter { it.category == c }
    fun uncovered() = OrderedAudioEffects.Kind.values().filter { it !in dedicated && it !in named }
}
