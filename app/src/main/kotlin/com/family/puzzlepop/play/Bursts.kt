package com.family.puzzlepop.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import com.family.puzzlepop.ui.drawStar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Bursts that can run at once (several fingers); one more takes over the oldest slot. */
private const val SLOTS = 6
private const val LOCK_PARTICLES = 16
private const val PUFF_PARTICLES = 6
private const val LIFE_NANOS = 600_000_000L
private const val FREE = Long.MIN_VALUE
private const val PENDING = -1L

/** How far the particles fly (dp): a lock in kid mode, a lock for grown-ups, and a join. */
private const val KID_LOCK_REACH = 130f
private const val LOCK_REACH = 80f
private const val PUFF_REACH = 40f

/**
 * The little celebrations on the board: a ring, stars and dots when a piece locks (reaching out past the hand
 * that covers it), a small puff when pieces join.
 * A fixed pool made once, so nothing is allocated per particle. Centres are world positions, so a burst
 * follows the camera. The frame loop runs (in [scope]) only while a burst is alive.
 */
internal class Bursts(private val scope: CoroutineScope) {
    private val startedAt = LongArray(SLOTS) { FREE }
    private val age = FloatArray(SLOTS) // 0..1 through its life
    private val wx = FloatArray(SLOTS)
    private val wy = FloatArray(SLOTS)
    private val count = IntArray(SLOTS)
    private val reach = FloatArray(SLOTS)
    private var next = 0
    private val jitter = Random(System.nanoTime()).let { r -> FloatArray(LOCK_PARTICLES) { r.nextFloat() } }
    private val path = Path()
    private var loop: Job? = null

    /** Frame time (ns) of the last step; reading it in [draw] is what redraws the layer. */
    private var clock by mutableLongStateOf(0L)

    fun lock(x: Float, y: Float, kid: Boolean) = add(x, y, LOCK_PARTICLES, if (kid) KID_LOCK_REACH else LOCK_REACH)

    fun join(x: Float, y: Float) = add(x, y, PUFF_PARTICLES, PUFF_REACH)

    private fun add(x: Float, y: Float, particles: Int, dp: Float) {
        wx[next] = x
        wy[next] = y
        count[next] = particles
        reach[next] = dp
        age[next] = 0f
        startedAt[next] = PENDING
        next = (next + 1) % SLOTS
        if (loop?.isActive == true) return
        loop = scope.launch {
            // Looks at the slots again after each frame, so a burst added just as the last one ends still runs.
            while (startedAt.any { it != FREE }) withFrameNanos { step(it) }
        }
    }

    /** Advances to frame time [now], freeing the bursts that are over. */
    private fun step(now: Long) {
        for (s in 0 until SLOTS) {
            if (startedAt[s] == FREE) continue
            if (startedAt[s] == PENDING) startedAt[s] = now
            age[s] = (now - startedAt[s]).toFloat() / LIFE_NANOS
            if (age[s] >= 1f) startedAt[s] = FREE
        }
        clock = now
    }

    fun DrawScope.draw(camera: () -> Camera?) {
        if (clock == 0L) return // nothing yet
        for (s in 0 until SLOTS) {
            if (startedAt[s] == FREE) continue
            // Read only for a live burst, so camera moves alone never redraw this layer.
            val c = (camera() ?: return).toScreen(Offset(wx[s], wy[s]))
            val t = age[s]
            val out = 1f - (1f - t) * (1f - t) * (1f - t)
            val fade = 1f - t * t
            val n = count[s]
            val big = n == LOCK_PARTICLES
            val far = reach[s] * density
            if (big) {
                drawCircle(CONFETTI_COLORS[1], far * (0.35f + 0.65f * out), c, alpha = 0.8f * (1f - t) * (1f - t), style = Stroke(far * 0.07f * (1f - 0.6f * t)))
            }
            for (k in 0 until n) {
                val a = (k + 0.6f * jitter[k]) * 6.2832f / n
                val d = far * out * (0.6f + 0.4f * jitter[(k + 5) % LOCK_PARTICLES])
                val at = Offset(c.x + cos(a) * d, c.y + sin(a) * d)
                val color = CONFETTI_COLORS[k % CONFETTI_COLORS.size]
                if (big && k % 2 == 0) {
                    drawStar(path, at, far * 0.11f * (1f - 0.4f * t), color, fade, turn = t * 3f)
                } else {
                    drawCircle(color, far * 0.055f * (1f - 0.5f * t), at, alpha = fade)
                }
            }
        }
    }
}

/** The bursts' own layer over the table, in screen space. */
@Composable
internal fun BurstLayer(bursts: Bursts, camera: () -> Camera?) {
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        with(bursts) { draw(camera) }
    }
}
