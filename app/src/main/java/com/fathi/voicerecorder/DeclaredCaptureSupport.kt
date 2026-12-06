package com.fathi.voicerecorder

/** A declaration for one route, not proof of routing, simultaneous support or a recording trial. */
data class InputDeclaration(
    val id: Int,
    val label: String,
    val rates: Set<Int>,
    val channels: Set<Int>,
    val encodings: Set<Int>
) {
    fun accepts(rate: Int, count: Int, encoding: Int): Boolean =
        rate > 0 && count in 1..2 && encoding > 0 &&
            (rates.isEmpty() || rate in rates) &&
            (channels.isEmpty() || count in channels) &&
            (encodings.isEmpty() || encoding in encodings)
}

data class DeclaredCaptureSupport(
    val inputCandidates: List<String>,
    val encoderCandidates: List<String>,
    val minimumBufferBytes: Int?,
    val issues: List<String>
) {
    // A declaration is never promoted to a successful trial.
    val trialVerified: Boolean get() = false
}
