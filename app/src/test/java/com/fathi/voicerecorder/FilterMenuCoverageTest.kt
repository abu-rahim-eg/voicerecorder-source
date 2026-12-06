package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class FilterMenuCoverageTest {
    @Test fun everyChainFilterIsNamedInTheFileMenu() {
        assertEquals(emptyList<OrderedAudioEffects.Kind>(), FilterMenuCoverage.uncovered())
    }
    @Test fun namedEntriesAreNotAlsoDedicated() {
        assertTrue(FilterMenuCoverage.named.none { it in FilterMenuCoverage.dedicated })
    }
    @Test fun everyCategoryEntryIsInItsOwnCategory() {
        OrderedAudioEffects.Category.values().forEach { c ->
            assertTrue(FilterMenuCoverage.forCategory(c).all { it.category == c })
        }
    }
}
