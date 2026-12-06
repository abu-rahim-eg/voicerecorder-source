package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class DeclaredCaptureSupportTest {
    @Test fun acceptsOnlyMatchingValuesFromSameRoute() {
        val mono=InputDeclaration(1,"mono",setOf(44100),setOf(1),setOf(2))
        val stereo=InputDeclaration(2,"stereo",setOf(48000),setOf(2),setOf(4))
        assertTrue(mono.accepts(44100,1,2));assertTrue(stereo.accepts(48000,2,4))
        assertFalse(mono.accepts(48000,2,4));assertFalse(stereo.accepts(44100,1,2))
        assertFalse(listOf(mono,stereo).any { it.accepts(44100,2,4) })
    }
    @Test fun emptyAndroidArraysMeanArbitraryNotUnsupported() {
        val input=InputDeclaration(1,"arbitrary",emptySet(),emptySet(),emptySet())
        assertTrue(input.accepts(44100,1,2));assertTrue(input.accepts(48000,2,4))
        assertFalse(input.accepts(0,1,2));assertFalse(input.accepts(44100,0,2))
        assertFalse(input.accepts(44100,3,2));assertFalse(input.accepts(44100,1,0))
    }
    @Test fun capabilityReportCannotBecomeSuccessfulTrial() {
        val report=DeclaredCaptureSupport(listOf("input"),listOf("encoder"),4096,emptyList())
        assertFalse(report.trialVerified)
    }
}
