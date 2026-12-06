package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class EffectBypassTest {
    @Test fun everyInclusionAndBypassCombination() {
        for(included in listOf(false,true)) for(stage in listOf(false,true)) for(whole in listOf(false,true))
            assertEquals(included && !stage && !whole,EffectBypass.applies(included,stage,whole))
    }
    @Test fun stageBypassDoesNotDisableOtherStages() {
        assertFalse(EffectBypass.applies(true,true))
        assertTrue(EffectBypass.applies(true,false))
    }
    @Test fun bypassRetainsMixAndRestoresWithoutInversion() {
        for(mix in 0..100) {
            assertEquals(0,EffectBypass.mix(mix,true))
            assertEquals(mix,EffectBypass.mix(mix,false))
        }
    }
}
