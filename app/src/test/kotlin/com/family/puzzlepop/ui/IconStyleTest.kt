package com.family.puzzlepop.ui

import com.family.puzzlepop.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IconStyleTest {
    @Test fun grownUpSetReplacesKnownIconsOnly() {
        for (id in listOf(R.drawable.ic_home, R.drawable.ic_hint, R.drawable.ic_puzzle_piece, R.drawable.ic_turn)) {
            assertNotEquals(id, grownUpIcon(id))
            assertEquals(id, styledIcon(id, IconStyle.PLAYFUL))
        }
        assertEquals(R.drawable.ic_moon, grownUpIcon(R.drawable.ic_moon)) // kid only: no flat version
        assertEquals(0, grownUpIcon(0))
    }
}
