package com.family.puzzlepop.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.family.puzzlepop.R
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.launch
import com.family.puzzlepop.ui.iconPainter

private const val CHEER_MS = 1800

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
 * The purple mascot pops up from the bottom edge, hops twice and ducks away when a milestone is passed.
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
    Icon(
        iconPainter(R.drawable.ic_puzzle_piece),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = modifier.size(140.dp).graphicsLayer {
            val t = run.value
            // Up (first 20%), two hops, down (last 20%).
            val hidden = when {
                t < 0.2f -> 1f - t / 0.2f
                t > 0.8f -> (t - 0.8f) / 0.2f
                else -> 0f
            }
            val wave = if (t in 0.2f..0.8f) sin((t - 0.2f) / 0.6f * 6.2832f) else 0f
            translationY = size.height * (hidden * hidden - 0.45f * abs(wave))
            rotationZ = 8f * wave
        },
    )
}
