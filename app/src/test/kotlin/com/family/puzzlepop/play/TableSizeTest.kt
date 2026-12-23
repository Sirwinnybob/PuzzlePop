package com.family.puzzlepop.play

import com.family.puzzlepop.engine.Box
import com.family.puzzlepop.engine.PieceStyle
import com.family.puzzlepop.engine.PuzzleGenerator
import com.family.puzzlepop.engine.PuzzleSpec
import com.family.puzzlepop.engine.game.PuzzleGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableSizeTest {
    @Test
    fun boardShapedScreenKeepsSixtyPercent() {
        val t = tableBox(1000f, 1000f, 100f, 100f, aspect = 1f)
        assertEquals(-600f, t.left, 0.5f)
        assertEquals(1600f, t.bottom, 0.5f)
    }

    @Test
    fun smallPuzzleGetsCellMargin() {
        // 12 pieces, 4 x 3 on a 1200 x 900 board: 3.5 cells of 300 on every side, in the board's own shape.
        val t = tableBox(1200f, 900f, 300f, 300f, aspect = 1200f / 900f)
        assertEquals((1200f + 2100f) * (900f + 2100f), t.width * t.height, 5_000f)
    }

    @Test
    fun uprightPhoneGivesTheBoardMostOfTheWidth() {
        val t = tableBox(1500f, 1000f, 150f, 100f, aspect = 0.55f)
        assertTrue("board is ${1500f / t.width} of the width", 1500f / t.width > 0.65f)
        assertEquals(0.55f, t.width / t.height, 0.001f)
    }

    @Test
    fun kidTableHasASpotForEveryPiece() {
        for (count in listOf(12, 24, 48)) for (aspect in listOf(0.5f, 1f, 1.9f)) {
            val layout = PuzzleGenerator.generate(PuzzleSpec(1500, 1000, count, PieceStyle.CHUNKY, 7L))
            val t = tableFor(layout, kid = true, aspect = aspect)
            assertTrue(PuzzleGame.scatterRoom(layout, t, 0.94f) >= layout.pieces.size)
            assertTrue("$count at $aspect", t.width * t.height <= tableBox(1500f, 1000f, 0f, 0f, aspect).let { it.width * it.height } * 1.2f)
        }
    }

    @Test
    fun fillWidensToScreenAspect() {
        val base = Box(-600f, -450f, 1600f, 1200f) // 2200 x 1650
        val t = tableToFill(base, null, 2000f, 1000f) // a 2:1 area
        assertEquals(2f, t.width / t.height, 0.001f)
        assertEquals(1650f, t.height, 0.01f)
        assertEquals(500f, (t.left + t.right) / 2, 0.01f) // centred
    }

    @Test
    fun fillHeightensForTallArea() {
        val base = Box(-600f, -450f, 1600f, 1200f)
        val t = tableToFill(base, null, 1000f, 2000f)
        assertEquals(0.5f, t.width / t.height, 0.001f)
        assertEquals(2200f, t.width, 0.01f)
    }

    @Test
    fun fillTakesInPiecesOutside() {
        val base = Box(0f, 0f, 100f, 100f)
        val t = tableToFill(base, floatArrayOf(-50f, 10f, 120f, 300f), 1f, 1f)
        assertTrue(t.left <= -50f && t.right >= 120f && t.top <= 0f && t.bottom >= 300f)
        assertEquals(1f, t.width / t.height, 0.001f)
    }
}
