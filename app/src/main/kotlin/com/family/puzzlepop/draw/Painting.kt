package com.family.puzzlepop.draw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.family.puzzlepop.engine.draw.Brush
import com.family.puzzlepop.engine.draw.DrawOp
import com.family.puzzlepop.engine.draw.FillOp
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.Paper
import com.family.puzzlepop.engine.draw.PaperKind
import com.family.puzzlepop.engine.draw.StampOp
import com.family.puzzlepop.engine.draw.StampShape
import com.family.puzzlepop.engine.draw.StrokeOp
import com.family.puzzlepop.engine.draw.floodFill
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** How far (sum over red, green, blue) a colour may be off and still be filled; photos have noise but need edges. */
private const val FILL_TOLERANCE = 152
private const val FILL_TOLERANCE_PHOTO = 112

/** A fill also runs this many pixels under the lines around it. */
private const val FILL_GROW = 2

/**
 * The paint on one paper: a bitmap that strokes, stamps and fills are drawn into. The same steps always give the
 * same picture. Used by one thread at a time.
 */
class Painting(context: Context, val paper: Paper, val art: PaperArt) {
    /** The paint alone, transparent where there is none. */
    val paint: Bitmap = Bitmap.createBitmap(paper.pixelWidth, paper.pixelHeight, Bitmap.Config.ARGB_8888)
    internal val canvas = Canvas(paint).apply { scale(PAINT_SCALE, PAINT_SCALE) }
    internal val night = paper.kind == PaperKind.NIGHT
    private val context = context.inLightTheme()

    /** Called with the area (paper units) about to change, before it does. */
    var beforeChange: ((RectF) -> Unit)? = null

    fun apply(op: DrawOp) {
        when (op) {
            is StrokeOp -> {
                val painter = StrokePainter(this, op.brush, op.ink, op.size, op.seed)
                for (i in 0 until op.points.size / 2) painter.add(op.points[2 * i], op.points[2 * i + 1])
                painter.end()
            }
            is StampOp -> stamp(op)
            is FillOp -> fill(op)
        }
    }

    private fun stamp(op: StampOp) {
        val reach = op.width * 0.8f
        beforeChange?.invoke(RectF(op.x - reach, op.y - reach, op.x + reach, op.y + reach))
        drawStamp(canvas, op, 1f)
    }

    /** Draws [op] at [scale] of its size on a [canvas] in paper units (also for its pop on the screen). */
    fun drawStamp(canvas: Canvas, op: StampOp, scale: Float) {
        val r = op.width * scale / 2
        if (night) canvas.drawBitmap(glow(Color.WHITE), null, RectF(op.x - r * 1.5f, op.y - r * 1.5f, op.x + r * 1.5f, op.y + r * 1.5f), STAMP_GLOW)
        canvas.save()
        canvas.rotate(Math.toDegrees(op.turn.toDouble()).toFloat(), op.x, op.y)
        canvas.drawBitmap(stampPicture(op.shape, (op.width * PAINT_SCALE).roundToInt()), null, RectF(op.x - r, op.y - r, op.x + r, op.y + r), SMOOTH)
        canvas.restore()
    }

    private val stamps = HashMap<Pair<StampShape, Int>, Bitmap>()

    private fun stampPicture(shape: StampShape, px: Int): Bitmap = stamps.getOrPut(shape to px) {
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also {
            ContextCompat.getDrawable(context, shape.drawable)!!.mutate().apply { setBounds(0, 0, px, px) }.draw(Canvas(it))
        }
    }

    private fun fill(op: FillOp) {
        val w = paint.width
        val h = paint.height
        val seen = flatten()
        val pixels = IntArray(w * h)
        seen.getPixels(pixels, 0, w, 0, 0, w, h)
        seen.recycle()
        val tolerance = if (paper.kind == PaperKind.PHOTO) FILL_TOLERANCE_PHOTO else FILL_TOLERANCE
        val area = floodFill(pixels, w, h, (op.x * PAINT_SCALE).toInt(), (op.y * PAINT_SCALE).toInt(), tolerance, FILL_GROW) ?: return
        val aw = area.right - area.left
        val ah = area.bottom - area.top
        val colour = op.ink.look.base
        for (y in 0 until ah) for (x in 0 until aw) {
            pixels[y * aw + x] = if (area.mask[(area.top + y) * w + area.left + x] != 0.toByte()) colour else 0
        }
        beforeChange?.invoke(RectF(area.left / PAINT_SCALE, area.top / PAINT_SCALE, area.right / PAINT_SCALE, area.bottom / PAINT_SCALE))
        val patch = Bitmap.createBitmap(pixels, 0, aw, aw, ah, Bitmap.Config.ARGB_8888)
        canvas.save()
        canvas.scale(1 / PAINT_SCALE, 1 / PAINT_SCALE)
        canvas.drawBitmap(patch, area.left.toFloat(), area.top.toFloat(), null)
        canvas.restore()
        patch.recycle()
    }

    /** The finished picture: paper, paint and outlines in one. With a copy of the [paint] it can be made on any thread. */
    fun flatten(paint: Bitmap = this.paint): Bitmap {
        val out = art.base.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        c.drawBitmap(paint, 0f, 0f, null)
        art.lines?.let { c.drawBitmap(it, 0f, 0f, null) }
        return out
    }

    // --- Shared by the strokes of this painting ---

    private val glows = HashMap<Int, Bitmap>()

    /** A soft round light in [colour]. */
    internal fun glow(colour: Int): Bitmap = glows.getOrPut(colour) {
        Bitmap.createBitmap(GLOW_PX, GLOW_PX, Bitmap.Config.ARGB_8888).also {
            val r = GLOW_PX / 2f
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            p.shader = RadialGradient(r, r, r, intArrayOf(colour, ColorUtils.setAlphaComponent(colour, 90), colour and 0xFFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            Canvas(it).drawCircle(r, r, r, p)
        }
    }

    private val grains = HashMap<Ink, Bitmap>()

    /**
     * Crayon wax: a few shades of the ink with holes where the paper shows. Only whole pixels, on or off, so a line
     * looks the same however many short overlapping pieces it is drawn in.
     */
    internal fun grain(ink: Ink): Bitmap = grains.getOrPut(ink) {
        val rng = Random(5)
        val shades = intArrayOf(ink.look.base, ColorUtils.blendARGB(ink.look.base, Color.WHITE, 0.14f), ColorUtils.blendARGB(ink.look.base, ink.look.dark, 0.14f))
        val px = IntArray(GRAIN_PX * GRAIN_PX) {
            val v = rng.nextFloat()
            if (v < 0.17f) 0 else shades[if (v < 0.6f) 0 else if (v < 0.85f) 1 else 2]
        }
        Bitmap.createBitmap(px, GRAIN_PX, GRAIN_PX, Bitmap.Config.ARGB_8888)
    }

    internal companion object {
        const val GLOW_PX = 96
        const val GRAIN_PX = 160
        val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val STAMP_GLOW = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 90 }
    }
}

/** Distance (paper units) over which the rainbow moves on by one colour. */
private const val RAINBOW_STEP = 90f

/**
 * Draws one line into [painting], point by point as the finger moves. Curves run from the middle of one pair of
 * points to the middle of the next, so the line is always half a step behind until [end].
 */
class StrokePainter(private val painting: Painting, private val brush: Brush, private val ink: Ink, size: Int, seed: Int) {
    private val canvas = painting.canvas
    private val width = brush.width(size)

    /** Nothing is drawn further from the points than this: undo keeps the pixels up to here. */
    private val reach = 2f + width * when {
        brush == Brush.SPARKLE -> if (painting.night) 1.75f else 1.25f // the farthest sparkle, with its glow at night
        painting.night && brush != Brush.ERASER -> 1.35f // the glow round the line
        else -> 0.5f
    }
    private val rng = Random(seed)
    private val path = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = width
        when (brush) {
            Brush.ERASER -> xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            Brush.CRAYON -> {
                isFilterBitmap = false
                shader = BitmapShader(painting.grain(ink), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                    // Every line has its own grain, so going over a spot again fills it in, as with real wax.
                    setLocalMatrix(Matrix().apply { setTranslate(rng.nextInt(Painting.GRAIN_PX).toFloat(), rng.nextInt(Painting.GRAIN_PX).toFloat()) })
                }
            }
            else -> color = ink.look.base
        }
    }
    private val dab = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val spot = RectF()

    private var count = 0
    private var x0 = 0f // the point before last
    private var y0 = 0f
    private var x1 = 0f // the last point
    private var y1 = 0f
    private var length = 0f
    private var toDab = 0f
    private var toSparkle = 0f

    fun add(x: Float, y: Float) {
        val fromX = if (count == 0) x else x1
        val fromY = if (count == 0) y else y1
        val step = hypot(x - fromX, y - fromY)
        painting.beforeChange?.let { before ->
            val oldX = if (count < 2) x else x0
            val oldY = if (count < 2) y else y0
            before(RectF(minOf(oldX, fromX, x) - reach, minOf(oldY, fromY, y) - reach, maxOf(oldX, fromX, x) + reach, maxOf(oldY, fromY, y) + reach))
        }
        if (brush != Brush.ERASER && (painting.night || brush == Brush.SPARKLE)) dabs(fromX, fromY, x, y, step)
        length += step
        if (brush == Brush.SPARKLE) {
            sparkles(fromX, fromY, x, y, step)
        } else if (count == 0) {
            segment(x, y, x, y, x + 0.01f, y)
        } else {
            val fx = if (count == 1) x1 else (x0 + x1) / 2
            val fy = if (count == 1) y1 else (y0 + y1) / 2
            segment(fx, fy, x1, y1, (x1 + x) / 2, (y1 + y) / 2)
        }
        x0 = fromX
        y0 = fromY
        x1 = x
        y1 = y
        count++
    }

    /** The last half step, up to where the finger left. */
    fun end() {
        if (count > 1 && brush != Brush.SPARKLE) segment((x0 + x1) / 2, (y0 + y1) / 2, (x0 + 3 * x1) / 4, (y0 + 3 * y1) / 4, x1, y1)
    }

    private fun segment(ax: Float, ay: Float, cx: Float, cy: Float, bx: Float, by: Float) {
        if (brush != Brush.RAINBOW) {
            path.rewind()
            path.moveTo(ax, ay)
            path.quadTo(cx, cy, bx, by)
            canvas.drawPath(path, line)
            return
        }
        // In short pieces, so the colours run into each other on a quick swipe too.
        val long = hypot(cx - ax, cy - ay) + hypot(bx - cx, by - cy)
        val n = ceil(long / 8f).toInt().coerceIn(1, 60)
        var px = ax
        var py = ay
        for (i in 1..n) {
            val t = i / n.toFloat()
            val u = 1 - t
            val qx = u * u * ax + 2 * u * t * cx + t * t * bx
            val qy = u * u * ay + 2 * u * t * cy + t * t * by
            line.color = rainbow(length - long * u)
            canvas.drawLine(px, py, qx, qy, line)
            px = qx
            py = qy
        }
    }

    private fun rainbow(at: Float): Int {
        val t = max(0f, at) / RAINBOW_STEP
        val k = t.toInt()
        return ColorUtils.blendARGB(RAINBOW[k % RAINBOW.size], RAINBOW[(k + 1) % RAINBOW.size], t - k)
    }

    /** Soft spots along the way: the glow round a line on night paper, or the haze under the sparkles. */
    private fun dabs(ax: Float, ay: Float, bx: Float, by: Float, step: Float) {
        val haze = brush == Brush.SPARKLE
        val r = width * if (haze) 0.62f else 1.35f
        val gap = width * 0.3f
        val colour = when {
            brush == Brush.RAINBOW -> RAINBOW[(length / RAINBOW_STEP).toInt() % RAINBOW.size]
            ink == Ink.BLACK && painting.night -> Ink.GRAPE.look.base
            else -> ink.look.base
        }
        dab.alpha = if (haze) 34 else 46
        while (toDab <= step) {
            val t = if (step == 0f) 0f else toDab / step
            val x = ax + (bx - ax) * t
            val y = ay + (by - ay) * t
            spot.set(x - r, y - r, x + r, y + r)
            canvas.drawBitmap(painting.glow(colour), null, spot, dab)
            toDab += gap
        }
        toDab -= step
    }

    /** Stars and dots strewn along the way, thinning out to the sides. */
    private fun sparkles(ax: Float, ay: Float, bx: Float, by: Float, step: Float) {
        repeat(if (count == 0) 5 else 0) { sparkle(ax, ay) }
        while (toSparkle <= step) {
            val t = if (step == 0f) 0f else toSparkle / step
            sparkle(ax + (bx - ax) * t, ay + (by - ay) * t)
            toSparkle += SPARKLE_GAP
        }
        toSparkle -= step
    }

    private fun sparkle(x: Float, y: Float) {
        val a = rng.nextFloat() * 2 * PI.toFloat()
        val d = sqrt(rng.nextFloat()) * width * 0.75f
        val px = x + cos(a) * d
        val py = y + sin(a) * d
        val v = rng.nextFloat()
        val look = ink.look
        val colour = when {
            v < 0.45f -> look.base
            v < 0.65f -> look.dark
            v < 0.85f -> Ink.SUN.look.base
            painting.night -> Color.WHITE
            else -> look.light
        }
        val s = rng.nextFloat()
        val r = width * (0.05f + 0.17f * s * s + if (rng.nextInt(5) == 0) 0.1f else 0f)
        dab.alpha = 255
        if (painting.night) {
            dab.alpha = 90
            spot.set(px - 3 * r, py - 3 * r, px + 3 * r, py + 3 * r)
            canvas.drawBitmap(painting.glow(colour), null, spot, dab)
        }
        dab.color = colour
        if (rng.nextBoolean()) star(px, py, r * 1.5f) else canvas.drawCircle(px, py, r * 0.7f, dab)
    }

    private fun star(x: Float, y: Float, r: Float) {
        path.rewind()
        for (k in 0 until 8) {
            val a = k * PI.toFloat() / 4
            val q = if (k % 2 == 0) r else r * 0.38f
            if (k == 0) path.moveTo(x + sin(a) * q, y - cos(a) * q) else path.lineTo(x + sin(a) * q, y - cos(a) * q)
        }
        path.close()
        canvas.drawPath(path, dab)
    }

    private companion object {
        const val SPARKLE_GAP = 7f
    }
}
