package com.family.puzzlepop.kid

internal const val BREAK_STARS = 6

/** How a break stands: the part still to go (1 at the start, 0 at the end) and the stars earned so far. */
internal data class BreakProgress(val fractionLeft: Float, val starsLit: Int)

/**
 * Only the end of a break is known, so its length comes from the current setting. Time added to or taken off a
 * running break (or a changed setting) is clamped: the ring is then just full or empty for a while.
 */
internal fun breakProgress(endsAtEpochMs: Long, nowEpochMs: Long, breakMin: Int): BreakProgress {
    val total = breakMin.coerceAtLeast(1) * 60_000L
    val left = (endsAtEpochMs - nowEpochMs).coerceIn(0L, total)
    return BreakProgress(left / total.toFloat(), ((total - left) * BREAK_STARS / total).toInt())
}
