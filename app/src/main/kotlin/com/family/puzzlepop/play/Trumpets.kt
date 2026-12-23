package com.family.puzzlepop.play

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** When each note of the fanfare starts and how long it lasts (s); FANFARE in tools/make_sounds.py. */
internal val FANFARE_NOTES_S = floatArrayOf(0.50f, 0.62f, 0.74f, 0.90f, 1.38f, 1.62f, 1.74f, 1.90f, 3.36f, 3.48f, 3.60f, 3.76f)
internal val FANFARE_LENGTHS_S = floatArrayOf(0.09f, 0.09f, 0.09f, 0.42f, 0.18f, 0.09f, 0.09f, 1.30f, 0.09f, 0.09f, 0.09f, 0.34f)

/**
 * The valves each trumpet holds down for each of those notes: bit 0 is the first valve, next to the player.
 * They are the real fingerings of a B flat trumpet. The left one plays the tune, the right one the harmony:
 * tune G G G C, F G G C, G G G C; harmony G G G G, C D D G, D D D G.
 */
internal val VALVES = arrayOf(
    intArrayOf(V12, V12, V12, V1, OPEN, V12, V12, V1, V12, V12, V12, V1),
    intArrayOf(V12, V12, V12, V12, V1, OPEN, OPEN, V12, OPEN, OPEN, OPEN, V12),
)
internal const val OPEN = 0
internal const val V1 = 1
internal const val V12 = 3

/** Fingers move just ahead of the note, quickly down and a little slower up. */
private const val FINGER_LEAD_S = 0.055f
private const val FINGER_DOWN_S = 0.045f
private const val FINGER_UP_S = 0.09f
/** A rest this long lets the fingers come up. */
private const val REST_S = 0.2f

/**
 * How a player carries the horn: (time, degrees above level). One slow, calm line through the whole tune: up to
 * playing height, a gentle lean into the long chord, down a little for the breath, and a lift for the last one.
 * Nothing here follows single notes; only the valves do.
 */
private val CARRIAGE = floatArrayOf(
    0.00f, 6f,
    0.60f, 25f,
    2.70f, 31f,
    3.40f, 27f,
    4.15f, 35f,
    4.45f, 34f,
    5.20f, 14f,
)
private const val ARRIVE_S = 0.46f
private const val LEAVE_FROM_S = 4.55f
private const val LEAVE_S = 0.6f
/** The second player is a touch behind the first. */
private const val SECOND_LATE_S = 0.03f
private const val NOTE_LIFE_S = 1.5f

/** Two trumpets at the sides of the screen playing the fanfare, with musical notes floating out of their bells. */
internal class Trumpets(rng: Random) {
    private val bell = Path()
    private val flag = Path()

    // Musical notes: one per toot, plus extra ones while the long notes are held.
    private val noteAt = (FANFARE_NOTES_S.toList() + listOf(1.08f, 1.24f, 2.06f, 2.26f, 2.48f, 2.70f, 2.92f, 3.92f)).sorted().toFloatArray()
    private val noteSpeed = FloatArray(noteAt.size) { 0.8f + rng.nextFloat() * 0.6f }
    private val notePhase = FloatArray(noteAt.size) { rng.nextFloat() * 6.28f }
    private val noteColor = IntArray(noteAt.size) { rng.nextInt(PARTY_COLORS.size) }
    private val noteTilt = FloatArray(noteAt.size) { (rng.nextFloat() - 0.5f) * 40f }

    fun DrawScope.draw(t: Float) {
        val w = size.width
        val h = size.height
        val len = min(min(w, h) * 0.32f, w * 0.24f)
        for (side in 0..1) {
            withTransform({
                if (side == 1) scale(-1f, 1f, Offset(w / 2, 0f)) // the right one is a mirror image
                translate(mouthX(t, side, len, w), mouthY(t, side, len, h))
                rotate(-tilt(t, side), pivot = Offset.Zero)
            }) {
                trumpet(t, side, len)
            }
        }
        val noteSize = len * 0.085f
        for (e in noteAt.indices) {
            val a = t - noteAt[e]
            if (a < 0f || a > NOTE_LIFE_S) continue
            val pop = (a / 0.12f).coerceIn(0f, 1f)
            val alpha = ((NOTE_LIFE_S - a) / 0.45f).coerceIn(0f, 1f)
            val travel = len * noteSpeed[e] * (1 - exp(-2.2f * a))
            val wobble = sin(a * 6f + notePhase[e]) * len * 0.05f
            for (side in 0..1) {
                // Leaves from where the bell was at that moment, the way it pointed.
                val rad = tilt(noteAt[e], side) * 0.01745f
                val dirX = cos(rad)
                val dirY = -sin(rad)
                val x = mouthX(noteAt[e], side, len, w) + dirX * (len * 1.04f + travel) - dirY * wobble
                val y = mouthY(noteAt[e], side, len, h) + dirY * (len * 1.04f + travel) + dirX * wobble - len * 0.35f * a
                val sx = if (side == 0) 1f else -1f
                musicNote(Offset(if (side == 0) x else w - x, y), noteSize * pop, PARTY_COLORS[(noteColor[e] + side * 3) % PARTY_COLORS.size], alpha, sx * noteTilt[e], flag)
            }
        }
    }

    // ---- Movement (all in the left trumpet's terms; the right one is mirrored) ----

    /** Degrees the horn points above level. */
    private fun tilt(t: Float, side: Int): Float {
        val u = t - side * SECOND_LATE_S
        return carriage(u) - 1.5f * side + 0.8f * sin(u * 1.7f + side * 1.9f)
    }

    /** The lips: they stay near the edge of the screen while playing. */
    private fun mouthX(t: Float, side: Int, len: Float, w: Float): Float {
        val u = t - side * SECOND_LATE_S
        val arrive = 1 - smooth(u / ARRIVE_S)
        val leave = ((u - LEAVE_FROM_S) / LEAVE_S).coerceIn(0f, 1f).let { it * it }
        return w * 0.03f - len * 1.3f * max01(arrive + leave)
    }

    private fun mouthY(t: Float, side: Int, len: Float, h: Float): Float {
        val u = t - side * SECOND_LATE_S
        // The body rocks slowly from foot to foot.
        return h * 0.62f + len * (0.2f * (1 - smooth(u / ARRIVE_S)) + 0.008f * sin(u * 1.7f + 1f + side * 2.4f))
    }

    /** [CARRIAGE] at [t], eased from one position to the next. */
    private fun carriage(t: Float): Float {
        val last = CARRIAGE.size - 2
        if (t <= CARRIAGE[0]) return CARRIAGE[1]
        if (t >= CARRIAGE[last]) return CARRIAGE[last + 1]
        var k = 0
        while (CARRIAGE[k + 2] < t) k += 2
        return CARRIAGE[k + 1] + (CARRIAGE[k + 3] - CARRIAGE[k + 1]) * smooth((t - CARRIAGE[k]) / (CARRIAGE[k + 2] - CARRIAGE[k]))
    }

    /** How loud the horn is, 0..1; the bell opens with it. */
    private fun blow(t: Float): Float {
        val k = noteNow(t)
        if (k < 0) return 0f
        val a = t - FANFARE_NOTES_S[k]
        val d = FANFARE_LENGTHS_S[k]
        return if (a < d) smooth(a / 0.08f) else exp(-(a - d) / 0.12f)
    }

    /** How far down valve [v] is, 0..1. Fingers stay put through repeated notes and come up in the rests. */
    private fun valve(t: Float, side: Int, v: Int): Float {
        val u = t + FINGER_LEAD_S - side * SECOND_LATE_S
        val k = noteNow(u)
        if (k < 0) return 0f
        val end = FANFARE_NOTES_S[k] + FANFARE_LENGTHS_S[k] + FINGER_LEAD_S
        val next = if (k + 1 < FANFARE_NOTES_S.size) FANFARE_NOTES_S[k + 1] else Float.MAX_VALUE
        val down = down(side, k, v)
        if (down && next - end > REST_S && u > end) return 1 - smooth((u - end) / FINGER_UP_S)
        val rested = k == 0 || FANFARE_NOTES_S[k] - FANFARE_NOTES_S[k - 1] - FANFARE_LENGTHS_S[k - 1] > REST_S
        val before = !rested && down(side, k - 1, v)
        val a = u - FANFARE_NOTES_S[k]
        return when {
            down == before -> if (down) 1f else 0f
            down -> smooth(a / FINGER_DOWN_S)
            else -> 1 - smooth(a / FINGER_UP_S)
        }
    }

    private fun down(side: Int, note: Int, v: Int) = VALVES[side][note] shr v and 1 == 1

    /** The last note begun by [t], or -1 before the first. */
    private fun noteNow(t: Float): Int {
        var k = FANFARE_NOTES_S.size - 1
        while (k >= 0 && FANFARE_NOTES_S[k] > t) k--
        return k
    }

    /** A cartoon trumpet, mouthpiece at the origin and the bell at x = [len]. */
    private fun DrawScope.trumpet(t: Float, side: Int, len: Float) {
        fun o(x: Float, y: Float) = Offset(x * len, y * len)
        val pipe = 0.05f * len
        // The lower loop of tubing, then the lead pipe over it.
        drawRoundRect(GOLD_SHADE, topLeft = o(0.18f, 0f), size = Size(0.46f * len, 0.17f * len),
            cornerRadius = CornerRadius(0.085f * len), style = Stroke(width = 0.045f * len))
        drawLine(GOLD, o(0.04f, 0f), o(0.62f, 0f), pipe, StrokeCap.Round)
        drawLine(GOLD_LIGHT, o(0.08f, -0.012f), o(0.6f, -0.012f), 0.012f * len, StrokeCap.Round)
        // Mouthpiece.
        drawCircle(GOLD_SHADE, 0.04f * len, o(0f, 0f))
        drawCircle(GOLD, 0.028f * len, o(0f, 0f))
        // Three valves: the button on its rod goes down into the cap when its finger presses.
        for (v in 0..2) {
            val vx = 0.33f + 0.09f * v
            val top = -0.255f + 0.088f * valve(t, side, v)
            drawLine(GOLD_SHADE, o(vx, top), o(vx, -0.12f), 0.018f * len)
            drawRoundRect(GOLD_SHADE, topLeft = o(vx - 0.036f, top - 0.004f), size = Size(0.072f * len, 0.026f * len), cornerRadius = CornerRadius(0.013f * len))
            drawRoundRect(PEARL, topLeft = o(vx - 0.034f, top - 0.016f), size = Size(0.068f * len, 0.026f * len), cornerRadius = CornerRadius(0.013f * len))
            drawRect(GOLD_SHADE, topLeft = o(vx - 0.028f, -0.11f), size = Size(0.056f * len, 0.3f * len))
            drawRect(GOLD, topLeft = o(vx - 0.017f, -0.11f), size = Size(0.022f * len, 0.3f * len))
            drawRoundRect(GOLD, topLeft = o(vx - 0.037f, -0.142f), size = Size(0.074f * len, 0.042f * len),
                cornerRadius = CornerRadius(0.014f * len))
        }
        // The bell.
        val r = 0.2f * (1f + 0.04f * blow(t))
        bell.reset()
        bell.moveTo(0.58f * len, -0.028f * len)
        bell.cubicTo(0.8f * len, -0.03f * len, 0.92f * len, -0.07f * len, len, -r * len)
        bell.lineTo(len, r * len)
        bell.cubicTo(0.92f * len, 0.07f * len, 0.8f * len, 0.03f * len, 0.58f * len, 0.028f * len)
        bell.close()
        drawPath(bell, GOLD)
        drawLine(GOLD_LIGHT, o(0.66f, -0.036f), o(0.96f, -r * 0.72f), 0.014f * len, StrokeCap.Round)
        drawOval(GOLD_LIGHT, topLeft = o(1f - 0.035f, -r), size = Size(0.07f * len, 2 * r * len))
        drawOval(GOLD_SHADE, topLeft = o(1f - 0.018f, -r * 0.8f), size = Size(0.036f * len, 1.6f * r * len))
    }
}

private val PEARL = Color(0xFFFFFBF0)

/** An eighth note whose head sits at [at]; [s] is the head's half-width-ish unit. */
private fun DrawScope.musicNote(at: Offset, s: Float, color: Color, alpha: Float, tiltDeg: Float, flag: Path) {
    if (s <= 0f || alpha <= 0f) return
    rotate(tiltDeg, at) {
        drawOval(color, topLeft = Offset(at.x - 0.6f * s, at.y - 0.42f * s), size = Size(1.2f * s, 0.84f * s), alpha = alpha)
        drawRect(color, topLeft = Offset(at.x + 0.42f * s, at.y - 2.3f * s), size = Size(0.2f * s, 2.3f * s), alpha = alpha)
        flag.reset()
        flag.moveTo(at.x + 0.62f * s, at.y - 2.3f * s)
        flag.cubicTo(at.x + 1.4f * s, at.y - 1.9f * s, at.x + 1.35f * s, at.y - 1.3f * s, at.x + 1.0f * s, at.y - 0.9f * s)
        flag.cubicTo(at.x + 1.1f * s, at.y - 1.35f * s, at.x + 0.95f * s, at.y - 1.65f * s, at.x + 0.62f * s, at.y - 1.75f * s)
        flag.close()
        drawPath(flag, color, alpha = alpha)
    }
}

private fun max01(x: Float) = x.coerceIn(0f, 1f)

private fun smooth(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3 - 2 * c)
}
