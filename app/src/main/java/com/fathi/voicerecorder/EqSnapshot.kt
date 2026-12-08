package com.fathi.voicerecorder

/** Existing preference representation, decoded fully before changing the live engine.
 * Listen only is a listening state, never part of the saved settings and never part of a render. */
internal data class EqSnapshot(val outputGainDb: Float, val bypass: Boolean, val bands: List<EqBand>) {
    fun applyTo(engine: EqEngine) {
        engine.replaceLayout(bands)
        engine.outputGainDb = outputGainDb; engine.bypass = bypass
    }

    companion object {
        fun capture(engine: EqEngine) = EqSnapshot(engine.outputGainDb, engine.bypass, engine.bands.map { it.copy() })
        fun decode(text: String): EqSnapshot {
            require(text.length <= 1024 * 1024) { "Saved equalizer settings too large" }
            var output = 0f; var bypass = false; var metaSeen = false
            val bands = mutableListOf<EqBand>()
            fun boolean(value: String): Boolean = when (value) {
                "true" -> true; "false" -> false
                else -> throw IllegalArgumentException("Invalid equalizer boolean")
            }
            for (row in text.split(';')) {
                val fields = row.split(',')
                if (fields[0] == "meta") {
                    require(!metaSeen && fields.size == 3) { "Invalid equalizer metadata" }
                    output = fields[1].toFloat();require(output.isFinite() && output in -30f..30f) { "Invalid output gain" }
                    bypass = boolean(fields[2]);metaSeen = true
                } else {
                    // Rows written before the thirty band port carry only the first nine fields; the rest take their defaults.
                    require(fields.size in 7..18) { "Invalid equalizer band row" }
                    // The stored slope is checked as written, then snapped to what the chain builds.
                    val rawSlope = fields.getOrNull(7)?.toInt() ?: 12
                    val band = EqBand(
                        id = fields[0].toInt(),
                        freqHz = fields[1].toFloat(),
                        gainDb = fields[2].toFloat(),
                        q = fields[3].toFloat(),
                        type = FilterType.valueOf(fields[4]),
                        enabled = boolean(fields[5]),
                        solo = boolean(fields[6]),
                        // Snapped to what the chain builds, so a saved layout can never speak a slope it does not apply.
                        slopeDb = EqSpeech.deliveredSlope(rawSlope),
                        regionAudible = fields.getOrNull(8)?.let(::boolean) ?: true,
                        monitor = fields.getOrNull(9)?.let(::boolean) ?: false,
                        dynamic = fields.getOrNull(10)?.let(::boolean) ?: false,
                        dynThresholdDb = fields.getOrNull(11)?.toFloat() ?: -30f,
                        dynRatio = fields.getOrNull(12)?.toFloat() ?: 4f,
                        dynAttackMs = fields.getOrNull(13)?.toFloat() ?: 5f,
                        dynReleaseMs = fields.getOrNull(14)?.toFloat() ?: 120f,
                        notchDepthDb = fields.getOrNull(15)?.toFloat() ?: 60f,
                        // Field 17 held a per-band gain range of 12 or 24 in layouts saved before the minus 30 to plus 30 change. It is read and dropped: every band now has the one range.
                        shelfSlope = fields.getOrNull(16)?.toInt() ?: 1
                    )
                    require(band.id > 0 && bands.none { it.id == band.id }) { "Invalid or duplicate band ID" }
                    require(band.freqHz.isFinite() && band.freqHz in 20f..20000f &&
                        band.gainDb.isFinite() && band.gainDb in -30f..30f &&
                        band.q.isFinite() && band.q in 0.1f..10f && rawSlope in 6..48 && rawSlope % 6 == 0) {
                        "Invalid equalizer band values"
                    }
                    require(band.dynThresholdDb.isFinite() && band.dynThresholdDb in -60f..0f &&
                        band.dynRatio.isFinite() && band.dynRatio in 1f..20f &&
                        band.dynAttackMs.isFinite() && band.dynAttackMs in 0.1f..100f &&
                        band.dynReleaseMs.isFinite() && band.dynReleaseMs in 5f..2000f &&
                        band.notchDepthDb.isFinite() && band.notchDepthDb in 3f..60f &&
                        band.shelfSlope in 0..2 && (fields.getOrNull(17)?.toIntOrNull()?.let { it in 12..30 } ?: true)) {
                        "Invalid dynamic or shape values"
                    }
                    bands += band
                }
            }
            return EqSnapshot(output,bypass,bands)
        }
    }

    fun encode(): String {
        val text = "meta,$outputGainDb,$bypass" + bands.joinToString("", prefix = "") {
            ";${it.id},${it.freqHz},${it.gainDb},${it.q},${it.type.name},${it.enabled},${it.solo},${it.slopeDb},${it.regionAudible}" +
                ",${it.monitor},${it.dynamic},${it.dynThresholdDb},${it.dynRatio},${it.dynAttackMs},${it.dynReleaseMs}" +
                ",${it.notchDepthDb},${it.shelfSlope}"
        }
        decode(text) // Never persist malformed/non-finite state.
        return text
    }
}
