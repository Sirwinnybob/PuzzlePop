package com.family.puzzlepop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MascotMoveTest {
    private val pose = MascotPose()

    private fun at(move: MascotMove, t: Float): FloatArray {
        pose.reset()
        move.put(pose, t)
        return with(pose) { floatArrayOf(lift, sway / 90, (turn % 360) / 90, squash, head / 90, hand / 90, blink, lookX, lookY, joy, laugh, shock, blast) }
    }

    /** Otherwise the mascot would jerk at the start or end, or stay with a wrong face. */
    @Test fun movesStartAndEndAtRest() {
        for (move in MascotMove.entries) for (t in floatArrayOf(0f, 0.004f, 0.996f, 1f)) {
            at(move, t).forEachIndexed { i, v ->
                val off = if (i == 2) minOf(abs(v), abs(abs(v) - 4f)) else abs(v)
                assertTrue("$move at $t, value $i is $v", off < 0.1f)
            }
        }
    }

    @Test fun movesNeverBreak() {
        for (move in MascotMove.entries) for (k in 0..200) at(move, k / 200f).forEach { assertTrue("$move at $k", it.isFinite()) }
        at(MascotMove.SPIN, 0.5f)
        assertEquals(0.5f, pose.lift, 0.01f)
    }
}
