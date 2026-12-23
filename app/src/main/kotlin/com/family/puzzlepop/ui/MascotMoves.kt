package com.family.puzzlepop.ui

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

private const val TURN = (2 * PI).toFloat()

/** 0, up to 1 by [a], and from [b] back to 0: how strongly a move is under way at [t]. */
private fun swell(a: Float, b: Float, t: Float) = smooth(0f, a, t) * (1f - smooth(b, 1f, t))

/** A little hill over [a]..[b], 0 outside. */
private fun hill(a: Float, b: Float, t: Float) = if (t <= a || t >= b) 0f else sin((t - a) / (b - a) * TURN / 2)

/** One jump: squash for the first and last 15%, in the air between. Returns how far through the air (0..1). */
private fun MascotPose.jump(t: Float, height: Float): Float {
    val air = ((t - 0.15f) / 0.7f).coerceIn(0f, 1f)
    val up = sin(air * TURN / 2)
    squash += hill(0f, 0.15f, t) + hill(0.85f, 1f, t) - 0.35f * up
    lift += height * up
    // The tabs trail behind: down on the way up, up on the way down.
    hand += 34f * sin(air * TURN)
    head += 14f * sin(air * TURN)
    return air
}

/** The mascot's repertoire. Each move starts and ends in the resting pose, so any can follow any other. */
enum class MascotMove(val ms: Int, private val act: MascotPose.(t: Float) -> Unit) {
    BLINK(190, { t -> blink = hill(0f, 1f, t) }),
    BLINK_TWICE(520, { t -> blink = hill(0f, 0.38f, t) + hill(0.6f, 1f, t) }),

    /** Looks left, blinks across, looks right. */
    GLANCE(2100, { t ->
        lookX = swell(0.24f, 0.8f, (t * 2 - 1f).coerceAtLeast(0f)) - swell(0.24f, 0.8f, (t * 2).coerceAtMost(1f))
        blink = hill(0.42f, 0.56f, t)
        head += 9f * lookX
        sway += 2.5f * lookX
    }),
    WAVE(1700, { t ->
        val e = swell(0.16f, 0.84f, t)
        hand += e * (-24f + 26f * sin(t * TURN * 4))
        head += e * 6f * sin(t * TURN * 2)
        sway -= 6f * e
        laugh = e
        blink = hill(0.44f, 0.54f, t)
    }),

    /** A little dance on the spot. */
    WIGGLE(1600, { t ->
        val e = swell(0.12f, 0.85f, t)
        sway += 8f * e * sin(t * TURN * 3)
        head -= 20f * e * sin(t * TURN * 3 - 0.9f)
        hand -= 24f * e * sin(t * TURN * 3 - 0.6f)
        squash += 0.35f * e * abs(sin(t * TURN * 3))
        joy = e
        laugh = 0.7f * e
    }),
    HOP(760, { t ->
        jump(t, 0.2f)
        joy = swell(0.15f, 0.85f, t)
        laugh = joy
    }),

    /** A big jump with a full turn. */
    SPIN(900, { t ->
        val air = jump(t, 0.5f)
        turn += 360f * air * air * (3f - 2f * air)
        joy = swell(0.12f, 0.92f, t)
        laugh = joy
    }),
    GIGGLE(1200, { t ->
        val e = swell(0.1f, 0.8f, t)
        turn += 5f * e * sin(t * TURN * 8)
        squash += e * (0.3f + 0.3f * sin(t * TURN * 8 + 1f))
        head += 14f * e * sin(t * TURN * 8 - 1f)
        hand += 20f * e * sin(t * TURN * 8 + 0.5f)
        joy = e
        laugh = e
    }),

    /** Mind blown, as at the top of the piece slider. */
    SURPRISE(1700, { t ->
        val e = swell(0.12f, 0.82f, t)
        shock = e
        val pop = ((t - 0.2f) / 0.6f).coerceIn(0f, 1f)
        blast = if (pop < 0.3f) 1.25f * sin(pop / 0.3f * TURN / 4) else mix(1.25f, 1f, smooth(0.3f, 0.45f, pop)) * (1f - smooth(0.78f, 1f, pop))
        lift += 0.14f * hill(0.14f, 0.36f, t)
        turn += 7f * e * sin(t * TURN * 9) * (1f - smooth(0.2f, 0.7f, t))
        hand -= 30f * e
    }),
    ;

    /** Puts this move, [t] (0..1) of the way through, on top of the [pose]. */
    fun put(pose: MascotPose, t: Float) {
        if (t > 0f && t < 1f) pose.act(t)
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** What the mascot does by itself while nobody touches it. */
enum class MascotIdle {
    /** Nothing. */
    STILL,

    /** Blinks and looks around: for small pictures among other things. */
    CALM,

    /** Also waves, dances and hops now and then. */
    LIVELY,
}

private val CALM_MOVES = listOf(
    MascotMove.BLINK, MascotMove.BLINK, MascotMove.BLINK, MascotMove.BLINK_TWICE, MascotMove.GLANCE,
)
private val LIVELY_MOVES = CALM_MOVES + listOf(MascotMove.GLANCE, MascotMove.WAVE, MascotMove.WIGGLE, MascotMove.HOP)
private val TAP_MOVES = listOf(MascotMove.SPIN, MascotMove.GIGGLE, MascotMove.SURPRISE)

/** 0..1 through a move, and 1 whenever none is running, also when one is cut short. A new run takes over from the last. */
private class MoveClock {
    private val at = mutableFloatStateOf(1f)
    private var runs = 0
    val value: Float get() = at.floatValue

    suspend fun run(ms: Int) {
        val me = ++runs
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale == 0f) return // animations are switched off
        try {
            at.floatValue = 0f
            val start = withFrameNanos { it }
            while (runs == me && at.floatValue < 1f) {
                withFrameNanos { now -> if (runs == me) at.floatValue = ((now - start) / (ms * scale * 1e6f)).coerceAtMost(1f) }
            }
        } finally {
            if (runs == me) at.floatValue = 1f
        }
    }
}

/**
 * Which move the mascot is in. Its clocks only run during a move, so between two it costs no frames. Read
 * [put] and [tapProgress] while drawing, so nothing recomposes.
 */
class MascotMotion {
    private val idleClock = MoveClock()
    private val tapClock = MoveClock()
    private var idleMove = MascotMove.BLINK
    private var tapMove = MascotMove.SPIN
    private var taps = 0

    /** 0..1 through the answer to a tap; 1 when there is none. */
    val tapProgress: Float get() = tapClock.value

    fun put(pose: MascotPose) {
        val tap = tapClock.value
        val idle = idleClock.value
        if (tap < 1f) tapMove.put(pose, tap) else idleMove.put(pose, idle)
    }

    suspend fun play(move: MascotMove) {
        idleMove = move
        idleClock.run(move.ms)
    }

    /** Answers a tap, each time with the next trick. */
    suspend fun tapped() {
        tapMove = TAP_MOVES[taps++ % TAP_MOVES.size]
        tapClock.run(tapMove.ms)
    }

    /** Now and then a move from the [idle] set, for as long as the caller runs. */
    suspend fun idle(idle: MascotIdle) {
        val moves = when (idle) {
            MascotIdle.STILL -> return
            MascotIdle.CALM -> CALM_MOVES
            MascotIdle.LIVELY -> LIVELY_MOVES
        }
        while (true) {
            delay(Random.nextLong(1800, 4800))
            if (tapClock.value == 1f && idleClock.value == 1f) play(moves.random())
        }
    }
}
