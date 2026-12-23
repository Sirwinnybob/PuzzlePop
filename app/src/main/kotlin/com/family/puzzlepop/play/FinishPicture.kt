package com.family.puzzlepop.play

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import com.family.puzzlepop.engine.PuzzleLayout
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Which finish show is on, with the times (s) its picture effects share with its sound. */
enum class FinishShow(
    /** Waves of hopping pieces: the first runs out from the last piece placed, the others from the middle. */
    internal val waves: FloatArray,
    /** The chord lands: light sweeps over the picture, and it starts to twinkle. */
    internal val landAt: Float,
    /** A gold frame jumps off the picture. */
    internal val frames: FloatArray,
    internal val lengthS: Float,
    /** When the "Puzzle complete" card comes up. */
    internal val cardAtMs: Long,
) {
    SIMPLE(floatArrayOf(0.05f), CHIME_LAND_S, floatArrayOf(CHIME_LAND_S), 2.8f, 1100),
    BIG(floatArrayOf(0.05f, 1.90f, 3.76f), 1.90f, FANFARE_BIG_S, 5.4f, 2000),
}

private const val WAVE_SPREAD_S = 0.62f
private const val HOP_S = 0.36f
private const val HOP_GROW = 0.17f
private const val SWEEP_S = 0.75f
private const val SWEEP_TILT_DEG = 18f
private const val FRAME_S = 0.8f
private const val GLINTS = 14
private const val GLINT_S = 0.7f
private val FRAME_GOLD = Color(0xFFFFC93C)

/**
 * The finished picture's own part of the show: its pieces hop in a wave that starts where the last one went
 * in, a band of light sweeps across, a gold frame springs off its edge and little lights twinkle on it. Drawn
 * over the resting board, which stays as it is; a hopping piece grows, so it always hides its still copy.
 */
@Composable
internal fun FinishPicture(
    show: FinishShow,
    camera: () -> Camera?,
    layout: PuzzleLayout,
    /** World position the first wave starts from. */
    from: Offset,
    bitmaps: Array<Bitmap>,
    drawW: FloatArray,
    drawH: FloatArray,
) {
    val boardW = layout.spec.imageWidth.toFloat()
    val boardH = layout.spec.imageHeight.toFloat()
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(show) {
        var start = -1L
        while (seconds.floatValue < show.lengthS) {
            withFrameNanos { now ->
                if (start < 0) start = now
                seconds.floatValue = (now - start) / 1e9f
            }
        }
    }
    // When each piece hops, after the start of a wave: from the last piece, and from the middle.
    val fromLast = remember { hopDelays(layout, from) }
    val fromMiddle = remember { hopDelays(layout, Offset(boardW / 2, boardH / 2)) }
    // x, y, size and start (0..1) of each twinkle.
    val glints = remember { Random(System.nanoTime()).let { r -> Array(GLINTS) { FloatArray(4) { r.nextFloat() } } } }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val rect = remember { RectF() }
    val path = remember { Path() }
    val light = remember {
        Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.6f), 1f to Color.Transparent, startX = -0.5f, endX = 0.5f)
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val t = seconds.floatValue
        if (t >= show.lengthS) return@Canvas
        val cam = camera() ?: return@Canvas
        val topLeft = cam.toScreen(Offset.Zero)
        val size = Size(boardW * cam.scale, boardH * cam.scale)

        for (w in show.waves.indices) {
            val a = t - show.waves[w]
            if (a < 0f || a > WAVE_SPREAD_S + HOP_S) continue
            val delays = if (w == 0) fromLast else fromMiddle
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save()
                nc.translate(cam.offsetX, cam.offsetY)
                nc.scale(cam.scale, cam.scale)
                for (id in delays.indices) {
                    val hop = (a - delays[id]) / HOP_S
                    if (hop <= 0f || hop >= 1f) continue
                    val grow = HOP_GROW * sin(hop * 3.1416f)
                    val b = layout.pieces[id].bounds
                    val dx = drawW[id] * grow / 2
                    val dy = drawH[id] * grow / 2
                    rect.set(b.left - dx, b.top - dy, b.left + drawW[id] + dx, b.top + drawH[id] + dy)
                    nc.drawBitmap(bitmaps[id], null, rect, paint)
                }
                nc.restore()
            }
        }

        val sweep = (t - show.landAt) / SWEEP_S
        if (sweep in 0f..1f) {
            // Wide and tall enough that the tilted band crosses the whole picture, corner to corner.
            val band = 0.3f * size.width
            val reach = size.width / 2 + size.height * 0.35f + band
            clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
                withTransform({
                    translate(topLeft.x + size.width / 2 + reach * (2 * sweep - 1), topLeft.y + size.height / 2)
                    rotate(SWEEP_TILT_DEG, Offset.Zero)
                    scale(band, 1f, Offset.Zero)
                }) {
                    drawRect(light, Offset(-0.5f, -size.height), Size(1f, 2 * size.height))
                }
            }
        }

        for (at in show.frames) {
            val a = (t - at) / FRAME_S
            if (a !in 0f..1f) continue
            val out = (4f + 34f * (1 - (1 - a) * (1 - a))) * density
            drawRoundRect(
                FRAME_GOLD, Offset(topLeft.x - out, topLeft.y - out), Size(size.width + 2 * out, size.height + 2 * out),
                CornerRadius(out), alpha = 1 - a, style = Stroke((1.5f + 6f * (1 - a)) * density),
            )
        }

        val twinkling = show.lengthS - show.landAt - GLINT_S
        for (g in glints) {
            val a = (t - show.landAt - g[3] * twinkling) / GLINT_S
            if (a !in 0f..1f) continue
            val at = Offset(topLeft.x + size.width * (0.05f + 0.9f * g[0]), topLeft.y + size.height * (0.05f + 0.9f * g[1]))
            drawGlint(path, at, (12f + 16f * g[2]) * density * sin(a * 3.1416f), turnDeg = 40f * a)
        }
    }
}

/** Seconds each piece waits before it hops, so that the wave runs outwards from [from] to the farthest piece. */
internal fun hopDelays(layout: PuzzleLayout, from: Offset): FloatArray {
    val away = FloatArray(layout.pieces.size) {
        val b = layout.pieces[it].bounds
        hypot((b.left + b.right) / 2 - from.x, (b.top + b.bottom) / 2 - from.y)
    }
    val farthest = max(1f, away.max())
    return FloatArray(away.size) { min(1f, away[it] / farthest) * WAVE_SPREAD_S }
}

/** A four-pointed glint of light with a soft glow round it. */
private fun DrawScope.drawGlint(path: Path, at: Offset, r: Float, turnDeg: Float) {
    if (r <= 0f) return
    withTransform({
        translate(at.x, at.y)
        rotate(turnDeg, Offset.Zero)
    }) {
        drawCircle(Color.White, r * 0.55f, Offset.Zero, alpha = 0.3f)
        val n = r * 0.13f
        path.reset()
        path.moveTo(0f, -r)
        path.quadraticTo(n, -n, r, 0f)
        path.quadraticTo(n, n, 0f, r)
        path.quadraticTo(-n, n, -r, 0f)
        path.quadraticTo(-n, -n, 0f, -r)
        path.close()
        drawPath(path, Color.White)
    }
}
