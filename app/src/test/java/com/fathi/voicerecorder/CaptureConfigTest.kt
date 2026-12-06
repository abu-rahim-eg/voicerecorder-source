package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class CaptureConfigTest {
    private val selected = CaptureConfig(Format.AAC,48000,16,128,false,Source.MIC_BOTTOM)
    @Test fun continuationUsesTargetWithoutMutatingGlobalSelection() {
        val target=WavIO.Info(44100,2,24,1,44,12)
        val capture=selected.continuing(target)
        assertEquals(Format.WAV,capture.format);assertEquals(44100,capture.sampleRate)
        assertEquals(24,capture.bitDepth);assertTrue(capture.stereo)
        assertEquals(Format.AAC,selected.format);assertEquals(48000,selected.sampleRate)
        assertEquals(16,selected.bitDepth);assertFalse(selected.stereo)
    }
    @Test fun systemContinuationRejectsUnsupportedTargetDepth() {
        val source=selected.copy(source=Source.SYSTEM_ONLY)
        try { source.continuing(WavIO.Info(44100,1,24,1,44,6));fail("must reject") }
        catch (_:IllegalArgumentException) {}
    }
    @Test fun floatAndSystem16TargetsPreserved() {
        assertEquals(32,selected.continuing(WavIO.Info(48000,1,32,3,44,8)).bitDepth)
        assertEquals(16,selected.copy(source=Source.MIC_AND_SYSTEM)
            .continuing(WavIO.Info(48000,2,16,1,44,8)).bitDepth)
    }
    @Test fun rawSourceRequiresExplicitDeviceDeclaration() {
        assertTrue(unprocessedDeclared("true"))
        assertFalse(unprocessedDeclared(null));assertFalse(unprocessedDeclared("false"))
        assertFalse(unprocessedDeclared(""));assertFalse(unprocessedDeclared("unknown"))
        assertEquals(Source.RAW_MIC, selected.copy(source=Source.RAW_MIC)
            .continuing(WavIO.Info(48000,1,16,1,44,8)).source)
    }
}
