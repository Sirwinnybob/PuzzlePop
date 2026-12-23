package com.family.puzzlepop.play

import org.junit.Assert.assertEquals
import org.junit.Test

class MilestoneTest {
    @Test fun onlyTheCrossingCheersAndOnlyOnce() {
        assertEquals(0, milestoneCrossed(4, 5, 24))
        assertEquals(1, milestoneCrossed(5, 6, 24))
        assertEquals(0, milestoneCrossed(6, 7, 24))
        assertEquals(2, milestoneCrossed(11, 13, 24))
        assertEquals(3, milestoneCrossed(4, 20, 24)) // several at once: just the highest
        assertEquals(2, milestoneCrossed(0, 1, 2))
        assertEquals(0, milestoneCrossed(20, 24, 24)) // finishing has its own party
    }
}
