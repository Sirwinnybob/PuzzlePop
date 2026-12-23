package com.family.puzzlepop.play

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.family.puzzlepop.R
import kotlin.math.pow

/** The play screen's short sound effects, preloaded into a [SoundPool]. Call [release] when done. */
class SoundFx(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val snap = pool.load(context, R.raw.snap, 1)
    private val join = pool.load(context, R.raw.join, 1)
    private val finish = pool.load(context, R.raw.finish, 1)
    private val fanfare = pool.load(context, R.raw.fanfare, 1)
    private val tray = pool.load(context, R.raw.tray, 1)
    private val hint = pool.load(context, R.raw.hint, 1)
    private val land = pool.load(context, R.raw.land, 1)
    private val splash = pool.load(context, R.raw.splash, 1)

    /** Off: every sound is skipped (the grown-up's Sounds switch). */
    var enabled = true

    /** The click of a piece going home, a little higher the further the puzzle is along (see [snapRate]). */
    fun snap(placed: Int, total: Int) = play(snap, snapRate(placed, total))
    fun join() = play(join)
    fun finish() = play(finish)
    fun fanfare() = play(fanfare)
    fun tray() = play(tray)
    fun hint() = play(hint)

    /** A piece put down where it doesn't fit: just the sound of it landing. */
    fun land() = play(land)

    /** Draw mode: a tool or colour is picked, a stamp lands ([n]: which one), the bucket is poured out. */
    fun pick() = play(join)
    fun stamp(n: Int) = play(snap, 0.9f + 0.05f * n)
    fun splash() = play(splash)

    fun release() = pool.release()

    // SoundPool.play is asynchronous and cheap; a sound that hasn't finished loading is silently skipped.
    private fun play(id: Int, rate: Float = 1f) {
        if (enabled) pool.play(id, VOLUME, VOLUME, 1, 0, rate)
    }

    private companion object {
        const val VOLUME = 0.9f
    }
}

/** Playback rate of the snap: climbs a fifth (7 semitones) from the first piece to the last. */
internal fun snapRate(placed: Int, total: Int): Float =
    if (total <= 1) 1f else 2f.pow(7f / 12f * ((placed - 1f) / (total - 1)).coerceIn(0f, 1f))
