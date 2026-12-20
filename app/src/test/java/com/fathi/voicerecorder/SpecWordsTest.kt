package com.fathi.voicerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A control value is heard in words, while the template keeps the number that draws the field he types in. */
class SpecWordsTest {
    @Test
    fun aTimeValueIsSaidWithoutADecimal() {
        assertEquals("10 milliseconds", SpecFormat.words("%.1f milliseconds", 10.0))
        assertEquals("2 milliseconds", SpecFormat.words("%.1f milliseconds", 2.0))
        assertEquals("12 milliseconds and 3 tenths", SpecFormat.words("%.1f milliseconds", 12.3))
        assertEquals("half a millisecond", SpecFormat.words("%.1f milliseconds", 0.5))
        assertEquals("a tenth of a millisecond", SpecFormat.words("%.1f milliseconds", 0.1))
        assertEquals("400 milliseconds", SpecFormat.words("%.0f milliseconds", 400.0))
    }

    @Test
    fun aLevelIsSaidInHalfDecibels() {
        assertEquals("minus 3 and a half decibels", SpecFormat.words("%+.1f decibels", -3.5))
        assertEquals("minus 30 decibels", SpecFormat.words("%+.1f decibels", -30.0))
        assertEquals("6 decibels of knee", SpecFormat.words("%.1f decibels of knee", 6.0))
        assertEquals("2 and a half decibels of reduction", SpecFormat.words("%.1f decibels of reduction", 2.5))
    }

    @Test
    fun percentHertzAndRatioAreSaidInWords() {
        assertEquals("50 percent", SpecFormat.words("%.0f percent", 50.0))
        assertEquals("20000 hertz", SpecFormat.words("%.0f hertz", 20000.0))
        assertEquals("4 and a half to 1", SpecFormat.words("%.4g :1", 4.5))
    }

    @Test
    fun theControlLineIsWordsAndTheTemplateStillHoldsTheNumber() {
        val attack = ControlDef("attack", "Attack", "number", "ms", 0.0, 50.0, 2.0, 0.1, 1.0, false, "%.1f milliseconds")
        assertEquals("Attack: 2 milliseconds", attack.line(2.0))
        assertEquals("2.0 milliseconds", SpecFormat.apply("%.1f milliseconds", 2.0))
        assertFalse(attack.line(12.3), Regex("[0-9]\\.[0-9]").containsMatchIn(attack.line(12.3)))
    }
}
