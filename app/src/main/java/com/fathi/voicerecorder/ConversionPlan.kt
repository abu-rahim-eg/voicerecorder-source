package com.fathi.voicerecorder

/**
 * The rate conversion pass, planned before anything runs.
 *
 * A filter that only runs at one rate gets the audio converted to that rate, runs there, and the result comes
 * back to the file's own rate. The original file is never changed. A filter that cannot run even after
 * conversion is named with its reason, so nothing disappears from the list in silence.
 */
internal object ConversionPlan {
    /** Rates the audio can be prepared at. Anything else is refused rather than guessed. */
    private val PREPARABLE = setOf(8000, 16000, 44100, 48000)

    data class Step(val itemId: String, val kind: OrderedAudioEffects.Kind, val runRate: Int, val skippedBecause: String?)

    data class Plan(val fileRate: Int, val channels: Int, val steps: List<Step>) {
        val converted: List<Step> get() = steps.filter { it.skippedBecause == null && it.runRate != fileRate }
        val skipped: List<Step> get() = steps.filter { it.skippedBecause != null }
        val needsConversion: Boolean get() = converted.isNotEmpty()
        fun fullExplanation(): String {
            if (!needsConversion) return "Every filter in this list runs at this file's rate, so no conversion is needed."
            val distinctRates = converted.map { it.runRate }.distinct()
            val rates = distinctRates.sorted().joinToString(", ") { rate(it) }
            val where = if (distinctRates.size == 1) "a copy of the audio to " + rates else "a copy of the audio to the rate each one needs"
            return "This file is " + rate(fileRate) + " " + layout(channels) + ". " + filters(converted.size) +
                runs(converted.size) + rates + ", so I convert " + where + ", run " + them(converted.size) +
                " there, then convert the result back to " + rate(fileRate) + ". Your file is not changed, and the conversion adds one resample in each direction." +
                skippedSentence()
        }
        /** The short line for the second and later times in the same session. */
        fun shortExplanation(): String {
            if (!needsConversion) return ""
            val distinctRates = converted.map { it.runRate }.distinct()
            val rates = if (distinctRates.size == 1) rate(distinctRates.single()) else "the rate each filter needs"
            return "I will convert to " + rates + " and back to " + rate(fileRate) + "; your file is not changed." + skippedSentence()
        }
        fun afterExplanation(): String =
            "Conversion finished: the result is back at " + rate(fileRate) + " " + layout(channels) + ", and your file is not changed." + skippedSentence()
        fun failureExplanation(reason: String): String =
            "Conversion failed, so no filter ran and nothing was written. Your file is unchanged. Reason: " + reason
        /** The filters that cannot run at all, counted once with their names and reasons. */
        fun skippedSentence(): String = skippedListSentence(skipped)
    }

    /** One sentence for a whole project, where each clip, track and master list can need its own conversion. */
    fun projectExplanation(plans: List<Plan>, projectRate: Int): String {
        val converted = plans.flatMap { it.converted }
        val parts = ArrayList<String>()
        if (converted.isNotEmpty()) {
            val distinctRates = converted.map { it.runRate }.distinct()
            val rates = distinctRates.sorted().joinToString(" and ") { rate(it) }
            val where = if (distinctRates.size == 1) "a copy of each affected track to " + rates else "a copy of each affected track to the rate it needs"
            parts += "This project is " + rate(projectRate) + ". " + filters(converted.size) + runs(converted.size) + rates +
                ", so I convert " + where + ", run " + them(converted.size) +
                " there, then convert the result back to " + rate(projectRate) + ". Your project is not changed."
        }
        val skip = skippedListSentence(plans.flatMap { it.skipped })
        if (skip.isNotEmpty()) parts += skip
        return parts.joinToString(" ")
    }

    /** The short project line for the second and later times in the same session. */
    fun projectShortExplanation(plans: List<Plan>, projectRate: Int): String {
        val converted = plans.flatMap { it.converted }
        val skip = skippedListSentence(plans.flatMap { it.skipped })
        if (converted.isEmpty()) return skip
        val distinctRates = converted.map { it.runRate }.distinct()
        val rates = if (distinctRates.size == 1) rate(distinctRates.single()) else "the rate each filter needs"
        return "I will convert to " + rates + " and back to " + rate(projectRate) + "; your project is not changed." + skip
    }

    /** The project sentence spoken before a render: full the first time in a session, the short line after that. */
    fun projectSpokenBefore(plans: List<Plan>, projectRate: Int): String {
        if (plans.none { it.needsConversion }) return skippedListSentence(plans.flatMap { it.skipped })
        val text = if (saidFullInSession) projectShortExplanation(plans, projectRate) else projectExplanation(plans, projectRate)
        saidFullInSession = true
        return text
    }

    /** The skipped list for steps gathered from more than one filter list. */
    private fun skippedListSentence(skipped: List<Step>): String {
        if (skipped.isEmpty()) return ""
        val names = skipped.joinToString(", ") { it.kind.label + " (" + it.skippedBecause + ")" }
        return " Not run: " + skipped.size + " " + (if (skipped.size == 1) "filter" else "filters") + ": " + names + "."
    }

    /** The sentence spoken before a run: the full explanation the first time in a session, the short line after
     * that, and the skipped list whenever something was left out. Empty when there is nothing to say. */
    fun spokenBefore(plan: Plan): String {
        if (!plan.needsConversion) return plan.skippedSentence()
        val text = if (saidFullInSession) plan.shortExplanation() else plan.fullExplanation()
        saidFullInSession = true
        return text
    }
    /** The sentence spoken when the conversion finished, or empty when nothing was converted. */
    fun spokenAfter(plan: Plan): String = if (plan.needsConversion) plan.afterExplanation() else ""
    /** The full explanation on demand, for hearing it again after the short line took over. */
    fun spokenAgain(plan: Plan): String = plan.fullExplanation()
    /** Only for tests: forget that the full explanation was spoken in this session. */
    fun forgetSpokenSession() { saidFullInSession = false }
    private var saidFullInSession = false

    fun rate(hz: Int): String = when {
        hz % 1000 == 0 -> (hz / 1000).toString() + " kHz"
        hz % 100 == 0 -> (hz / 1000.0).toString() + " kHz"
        else -> hz.toString() + " Hz"
    }
    fun layout(channels: Int): String = if (channels == 2) "stereo" else "mono"
    private fun filters(count: Int): String = count.toString() + " " + (if (count == 1) "filter" else "filters")
    private fun them(count: Int): String = if (count == 1) "it" else "them"
    private fun runs(count: Int): String = if (count == 1) " runs at " else " run at "

    /** The rate this filter has to run at, or the file's own rate when it adapts. */
    fun runRate(kind: OrderedAudioEffects.Kind, fileRate: Int): Int = when (kind) {
        OrderedAudioEffects.Kind.DEEPFILTER -> 48000
        OrderedAudioEffects.Kind.FULLSUBNET, OrderedAudioEffects.Kind.GTCRN -> 16000
        OrderedAudioEffects.Kind.ROOM -> 44100
        OrderedAudioEffects.Kind.SILERO -> if (fileRate >= 16000) 16000 else 8000
        else -> fileRate
    }

    /** One stage of the rendered chain: either a filter, or the conversion that puts the audio at a filter's rate. */
    sealed class Stage {
        data class Convert(val toRate: Int) : Stage()
        data class Filter(val itemId: String, val kind: OrderedAudioEffects.Kind) : Stage()
    }

    /**
     * The chain as it will actually run. Consecutive filters that need the same rate share one conversion,
     * and the audio always comes back to the file's own rate at the end.
     */
    fun stages(chain: OrderedAudioEffects, fileRate: Int, channels: Int): List<Stage> {
        val plan = plan(chain, fileRate, channels)
        val usable = plan.steps.filter { it.skippedBecause == null }
        val out = mutableListOf<Stage>()
        var current = fileRate
        for (step in usable) {
            if (step.runRate != current) { out += Stage.Convert(step.runRate); current = step.runRate }
            out += Stage.Filter(step.itemId, step.kind)
        }
        if (current != fileRate && out.isNotEmpty()) out += Stage.Convert(fileRate)
        return out
    }

    fun plan(chain: OrderedAudioEffects, fileRate: Int, channels: Int): Plan {
        require(fileRate in 8000..192000 && channels in 1..2) { "A file must be between 8000 and 192000 Hz with one or two channels" }
        val steps = chain.items.mapNotNull { item ->
            // A bypassed filter or one at zero mix is not part of the pass and is not reported as skipped.
            if (item.bypass || item.mix == 0) return@mapNotNull null
            val wanted = runRate(item.kind, fileRate)
            val reason = when {
                wanted !in PREPARABLE -> "its rate of " + wanted + " Hz cannot be prepared"
                else -> OrderedEffectsCompatibility.issues(OrderedAudioEffects(listOf(item)), wanted, channels).firstOrNull()
            }
            Step(item.id, item.kind, if (reason == null) wanted else 0, reason)
        }
        return Plan(fileRate, channels, steps)
    }
}
