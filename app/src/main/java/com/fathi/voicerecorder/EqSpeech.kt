package com.fathi.voicerecorder

import kotlin.math.asinh
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round

/** What the equalizer says about a band, as plain words. Pure, so tests can prove every sentence. */
internal object EqSpeech {

    /** The ten layer words, from the bottom of the sound upward. */
    fun layer(hz: Float): String = when {
        hz <= 40f -> "sub"
        hz <= 80f -> "bass"
        hz <= 160f -> "warmth"
        hz <= 315f -> "body"
        hz <= 630f -> "clarity"
        hz <= 1250f -> "mid"
        hz <= 2500f -> "presence"
        hz <= 5000f -> "detail"
        hz <= 10000f -> "brilliance"
        else -> "air"
    }

    /** Kept for older callers: the broad region words. */
    fun region(hz: Float): String = when {
        hz < 250f -> "low"
        hz < 500f -> "low mid"
        hz < 2000f -> "mid"
        hz < 6000f -> "high mid"
        else -> "high"
    }

    private fun trimmed(v: Double, decimals: Int): String {
        val f = 10.0.pow(decimals)
        val r = round(v * f) / f
        return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
    }

    /** 200 hertz, 1.25 kilohertz. */
    fun frequency(hz: Float): String =
        if (hz >= 1000f) trimmed(hz / 1000.0, 2) + " kilohertz" else trimmed(hz.toDouble(), 0) + " hertz"

    private fun frequencyNumber(hz: Double): String =
        if (hz >= 1000.0) trimmed(hz / 1000.0, 2) else trimmed(hz, 0)

    /** Width in octaves for a given Q. */
    fun octaves(q: Float): Double = 2.0 * asinh(1.0 / (2.0 * q)) / ln(2.0)

    /** The exact span this band covers, in whole hertz. */
    fun span(band: EqBand): Pair<Int, Int> {
        val (low, high) = EqEngine.regionOf(band.freqHz, band.q)
        return round(low.toDouble()).toInt() to round(high.toDouble()).toInt()
    }

    private fun spanText(low: Int, high: Int): String {
        val sameUnit = (low >= 1000) == (high >= 1000)
        return if (sameUnit) {
            if (high >= 1000) frequencyNumber(low.toDouble()) + " to " + frequencyNumber(high.toDouble()) + " kilohertz"
            else low.toString() + " to " + high + " hertz"
        } else frequency(low.toFloat()) + " to " + frequency(high.toFloat())
    }

    /** The range a band covers: 200 to 400 hertz, 800 hertz to 1.6 kilohertz, below 200 hertz, above 8 kilohertz. */
    fun range(band: EqBand): String {
        val f = band.freqHz.toDouble()
        return when (band.type) {
            FilterType.LOW_SHELF -> "below " + frequency(band.freqHz)
            FilterType.HIGH_SHELF -> "above " + frequency(band.freqHz)
            FilterType.LOW_PASS -> "passes below " + frequency(band.freqHz)
            FilterType.HIGH_PASS -> "passes above " + frequency(band.freqHz)
            FilterType.TILT -> "around 1 kilohertz"
            else -> {
                val (lo, hi) = span(band)
                // Never say a range the app cannot set: clamp to the 20 to 20000 hertz band limits.
                spanText(lo.coerceIn(MIN_HZ.toInt(), MAX_HZ.toInt()), hi.coerceIn(MIN_HZ.toInt(), MAX_HZ.toInt()))
            }
        }
    }

    fun hasGain(type: FilterType) =
        type == FilterType.BELL || type == FilterType.LOW_SHELF || type == FilterType.HIGH_SHELF || type == FilterType.TILT

    fun isPass(type: FilterType) = type == FilterType.LOW_PASS || type == FilterType.HIGH_PASS

    fun isShelf(type: FilterType) = type == FilterType.LOW_SHELF || type == FilterType.HIGH_SHELF

    /** 0 gentle, 1 medium, 2 steep. */
    fun shelfWord(shelfSlope: Int): String = when (shelfSlope) {
        0 -> "gentle"
        2 -> "steep"
        else -> "medium"
    }

    /** The one gain range, said plainly wherever it matters. */
    const val RANGE_WORDS = "minus 30 to plus 30 decibels"

    /** Boost, plus 3 dB. Cut, minus 4 dB. At default. The word and the signed number are both spoken. */
    fun gain(db: Float): String {
        val r = round(db * 10.0) / 10.0
        return when {
            r > 0.0 -> "boost, plus " + trimmed(r, 1) + " dB"
            r < 0.0 -> "cut, minus " + trimmed(-r, 1) + " dB"
            else -> "at default"
        }
    }

    /** Minus 30, plus 3, 0. The sign is always a word, never a dash. */
    fun signed(v: Double): String {
        val r = round(v * 10.0) / 10.0
        return when {
            r > 0.0 -> "plus " + trimmed(r, 1)
            r < 0.0 -> "minus " + trimmed(-r, 1)
            else -> "0"
        }
    }

    /** Dynamic threshold, always below or at zero: minus 30 decibels. */
    fun threshold(db: Float): String = signed(db.toDouble()) + " decibels"
    fun ratio(r: Float): String = trimmed(r.toDouble(), 1) + " to 1"
    fun milliseconds(v: Float): String = trimmed(v.toDouble(), 1) + " milliseconds"

    /** Where the gain sits in the range, without arithmetic. */
    fun gainInRange(db: Float): String = gain(db) + ", in a range of " + RANGE_WORDS

    /** A notch cutting the region out completely, or cutting a set depth. */
    fun depthWord(band: EqBand): String =
        if (band.notchDepthDb >= 59f) "cutting the region out completely"
        else "cutting " + trimmed(band.notchDepthDb.toDouble(), 1) + " decibels"

    /** The value part of the sentence, by shape. */
    fun value(band: EqBand): String = when {
        hasGain(band.type) -> gain(band.gainDb)
        isPass(band.type) -> "slope " + band.slopeDb + " dB per octave"
        band.type == FilterType.NOTCH -> depthWord(band)
        else -> "phase only, no gain"
    }

    private fun stateWord(band: EqBand): String =
        if (!band.regionAudible) "muted" else if (band.enabled) "on" else "off"

    /** One line for the list row: layer word, span, shape, value, state. */
    fun row(band: EqBand): String =
        "Band " + band.id + ", " + layer(band.freqHz) + ", " + range(band) + ", " + band.type.label.lowercase() + ", " +
            value(band) + ", " + stateWord(band) +
            (if (band.dynamic && hasGain(band.type)) ", dynamic" else "") +
            (if (band.solo) ", solo" else "") + (if (band.monitor) ", monitor" else "")

    /** The full band sentence: layer, exact span, shape, slope or depth, value, state, dynamic, solo or monitor. */
    fun sentence(band: EqBand): String {
        val text = StringBuilder()
        text.append("Band ").append(band.id).append(", ").append(layer(band.freqHz)).append(". ")
        val (low, high) = span(band)
        text.append("From ").append(low).append(" to ").append(high).append(" hertz. ")
        text.append(band.type.label).append(". ")
        when {
            isPass(band.type) -> text.append(band.slopeDb).append(" decibels per octave. ")
            isShelf(band.type) -> text.append("Shelf slope ").append(shelfWord(band.shelfSlope)).append(". ")
            band.type == FilterType.NOTCH -> text.append(depthWord(band).replaceFirstChar { it.uppercase() }).append(". ")
        }
        if (hasGain(band.type)) text.append(gainInRange(band.gainDb)).append(". ")
        text.append(
            when {
                !band.regionAudible -> "Muted. That region is taken out of the sound."
                band.enabled -> "On."
                else -> "Off."
            }
        )
        if (band.dynamic && hasGain(band.type)) {
            text.append(" Dynamic from ").append(threshold(band.dynThresholdDb))
                .append(", ratio ").append(ratio(band.dynRatio)).append(".")
        }
        if (band.solo) text.append(" Solo: you hear only this band's region.")
        if (band.monitor) text.append(" Monitor: you hear the mix without this band.")
        return text.toString()
    }

    /** Everything about one band, for the read-all-details action. */
    fun details(band: EqBand): String =
        sentence(band) + " Centre " + frequency(band.freqHz) + ". " +
            (if (isPass(band.type)) "Width slope " + band.slopeDb + " dB per octave"
             else "Width Q " + trimmed(band.q.toDouble(), 2) + ", about " + trimmed(octaves(band.q), 2) + " octaves") +
            ". Gain range " + RANGE_WORDS + "."

    fun width(band: EqBand): String =
        if (isPass(band.type)) "slope " + band.slopeDb + " dB per octave" else "Q " + trimmed(band.q.toDouble(), 2)

    // Steps. Each returns the new value, always inside the range.
    const val MIN_HZ = 20f
    const val MAX_HZ = 20000f
    const val FINE_GAIN_DB = 0.1f
    const val COARSE_GAIN_DB = 1f
    fun stepFrequency(hz: Float, direction: Int): Float = (hz * 2.0.pow(direction / 12.0)).toFloat().coerceIn(MIN_HZ, MAX_HZ)
    /** An arrow press moves a tenth of a decibel. */
    fun stepGain(db: Float, direction: Int, limitDb: Float = 30f): Float =
        (round((db + direction * FINE_GAIN_DB) * 10.0) / 10.0).toFloat().coerceIn(-limitDb, limitDb)
    /** Page up and page down move a whole decibel. */
    fun stepGainPage(db: Float, direction: Int, limitDb: Float = 30f): Float =
        (round((db + direction * COARSE_GAIN_DB) * 10.0) / 10.0).toFloat().coerceIn(-limitDb, limitDb)
    fun stepQ(q: Float, direction: Int): Float = (q * 1.1.pow(direction.toDouble())).toFloat().coerceIn(0.1f, 10f)
    fun stepSlope(slopeDb: Int, direction: Int): Int {
        val steps = intArrayOf(6, 12, 24, 36, 48)
        val at = steps.indexOfFirst { it >= slopeDb }.let { if (it < 0) steps.size - 1 else it }
        return steps[(at + direction).coerceIn(0, steps.size - 1)]
    }
    fun stepType(type: FilterType, direction: Int): FilterType {
        val all = FilterType.values()
        return all[(type.ordinal + direction + all.size) % all.size]
    }
    fun stepDynThreshold(db: Float, direction: Int): Float = (db + direction).coerceIn(-60f, 0f)
    fun stepDynRatio(r: Float, direction: Int): Float = ((round((r + direction * 0.5) * 10.0) / 10.0).toFloat()).coerceIn(1f, 20f)
    fun stepDynAttack(ms: Float, direction: Int): Float = ((round(ms * 1.25.pow(direction.toDouble()) * 10.0) / 10.0).toFloat()).coerceIn(0.1f, 100f)
    fun stepDynRelease(ms: Float, direction: Int): Float = round(ms * 1.25.pow(direction.toDouble())).toFloat().coerceIn(5f, 2000f)
    fun parseDynThreshold(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in -60.0..0.0 }?.toFloat()
    fun parseDynRatio(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 1.0..20.0 }?.toFloat()
    fun parseDynAttack(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..100.0 }?.toFloat()
    fun parseDynRelease(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 5.0..2000.0 }?.toFloat()
    fun stepShelfSlope(slope: Int, direction: Int): Int = (slope + direction).coerceIn(0, 2)
    fun stepNotchDepth(db: Float, direction: Int): Float = (db + direction * 1f).coerceIn(3f, 60f)

    /** Typed frequency: 1000, 1k, 1.5 khz, 800 hz. Null when it is not a number in 20 to 20000 hertz. */
    fun parseFrequency(text: String): Float? {
        val t = text.trim().lowercase().replace(" ", "")
        val (num, mult) = when {
            t.endsWith("khz") -> t.removeSuffix("khz") to 1000.0
            t.endsWith("k") -> t.removeSuffix("k") to 1000.0
            t.endsWith("hz") -> t.removeSuffix("hz") to 1.0
            else -> t to 1.0
        }
        val v = (num.toDoubleOrNull() ?: return null) * mult
        return if (v.isFinite() && v in MIN_HZ.toDouble()..MAX_HZ.toDouble()) v.toFloat() else null
    }
    fun parseGain(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in -30.0..30.0 }?.toFloat()
    fun parseQ(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..10.0 }?.toFloat()
    /** The slopes the chain really builds. A pass filter is one pole at 6 and one Butterworth section per 12 above it. */
    val DELIVERED_SLOPES = intArrayOf(6, 12, 24, 36, 48)
    /** The steepest slope at or below what was asked for, so a spoken slope is always the one that is applied. */
    fun deliveredSlope(slopeDb: Int): Int = DELIVERED_SLOPES.lastOrNull { it <= slopeDb } ?: DELIVERED_SLOPES.first()
    /** Typed slope: 6 to 48 in steps of 6, snapped to the slopes the chain builds (18 becomes 12, 30 becomes 24, 42 becomes 36). */
    fun parseSlope(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 6..48 && it % 6 == 0 }?.let { deliveredSlope(it) }
    fun parseDepth(text: String): Float? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 3.0..60.0 }?.toFloat()
    /** Typed shape: bell, low shelf, lowshelf, high pass, notch, all pass, tilt. */
    fun parseType(text: String): FilterType? {
        val t = text.trim().lowercase().replace(" ", "").replace("-", "").replace("_", "")
        if (t.isEmpty()) return null
        return FilterType.values().firstOrNull {
            it.name.lowercase().replace("_", "") == t || it.label.lowercase().replace(" ", "") == t
        }
    }
}
