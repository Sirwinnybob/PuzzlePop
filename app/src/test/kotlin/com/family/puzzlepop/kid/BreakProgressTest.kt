package com.family.puzzlepop.kid

import org.junit.Assert.assertEquals
import org.junit.Test

class BreakProgressTest {
    @Test
    fun ringEmptiesStarsLightAndOddTimesAreClamped() {
        val min = 60_000L
        assertEquals(BreakProgress(1f, 0), breakProgress(30 * min, 0, 30))
        assertEquals(BreakProgress(0.5f, 3), breakProgress(30 * min, 15 * min, 30))
        assertEquals(BreakProgress(0f, 6), breakProgress(30 * min, 31 * min, 30))
        assertEquals(BreakProgress(1f, 0), breakProgress(40 * min, 0, 30)) // longer than the setting
    }
}
