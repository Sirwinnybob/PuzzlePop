package com.family.puzzlepop.play

import org.junit.Test
import org.junit.Assert.assertEquals

class BoxCardGeometryTest {
    @Test fun cardSizeUsesShortSideWithFloor() {
        val s = boxCardSize(2000f, 1000f, 1f, 1f)
        assertEquals(0.18f * 1000f + 8f, s.width, 0.01f)
        val small = boxCardSize(400f, 300f, 2f, 2f) // floor 200 px long side
        assertEquals(200f + 16f, small.width, 0.01f)
        assertEquals(100f + 16f, small.height, 0.01f)
    }

    @Test fun cardGrowsWithScaleUntilItFillsMostOfTheScreen() {
        assertEquals(2 * 180f + 8f, boxCardSize(2000f, 1000f, 1f, 1f, 2f).width, 0.01f)
        assertEquals(700f + 8f, boxCardSize(2000f, 1000f, 1f, 1f, 5f).height, 0.01f)
    }
}
