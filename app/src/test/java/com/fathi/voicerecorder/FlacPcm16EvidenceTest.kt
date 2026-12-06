package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class FlacPcm16EvidenceTest {
    private fun info(name: String) = requireNotNull(javaClass.getResourceAsStream("/flac-timeline/$name.flac")).use { FlacStreamInfo.read(it) }
    private fun samples(n: Int) = ShortArray(n) { (((it.toLong() * 7919) % 65536) - 32768).toShort() }
    private fun refused(block: () -> Unit) {
        try { block() } catch (_: IllegalArgumentException) { return } catch (_: IllegalStateException) { return }
        fail("Expected refusal")
    }
    @Test fun monoFixtureAcceptsIrregularBlocksAndExactDigest() {
        val i = info("16000-1-257"); val session = FlacPcm16Evidence(i); val pcm = samples(257)
        session.accept(shortArrayOf()); session.accept(pcm.copyOfRange(0, 17)); session.accept(pcm.copyOfRange(17, pcm.size))
        assertEquals(FlacPcm16Evidence.Result(257, i.pcmMd5), session.finish())
        refused { session.finish() }; refused { session.accept(shortArrayOf()) }
    }
    @Test fun stereoFixtureCrossesDigestScratchBoundary() {
        val i = info("48000-2-5003"); val session = FlacPcm16Evidence(i)
        session.accept(samples(10006)); assertEquals(5003L, session.finish().frames)
    }
    @Test fun corruptSampleIsRefusedDespiteExactCount() {
        val session = FlacPcm16Evidence(info("16000-1-257")); val pcm = samples(257); pcm[256] = 0
        session.accept(pcm); refused { session.finish() }; refused { session.finish() }
    }
    @Test fun shortAndExcessInputAreTerminal() {
        val i = info("16000-1-257"); val short = FlacPcm16Evidence(i)
        short.accept(samples(256)); refused { short.finish() }; refused { short.accept(samples(1)) }
        val excess = FlacPcm16Evidence(i); refused { excess.accept(samples(258)) }; refused { excess.accept(samples(257)) }
    }
    @Test fun partialStereoFramePoisonsSession() {
        val session = FlacPcm16Evidence(info("48000-2-5003")); refused { session.accept(samples(1)) }
        refused { session.accept(samples(10006)) }
    }
    @Test fun unknownCountDigestAndNon16BitFormatsAreNotEvidence() {
        val i = info("16000-1-257")
        for (invalid in listOf(i.copy(declaredFrames = 0), i.copy(pcmMd5 = "0".repeat(32)), i.copy(pcmMd5 = "garbage"), i.copy(bits = 24))) {
            refused { FlacPcm16Evidence(invalid) }
        }
    }
}
