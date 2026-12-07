package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every filter in the list runs on a stereo file. A filter that refuses stereo is a defect, not an exception.
 * The four model cores that read one channel are wrapped per channel, never averaged, so they never see stereo
 * as a reason to refuse. */
class StereoCoverageTest {
    private fun rateFor(kind: OrderedAudioEffects.Kind) = when (kind) {
        OrderedAudioEffects.Kind.DEEPFILTER -> 48000
        OrderedAudioEffects.Kind.FULLSUBNET, OrderedAudioEffects.Kind.GTCRN -> 16000
        OrderedAudioEffects.Kind.ROOM -> 44100
        OrderedAudioEffects.Kind.SILERO -> 16000
        else -> 44100
    }
    private fun channelWords(text: String) = text.contains("channel", true) || text.contains("stereo", true)

    @Test fun noFilterRefusesAStereoFile() {
        OrderedAudioEffects.Kind.values().forEach { kind ->
            val chain = OrderedAudioEffects().add(listOf(kind))
            val issues = OrderedEffectsCompatibility.issues(chain, rateFor(kind), 2)
            assertTrue(kind.label + ": " + issues, issues.none { channelWords(it) })
        }
    }

    @Test fun thePlanNeverSkipsAFilterBecauseOfItsChannelCount() {
        OrderedAudioEffects.Kind.values().forEach { kind ->
            val plan = ConversionPlan.plan(OrderedAudioEffects().add(listOf(kind)), 44100, 2)
            assertEquals(kind.label, 0, plan.skipped.count { channelWords(it.skippedBecause ?: "") })
        }
    }
}
