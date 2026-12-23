package com.family.puzzlepop.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.family.puzzlepop.engine.draw.Brush
import com.family.puzzlepop.engine.draw.DrawOp
import com.family.puzzlepop.engine.draw.Drawing
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.PointList
import com.family.puzzlepop.engine.draw.StampOp
import com.family.puzzlepop.engine.draw.StrokeOp
import kotlin.math.floor
import kotlin.math.hypot

/** Points closer together than this (paper units) are left out. */
private const val MIN_STEP = 2.5f

/** Undo steps ready to use when a drawing is opened again. */
private const val STEPS_ON_OPEN = 20

/**
 * A drawing being worked on: its steps so far, the lines under the fingers now, and undo. Lines drawn at the same
 * time (two hands) are one undo step. Everything but [open] is called on the main thread.
 */
class DrawingSession private constructor(val painting: Painting) {
    private class Live(val brush: Brush, val ink: Ink, val size: Int, val seed: Int, val touch: Boolean, var painter: StrokePainter) {
        val points = PointList()
    }

    private val ops = ArrayList<DrawOp>()
    private val tiles = UndoTiles(painting.paint)
    private val live = LinkedHashMap<Int, Live>()

    /** How many of the last [ops] belong to each undo step, and to the one still going on. */
    private val steps = ArrayDeque<Int>()
    private var stepOps = 0

    /** A stamp that is still popping up on the screen: in [ops], but not in the painting yet. */
    var popping: StampOp? = null
        private set

    /** Grows with every change, to tell whether there is anything new to save. */
    var version = 0
        private set

    val isEmpty: Boolean get() = ops.isEmpty() && live.isEmpty()
    val isDrawing: Boolean get() = live.isNotEmpty()

    init {
        painting.beforeChange = tiles::keep
    }

    /** The drawing as it is now; lines still under a finger are not in it. */
    fun drawing() = Drawing(painting.paper, ops.toList())

    /** The picture as it is now. Only its paint is copied here; the (slower) rest is done by the call, on any thread, once. */
    fun picture(): () -> Bitmap {
        settle()
        val paint = painting.paint.copy(Bitmap.Config.ARGB_8888, false)
        return { painting.flatten(paint).also { paint.recycle() } }
    }

    // --- Lines ---

    fun down(pointer: Int, x: Float, y: Float, brush: Brush, ink: Ink, size: Int, seed: Int, touch: Boolean) {
        settle()
        if (live.isEmpty()) tiles.begin()
        val stroke = Live(brush, ink, size, seed, touch, StrokePainter(painting, brush, ink, size, seed))
        live[pointer] = stroke
        add(stroke, x, y)
    }

    /** True if something was drawn. */
    fun move(pointer: Int, x: Float, y: Float): Boolean {
        val stroke = live[pointer] ?: return false
        if (hypot(x - stroke.points.lastX, y - stroke.points.lastY) < MIN_STEP) return false
        add(stroke, x, y)
        return true
    }

    private fun add(stroke: Live, x: Float, y: Float) {
        val rx = PointList.round(x)
        val ry = PointList.round(y)
        stroke.points.add(rx, ry)
        stroke.painter.add(rx, ry)
    }

    fun up(pointer: Int) {
        val stroke = live.remove(pointer) ?: return
        stroke.painter.end()
        ops += StrokeOp(stroke.brush, stroke.ink, stroke.size, stroke.seed, stroke.points.toArray())
        stepOps++
        version++
        if (live.isEmpty()) endStep()
    }

    fun upAll() {
        for (pointer in live.keys.toList()) up(pointer)
    }

    /** Takes back the unfinished lines that [which] says (a palm, or a hand resting before the pen landed). */
    fun drop(which: (pointer: Int, touch: Boolean) -> Boolean): Boolean {
        val gone = live.filter { (pointer, stroke) -> which(pointer, stroke.touch) }.keys
        if (gone.isEmpty()) return false
        live.keys.removeAll(gone)
        // Everything of this step was painted over each other: put the paper back and redraw what stays.
        tiles.undo()
        if (live.isEmpty() && stepOps == 0) return true
        tiles.begin()
        for (op in ops.takeLast(stepOps)) painting.apply(op)
        for (stroke in live.values) {
            stroke.painter = StrokePainter(painting, stroke.brush, stroke.ink, stroke.size, stroke.seed)
            val p = stroke.points.toArray()
            for (i in 0 until p.size / 2) stroke.painter.add(p[2 * i], p[2 * i + 1])
        }
        if (live.isEmpty()) endStep()
        return true
    }

    // --- Stamps and fills ---

    /** A stamp or a fill. With [pop] a stamp only goes on the painting at the next [settle]. */
    fun put(op: DrawOp, pop: Boolean = false) {
        settle()
        val alone = live.isEmpty()
        if (alone) tiles.begin()
        ops += op
        stepOps++
        version++
        if (pop && alone && op is StampOp) {
            popping = op
            return
        }
        painting.apply(op)
        if (alone) endStep()
    }

    /** Puts a stamp that was popping up on the painting for good. */
    fun settle() {
        val op = popping ?: return
        popping = null
        painting.apply(op)
        endStep()
    }

    private fun endStep() {
        tiles.end()
        steps.addLast(stepOps)
        stepOps = 0
    }

    // --- Undo ---

    /**
     * Takes back the last step. False when its old pixels are no longer kept: then the drawing without it has to be
     * [open]ed afresh ([withoutLastStep]).
     */
    fun undo(): Boolean {
        settle()
        if (live.isNotEmpty() || ops.isEmpty()) return true
        if (!tiles.undo()) return false
        repeat(steps.removeLast()) { ops.removeAt(ops.lastIndex) }
        version++
        return true
    }

    fun withoutLastStep(): Drawing = Drawing(painting.paper, ops.dropLast(steps.lastOrNull() ?: 1))

    companion object {
        /** Paints [drawing] onto the empty [painting]. Slow for a full drawing: call off the main thread. */
        fun open(painting: Painting, drawing: Drawing, version: Int = 0): DrawingSession {
            val session = DrawingSession(painting)
            drawing.ops.forEachIndexed { i, op ->
                if (i < drawing.ops.size - STEPS_ON_OPEN) {
                    session.ops += op
                    painting.apply(op)
                } else {
                    session.put(op)
                }
            }
            session.version = version
            return session
        }
    }
}

/** Remembers the pixels a step is about to change, in square tiles, so that undo is instant however full the paper is. */
private class UndoTiles(private val target: Bitmap) {
    private class Step(val tiles: HashMap<Int, Bitmap> = HashMap())

    private val steps = ArrayDeque<Step>()
    private var open: Step? = null
    private var held = 0
    private val canvas = Canvas(target)
    private val replace = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private val columns = (target.width + TILE - 1) / TILE
    private val rows = (target.height + TILE - 1) / TILE

    fun begin() {
        open = Step().also { steps.addLast(it) }
    }

    fun end() {
        open = null
    }

    /** Copies the tiles under [area] (paper units) that this step has not touched before. */
    fun keep(area: RectF) {
        val step = open ?: return
        val l = floor(area.left * PAINT_SCALE / TILE).toInt().coerceAtLeast(0)
        val t = floor(area.top * PAINT_SCALE / TILE).toInt().coerceAtLeast(0)
        val r = floor(area.right * PAINT_SCALE / TILE).toInt().coerceAtMost(columns - 1)
        val b = floor(area.bottom * PAINT_SCALE / TILE).toInt().coerceAtMost(rows - 1)
        for (row in t..b) for (column in l..r) {
            step.tiles.getOrPut(row * columns + column) {
                held++
                val x = column * TILE
                val y = row * TILE
                val w = minOf(TILE, target.width - x)
                val h = minOf(TILE, target.height - y)
                // Drawn, not Bitmap.createBitmap(source, ...): that may hand back the source itself.
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(target, -x.toFloat(), -y.toFloat(), replace) }
            }
        }
        while (held > MAX_TILES && steps.size > 1) held -= steps.removeFirst().tiles.size
    }

    /** Puts the pixels of the newest step back. False when there is none left. */
    fun undo(): Boolean {
        open = null
        val step = steps.removeLastOrNull() ?: return false
        held -= step.tiles.size
        for ((at, tile) in step.tiles) {
            canvas.drawBitmap(tile, (at % columns) * TILE.toFloat(), (at / columns) * TILE.toFloat(), replace)
            tile.recycle()
        }
        return true
    }

    private companion object {
        const val TILE = 128

        /** 64 KB each: about 50 MB, or eight steps that cover the whole paper. */
        const val MAX_TILES = 800
    }
}
