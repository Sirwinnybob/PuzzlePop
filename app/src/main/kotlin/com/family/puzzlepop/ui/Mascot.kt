package com.family.puzzlepop.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.family.puzzlepop.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TWO_PI = (2 * PI).toFloat()
private const val STARS = 6
private const val GREET_AFTER_MS = 700L
private val STAR_COLORS = arrayOf(Color(0xFFFFB400), Color(0xFFFF5A5F), Color(0xFF3DA5FF))

/**
 * The mascot, alive: it blinks, looks around and now and then waves, dances or hops ([idle]). Drawn like the
 * icon of the same name, so it can stand wherever that did. With the flat grown-up icons ([LocalIconStyle]) it is
 * that flat, faceless piece instead, which keeps still unless it is tapped or the screen moves it.
 *
 * @param tappable a tap makes it do a trick and throw a few stars. Pure decoration: no ripple, nothing for a screen reader.
 * @param floating also bobs and sways without a pause (this does ask for every frame).
 * @param greets waves once, shortly after it first appears.
 * @param description for a screen reader; null when a text beside it says it all.
 * @param pose the screen's own part: changes the pose, after the idle moves. Runs while drawing, so it may read
 * animated state freely.
 */
@Composable
fun Mascot(
    modifier: Modifier = Modifier,
    who: MascotBody = MascotBody.PIECE,
    idle: MascotIdle = MascotIdle.LIVELY,
    tappable: Boolean = false,
    floating: Boolean = false,
    greets: Boolean = false,
    description: String? = null,
    motion: MascotMotion = remember { MascotMotion() },
    pose: (MascotPose.() -> Unit)? = null,
) {
    val flat = LocalIconStyle.current == IconStyle.GROWN_UP
    val art = rememberMascotArt(who)
    val flatIcon = iconPainter(if (who == MascotBody.PIECE) R.drawable.ic_puzzle_piece else R.drawable.ic_kid_mode)
    val seconds = if (floating) rememberIdleSeconds() else null
    var greeted by rememberSaveable { mutableStateOf(!greets) }
    val moving = idleMotionOn() && !flat
    LaunchedEffect(moving, idle) {
        if (!moving) return@LaunchedEffect
        if (!greeted) {
            delay(GREET_AFTER_MS)
            greeted = true
            motion.play(MascotMove.WAVE)
        }
        motion.idle(idle)
    }
    val scope = rememberCoroutineScope()
    val now = remember { MascotPose() }
    val star = remember { Path() }
    Spacer(
        modifier
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description; role = Role.Image })
            .then(if (tappable) Modifier.pointerInput(motion) { detectTapGestures { scope.launch { motion.tapped() } } } else Modifier)
            // A layer of its own: a move redraws the mascot, not the screen around it.
            .graphicsLayer()
            .drawBehind {
                now.reset()
                if (seconds != null) now.float(seconds.floatValue)
                motion.put(now)
                pose?.invoke(now)
                val tap = motion.tapProgress
                if (tap < 1f) tapStars(star, tap)
                if (flat) withTransform({ stand(now, size.width, who) }) { with(flatIcon) { draw(size) } }
                else with(art) { draw(now) }
            },
    )
}

/** Hovering: a slow bob and sway, with the tabs drifting along. */
private fun MascotPose.float(t: Float) {
    lift += 0.04f * sin(t * TWO_PI / 3.2f)
    turn += 5f * sin(t * TWO_PI / 4.6f)
    head += 7f * sin(t * TWO_PI / 2.3f)
    hand += 9f * sin(t * TWO_PI / 1.9f)
}

private fun DrawScope.tapStars(path: Path, h: Float) {
    val d = size.minDimension * (0.35f + 0.65f * (1f - (1f - h) * (1f - h)))
    for (k in 0 until STARS) {
        val a = k * TWO_PI / STARS
        drawStar(
            path, Offset(center.x + cos(a) * d, center.y + sin(a) * d), size.minDimension * 0.13f,
            STAR_COLORS[k % STAR_COLORS.size], alpha = 1f - h, turn = h * TWO_PI / 2,
        )
    }
}
