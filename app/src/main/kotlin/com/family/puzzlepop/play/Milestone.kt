package com.family.puzzlepop.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.launch
import com.family.puzzlepop.ui.Mascot
import com.family.puzzlepop.ui.MascotIdle
import com.family.puzzlepop.ui.smooth

private const val CHEER_MS = 2400
private const val TURN = 6.2832f

/**
 * The quarter (1, 2 or 3) of the puzzle newly reached when the placed count goes from [before] to [after],
 * or 0 for none. Only the highest one if a drop passes several; nothing for finishing.
 */
internal fun milestoneCrossed(before: Int, after: Int, total: Int): Int {
    if (after >= total) return 0
    for (q in 3 downTo 1) if (before * 4 < q * total && after * 4 >= q * total) return q
    return 0
}

/**
 * The purple mascot pops up from the bottom edge, hops twice, waves and ducks away when a milestone is passed.
 * The first count seen is only remembered, so reopening a puzzle cheers nothing. Takes no touches.
 */
@Composable
internal fun MilestoneCheer(placed: Int, total: Int, modifier: Modifier = Modifier) {
    val seen = remember { intArrayOf(-1) }
    val run = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(placed) {
        val before = seen[0]
        seen[0] = placed
        if (before < 0 || run.isRunning || milestoneCrossed(before, placed, total) == 0) return@LaunchedEffect
        // In the screen's scope: the next piece placed must not cut the cheer short.
        scope.launch {
            run.snapTo(0f)
            run.animateTo(1f, tween(CHEER_MS, easing = LinearEasing))
        }
    }
    if (!run.isRunning) return
    Mascot(modifier.size(140.dp), idle = MascotIdle.STILL) {
        val t = run.value
        // Up (first 20%), two hops, a wave, down (last 15%).
        val hidden = when {
            t < 0.2f -> 1f - t / 0.2f
            t > 0.85f -> (t - 0.85f) / 0.15f
            else -> 0f
        }
        val wave = if (t in 0.2f..0.65f) sin((t - 0.2f) / 0.45f * TURN) else 0f
        val up = abs(wave)
        lift = 0.45f * up - 1.1f * hidden * hidden
        turn = 8f * wave
        squash = if (t in 0.2f..0.65f) 0.7f * (1f - up / 0.35f).coerceAtLeast(0f) - 0.3f * up else 0f
        head = -14f * wave
        joy = if (t in 0.2f..0.65f) 1f else 0f
        laugh = smooth(0.12f, 0.22f, t)
        // It peeks up at the puzzle on the way in, and waves goodbye.
        lookY = -(1f - smooth(0.1f, 0.2f, t))
        val bye = smooth(0.65f, 0.7f, t)
        hand = 24f * wave + bye * (-24f + 28f * sin(t * TURN * 6))
        blink = if (t in 0.7f..0.76f) sin((t - 0.7f) / 0.06f * TURN / 2) else 0f
    }
}
