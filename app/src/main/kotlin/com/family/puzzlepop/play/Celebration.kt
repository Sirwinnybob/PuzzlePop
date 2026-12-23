package com.family.puzzlepop.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import com.family.puzzlepop.ui.drawStar

// Times (s) in fanfare.wav and finish.wav, mirrored from FANFARE / BIG_HITS / FIREWORKS / CHIME_LAND in
// tools/make_sounds.py.
/** The chord at the top of the simple finish's chime. */
internal const val CHIME_LAND_S = 0.56f
/** The big hits (drum and cymbal): confetti cannons fire. */
internal val FANFARE_BIG_S = floatArrayOf(0.90f, 1.90f, 3.76f)
/** Fireworks burst on the big hits and on the booms between them; the finale is three at once. */
private val FIREWORK_S = floatArrayOf(0.90f, 1.90f, 1.90f, 2.36f, 2.76f, 3.12f, 3.76f, 3.76f, 3.76f)
private const val SHOW_S = 6.0f
private const val DUSK_S = 2.15f
private const val DAWN_S = 5.4f
/** The confetti shower starts with the long chord. */
private const val SHOWER_MS = 1900L

internal val PARTY_COLORS = arrayOf(
    Color(0xFFFF5A5F), Color(0xFFFFB400), Color(0xFF00A699), Color(0xFF7B61FF),
    Color(0xFF3DA5FF), Color(0xFFFF7EB6), Color(0xFF8BD346),
)
internal val GOLD = Color(0xFFFFC93C)
internal val GOLD_SHADE = Color(0xFFE39B14)
internal val GOLD_LIGHT = Color(0xFFFFF0A8)
private val HEART_PINK = Color(0xFFFF6FA5)
private val DUSK_COLOR = Color(0xFF14123A)
private val SPARK_WHITE = Color(0xFFFFF8E1)

/**
 * The puzzle-finished party, played once in step with fanfare.wav: two [Trumpets] that play every
 * note of it (musical notes float out of the bells), confetti cannons from the bottom corners on the big notes,
 * round, star and heart fireworks, and a confetti shower. The picture's own part is [FinishPicture]. Draws nothing once it is over.
 */
@Composable
fun Celebration(modifier: Modifier = Modifier) {
    Box(modifier) {
        FanfareShow(Modifier.fillMaxSize())
        Confetti(Modifier.fillMaxSize(), durationMs = 4000, count = 200, startMs = SHOWER_MS)
    }
}

@Composable
private fun FanfareShow(modifier: Modifier) {
    val density = LocalDensity.current.density
    val parts = remember { ShowParts(Random(System.nanoTime())) }
    val trumpets = remember { Trumpets(Random(System.nanoTime())) }
    val star = remember { Path() }
    val elapsedNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            val now = withFrameNanos { it }
            if (start < 0) start = now
            elapsedNanos.longValue = now - start
            if (now - start > (SHOW_S * 1e9f).toLong()) break
        }
    }
    Canvas(modifier) {
        val t = elapsedNanos.longValue / 1e9f
        if (t > SHOW_S) return@Canvas
        // The lights go down for the fireworks after the long chord, and come up again once they are over.
        val dusk = min((t - DUSK_S) / 0.4f, (DAWN_S - t) / 0.7f).coerceIn(0f, 1f)
        if (dusk > 0f) drawRect(DUSK_COLOR, alpha = 0.6f * dusk)
        fireworks(t, parts, density)
        cannons(t, parts, density, star)
        with(trumpets) { draw(t) }
    }
}

// ---- Fireworks --------------------------------------------------------------------------------------

private const val SPARKS_PER_BURST = 50
private const val ROCKET_S = 0.38f
private const val SPARK_LIFE_S = 1.25f

private fun DrawScope.fireworks(t: Float, p: ShowParts, density: Float) {
    val w = size.width
    val h = size.height
    val reach = min(w, h) * 0.2f
    for (b in FIREWORK_S.indices) {
        val burstAt = FIREWORK_S[b]
        val cx = p.burstX[b] * w
        val cy = p.burstY[b] * h
        val figure = p.burstShape[b] != BurstShape.ROUND
        val color = when (p.burstShape[b]) {
            BurstShape.ROUND -> PARTY_COLORS[p.burstColor[b]]
            BurstShape.STAR -> GOLD
            BurstShape.HEART -> HEART_PINK
        }
        // The rocket climbing to its burst point.
        val r = (t - (burstAt - ROCKET_S)) / ROCKET_S
        if (r in 0f..1f) {
            val e = 1 - (1 - r) * (1 - r) * (1 - r)
            val y = h + 20f * density - (h + 20f * density - cy) * e
            drawLine(SPARK_WHITE, Offset(cx, y), Offset(cx, y + 36f * density * (1 - e * 0.6f)), 3f * density, StrokeCap.Round, alpha = 0.7f)
            drawCircle(SPARK_WHITE, 3.5f * density, Offset(cx, y))
        }
        val a = t - burstAt
        if (a < 0f || a > SPARK_LIFE_S) continue
        // A soft flash at the burst point.
        if (a < 0.22f) drawCircle(color, reach * 0.35f * (a / 0.22f), Offset(cx, cy), alpha = 0.35f * (1 - a / 0.22f))
        val life = a / SPARK_LIFE_S
        val fade = 1 - life * life
        for (k in 0 until SPARKS_PER_BURST) {
            val i = b * SPARKS_PER_BURST + k
            val dx = reach * p.sparkX[i]
            val dy = reach * p.sparkY[i]
            val x = cx + dx * (1 - exp(-3.5f * a))
            val y = cy + dy * (1 - exp(-3.5f * a)) + reach * 0.35f * a * a
            val a0 = max(0f, a - 0.09f)
            val x0 = cx + dx * (1 - exp(-3.5f * a0))
            val y0 = cy + dy * (1 - exp(-3.5f * a0)) + reach * 0.35f * a0 * a0
            val twinkle = if (a > 0.5f) 0.55f + 0.45f * sin(a * 32f + p.sparkPhase[i]) else 1f
            val c = if (p.sparkWhite[i] && !figure) SPARK_WHITE else color
            drawLine(c, Offset(x0, y0), Offset(x, y), 3f * density, StrokeCap.Round, alpha = 0.5f * fade)
            drawCircle(c, (if (figure) 6f else 4.5f) * density * (1 - 0.5f * life), Offset(x, y), alpha = fade * twinkle)
        }
    }
}

// ---- Confetti cannons -------------------------------------------------------------------------------

private const val CANNON_BITS = 55
private const val CANNON_LIFE_S = 2.2f

private fun DrawScope.cannons(t: Float, p: ShowParts, density: Float, star: Path) {
    val w = size.width
    val h = size.height
    val drag = 1.6f
    val gravity = 0.55f * h
    val bitW = 9f * density
    val bitH = 14f * density
    for (hit in FANFARE_BIG_S.indices) {
        val a = t - FANFARE_BIG_S[hit]
        if (a < 0f || a > CANNON_LIFE_S) continue
        val alpha = ((CANNON_LIFE_S - a) / 0.6f).coerceIn(0f, 1f)
        val slow = (1 - exp(-drag * a)) / drag
        for (side in 0..1) {
            for (k in 0 until CANNON_BITS) {
                val i = (hit * 2 + side) * CANNON_BITS + k
                val speed = p.bitSpeed[i] * h
                val vx = cos(p.bitAngle[i]) * speed
                val vy = sin(p.bitAngle[i]) * speed
                val dx = vx * slow + sin(a * 5f + p.bitPhase[i]) * 10f * density
                val x = if (side == 0) dx else w - dx
                val y = h + vy * slow + 0.5f * gravity * a * a
                if (y > h + bitH || x < -bitW || x > w + bitW) continue
                rotate(p.bitSpin[i] * a + p.bitPhase[i] * 57f, Offset(x, y)) {
                    val color = PARTY_COLORS[p.bitColor[i]]
                    when (k % 3) {
                        0 -> drawCircle(color, bitW * 0.55f, Offset(x, y), alpha = alpha)
                        1 -> drawStar(star, Offset(x, y), bitW * 0.9f, color, alpha)
                        else -> drawRect(
                            color,
                            topLeft = Offset(x - bitW / 2, y - bitH / 2),
                            size = Size(bitW, bitH * (0.5f + 0.5f * sin(a * 9f + p.bitPhase[i]))),
                            alpha = alpha,
                        )
                    }
                }
            }
        }
    }
}

/** The figure a firework's sparks draw. */
private enum class BurstShape { ROUND, STAR, HEART }

/** Every random choice for one show, made once up front so frames only do arithmetic. */
private class ShowParts(rng: Random) {
    // Fireworks.
    val burstX = floatArrayOf(0.5f, 0.24f, 0.76f, 0.3f, 0.7f, 0.45f, 0.2f, 0.5f, 0.8f)
    val burstY = floatArrayOf(0.24f, 0.28f, 0.24f, 0.34f, 0.3f, 0.26f, 0.3f, 0.26f, 0.3f)
    val burstShape = arrayOf(
        BurstShape.ROUND, BurstShape.ROUND, BurstShape.ROUND, BurstShape.STAR, BurstShape.HEART, BurstShape.STAR,
        BurstShape.ROUND, BurstShape.HEART, BurstShape.ROUND,
    )
    val burstColor = IntArray(FIREWORK_S.size) { (it * 3 + rng.nextInt(2)) % PARTY_COLORS.size }
    private val sparks = FIREWORK_S.size * SPARKS_PER_BURST
    /** Where each spark flies to, as a multiple of the burst's reach. */
    val sparkX = FloatArray(sparks)
    val sparkY = FloatArray(sparks)
    val sparkPhase = FloatArray(sparks) { rng.nextFloat() * 6.28f }
    val sparkWhite = BooleanArray(sparks) { rng.nextFloat() < 0.3f }

    init {
        for (i in 0 until sparks) {
            val ang = (i % SPARKS_PER_BURST) * 6.2832f / SPARKS_PER_BURST
            when (burstShape[i / SPARKS_PER_BURST]) {
                BurstShape.ROUND -> {
                    val a = ang + rng.nextFloat() * 0.12f
                    val speed = 0.65f + rng.nextFloat() * 0.4f
                    sparkX[i] = cos(a) * speed
                    sparkY[i] = sin(a) * speed
                }
                BurstShape.STAR -> {
                    // Out along five points: 1 at a tip, 0.45 between two.
                    val tip = abs((ang / 6.2832f * 5) % 1f - 0.5f) * 2
                    val far = 1.3f * (0.42f + 0.58f * tip)
                    sparkX[i] = sin(ang) * far
                    sparkY[i] = -cos(ang) * far
                }
                BurstShape.HEART -> {
                    val s = sin(ang)
                    sparkX[i] = 1.2f * s * s * s
                    sparkY[i] = -1.2f * (13 * cos(ang) - 5 * cos(2 * ang) - 2 * cos(3 * ang) - cos(4 * ang)) / 16
                }
            }
        }
    }

    // Cannon confetti: up and inward from each bottom corner (angle in radians, screen y is down).
    private val bits = FANFARE_BIG_S.size * 2 * CANNON_BITS
    val bitAngle = FloatArray(bits) { Math.toRadians(-82.0 + rng.nextDouble() * 44.0).toFloat() }
    val bitSpeed = FloatArray(bits) { 1.0f + rng.nextFloat() * 0.9f }
    val bitSpin = FloatArray(bits) { (rng.nextFloat() - 0.5f) * 900f }
    val bitPhase = FloatArray(bits) { rng.nextFloat() * 6.28f }
    val bitColor = IntArray(bits) { rng.nextInt(PARTY_COLORS.size) }
}
