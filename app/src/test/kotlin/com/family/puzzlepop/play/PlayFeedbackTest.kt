package com.family.puzzlepop.play

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayFeedbackTest {
    @Test
    fun snapClimbsAFifth() {
        assertEquals(1f, snapRate(1, 12), 0.001f)
        assertEquals(1.498f, snapRate(12, 12), 0.001f)
        assertTrue(snapRate(6, 12) in 1.1f..1.4f)
        assertEquals(1f, snapRate(1, 1), 0f)
    }

    @Test
    fun dotsFillOneByOne() {
        assertEquals(listOf(1f, 1f, 0f), List(3) { dotFill(it, 3, 2f, 3) })
        assertEquals(0.5f, dotFill(1, 12, 6f, 48), 0.001f) // 48 pieces: 4 to a dot
        assertEquals(0f, dotFill(0, 12, 0f, 0), 0f)
    }

    /** A drop that fits slides from where it was to where it belongs, and only then reports that it arrived. */
    @Test
    fun liftArrivesAfterTheSlide() {
        val lift = Lift(intArrayOf(0), 0, 0f, 0f)
        var arrived = 0
        lift.held = false
        lift.lock(0f, 0f, 1f) { arrived++ }
        lift.slideFrom(10f, 0f)
        lift.step(1_000L)
        assertEquals(10f, lift.slideX, 0.01f)
        lift.step(1_000L + 60_000_000L)
        assertTrue(lift.slideX in 1f..9f)
        assertEquals(0, arrived)
        lift.step(1_000L + 121_000_000L)
        assertEquals(0f, lift.slideX, 0f)
        assertEquals(1, arrived)
        assertTrue(lift.isFloating) // still pressing in and glowing
        lift.step(1_000L + 5_000_000_000L)
        lift.arriveNow()
        assertEquals(1, arrived)
        assertTrue(lift.isDone)
    }

    /** From any angle and in either direction the wheel stops exactly at upright. */
    @Test
    fun wheelCanTurnAPieceUpright() {
        for (start in listOf(3f, 47.3f, 180f, 356f)) for (way in listOf(1f, -1f)) {
            var rot = start
            var steps = 0
            while (minOf(rot, 360f - rot) > 0.02f && steps < 60) { rot = (rot + wheelTurn(rot, way) + 360f) % 360f; steps++ }
            assertTrue("from $start going $way", steps < 40)
        }
    }

    @Test
    fun laptopWindowsGetThePanelOnlyWhenRoomy() {
        assertEquals(ControlsPlace.PANEL, controlsPlace(1536.dp, 864.dp, desktop = true, kid = false))
        assertEquals(ControlsPlace.TOP, controlsPlace(1536.dp, 864.dp, desktop = true, kid = true))
        assertEquals(ControlsPlace.TOP, controlsPlace(1318.dp, 824.dp, desktop = false, kid = false))
        assertEquals(ControlsPlace.TOP_AND_BOTTOM, controlsPlace(412.dp, 732.dp, desktop = true, kid = false))
        assertEquals(ControlsPlace.SIDE, controlsPlace(892.dp, 412.dp, desktop = false, kid = false))
    }
}
