package com.family.puzzlepop.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val TWO_PI = (2 * PI).toFloat()

/** How far a button shrinks while a finger is on it (the same as the new-puzzle sheet's toy tiles). */
private const val SQUISH_SCALE = 0.93f

/** Pop-in: start size, gap between items, the last index that still waits longer, and how long newcomers count. */
private const val POP_FROM = 0.8f
private const val POP_STEP_MS = 60L
private const val POP_MAX_STEPS = 8
private const val POP_WINDOW_MS = 1500L

/** False while something covers the screen (nap, break), so no idle loop keeps drawing frames under it. */
val LocalIdleMotion = compositionLocalOf { true }

/** Whether continuous idle animations may run: not covered, and the system hasn't removed animations. */
@Composable
fun idleMotionOn(): Boolean {
    val animators = remember { ValueAnimator.areAnimatorsEnabled() }
    return LocalIdleMotion.current && animators
}

/** Idle drifting is slow (a pixel or so a step): 30 steps a second look the same as 120 and spare the battery. */
private const val IDLE_STEP_NANOS = 1_000_000_000L / 30
private const val IDLE_WAIT_MS = 20L

/**
 * Seconds of idle animation so far, in steps of [IDLE_STEP_NANOS]; stands still (and asks for no frames) while
 * idle motion is off. Read it in draw or graphicsLayer lambdas only, so nothing recomposes each frame.
 */
@Composable
fun rememberIdleSeconds(): FloatState {
    val on = idleMotionOn()
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        var last = -1L
        while (true) {
            val stepped = withInfiniteAnimationFrameNanos { now ->
                // All clocks step on the same frames, or together they would draw more of them.
                val step = last < 0 || now / IDLE_STEP_NANOS != last / IDLE_STEP_NANOS
                if (step) {
                    if (last >= 0) seconds.floatValue += (now - last) / 1e9f
                    last = now
                }
                step
            }
            if (stepped) delay(IDLE_WAIT_MS) // don't wake up for most of the frames in between
        }
    }
    return seconds
}

/** Shrinks a little while pressed and bounces back on release. Layer only, so nothing around it moves. */
@Composable
fun Modifier.squish(interaction: InteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    return squish(pressed)
}

/** [squish] for a control that tracks its own finger. */
@Composable
fun Modifier.squish(pressed: Boolean): Modifier {
    val scale = animateFloatAsState(if (pressed) SQUISH_SCALE else 1f, spring(dampingRatio = 0.35f, stiffness = 700f), label = "squish")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Which items of a screen have had their entrance. Only items that turn up shortly after the first one
 * pop in; after that (scrolling, coming back, rotating) everything is simply there.
 */
class PopIns(private var closed: Boolean = false) {
    private val seen = HashSet<String>()
    private var firstAt = -1L

    /** True once per [key], while the screen is still arriving. */
    fun claim(key: String): Boolean {
        if (closed) return false
        val now = SystemClock.uptimeMillis()
        if (firstAt < 0) firstAt = now
        if (now - firstAt > POP_WINDOW_MS) return false
        return seen.add(key)
    }
}

/** A [PopIns] for this screen; restored (after rotation or navigating back) as already finished. */
@Composable
fun rememberPopIns(): PopIns =
    rememberSaveable(saver = Saver<PopIns, Boolean>(save = { true }, restore = { PopIns(closed = true) })) { PopIns() }

/** Grows and fades in once, [index] steps after the first item. */
@Composable
fun Modifier.popIn(popIns: PopIns, key: String, index: Int): Modifier {
    val fresh = remember(key) { popIns.claim(key) }
    val progress = remember(key) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(key) {
        if (progress.value == 1f) return@LaunchedEffect
        delay(min(index, POP_MAX_STEPS) * POP_STEP_MS)
        progress.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 400f))
    }
    return graphicsLayer {
        val p = progress.value
        val s = POP_FROM + (1f - POP_FROM) * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
    }
}

/** A quick springy pop each time [key] changes (not when first shown). */
@Composable
fun Modifier.popOnChange(key: Any?): Modifier {
    val scale = remember { Animatable(1f) }
    val last = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (last[0] != key) {
            last[0] = key
            scale.snapTo(0.5f)
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f))
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Floats gently up and down. */
@Composable
fun Modifier.idleBob(amplitude: Dp = 4.dp, periodSeconds: Float = 3.2f): Modifier {
    val seconds = rememberIdleSeconds()
    return graphicsLayer { translationY = amplitude.toPx() * sin(seconds.floatValue * TWO_PI / periodSeconds) }
}

/** A five-pointed star, built in [path] (reused by the caller, so drawing many stars allocates nothing). */
fun DrawScope.drawStar(path: Path, centre: Offset, radius: Float, color: Color, alpha: Float = 1f, turn: Float = 0f) {
    path.reset()
    for (k in 0 until 10) {
        val a = turn - TWO_PI / 4 + k * TWO_PI / 10
        val r = if (k % 2 == 0) radius else radius * 0.5f
        val x = centre.x + cos(a) * r
        val y = centre.y + sin(a) * r
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color, alpha = alpha)
}
