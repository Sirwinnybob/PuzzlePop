package com.family.puzzlepop.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TWO_PI = (2 * PI).toFloat()

/** How far a button shrinks while a finger is on it (the same as the new-puzzle sheet's toy tiles). */
private const val SQUISH_SCALE = 0.93f

/** Pop-in: start size, gap between items, the last index that still waits longer, and how long newcomers count. */
private const val POP_FROM = 0.8f
private const val POP_STEP_MS = 60L
private const val POP_MAX_STEPS = 8
private const val POP_WINDOW_MS = 1500L

private const val MASCOT_HOP_MS = 900
private const val MASCOT_STARS = 6
private val STAR_COLORS = arrayOf(Color(0xFFFFB400), Color(0xFFFF5A5F), Color(0xFF3DA5FF))

/** False while something covers the screen (nap, break), so no idle loop keeps drawing frames under it. */
val LocalIdleMotion = compositionLocalOf { true }

/** Whether continuous idle animations may run: not covered, and the system hasn't removed animations. */
@Composable
fun idleMotionOn(): Boolean {
    val animators = remember { ValueAnimator.areAnimatorsEnabled() }
    return LocalIdleMotion.current && animators
}

/**
 * Seconds of idle animation so far; stands still (and asks for no frames) while idle motion is off. Read it
 * in draw or graphicsLayer lambdas only, so nothing recomposes each frame.
 */
@Composable
fun rememberIdleSeconds(): FloatState {
    val on = idleMotionOn()
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        var last = -1L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (last >= 0) seconds.floatValue += (now - last) / 1e9f
                last = now
            }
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

/**
 * A drawing that, when tapped, squashes, jumps, spins and throws a few stars. With [sway] it also idles with a
 * slow bob and sway; without, it asks for no frames until tapped. Pure decoration: a plain tap detector, so no
 * ripple and nothing for a screen reader.
 */
@Composable
fun TappableMascot(@DrawableRes icon: Int, modifier: Modifier = Modifier, sway: Boolean = true) {
    val seconds = if (sway) rememberIdleSeconds() else null
    val hop = remember { Animatable(1f) } // 0..1 through one jump; 1 = standing
    val scope = rememberCoroutineScope()
    val star = remember { Path() }
    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures {
                    scope.launch {
                        hop.snapTo(0f)
                        hop.animateTo(1f, tween(MASCOT_HOP_MS, easing = LinearEasing))
                    }
                }
            }
            .drawBehind {
                val h = hop.value
                if (h >= 1f) return@drawBehind
                val d = size.minDimension * (0.35f + 0.65f * (1f - (1f - h) * (1f - h)))
                for (k in 0 until MASCOT_STARS) {
                    val a = k * TWO_PI / MASCOT_STARS
                    drawStar(
                        star, Offset(center.x + cos(a) * d, center.y + sin(a) * d), size.minDimension * 0.13f,
                        STAR_COLORS[k % STAR_COLORS.size], alpha = 1f - h, turn = h * TWO_PI / 2,
                    )
                }
            },
    ) {
        Icon(
            iconPainter(icon),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = seconds?.floatValue ?: 0f
                val h = hop.value
                // Squash (first 15%), fly and spin (to 85%), squash again on landing.
                val squash = when {
                    h < 0.15f -> sin(h / 0.15f * TWO_PI / 2)
                    h > 0.85f && h < 1f -> sin((h - 0.85f) / 0.15f * TWO_PI / 2)
                    else -> 0f
                }
                val air = ((h - 0.15f) / 0.7f).coerceIn(0f, 1f)
                scaleX = 1f + 0.18f * squash
                scaleY = 1f - 0.22f * squash
                translationY = size.height * (0.04f * sin(t * TWO_PI / 3.2f) - 0.5f * sin(air * TWO_PI / 2) + 0.11f * squash)
                rotationZ = 5f * sin(t * TWO_PI / 4.6f) + 360f * air * air * (3f - 2f * air)
            },
        )
    }
}
