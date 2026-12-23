package com.family.puzzlepop.store

import com.family.puzzlepop.engine.draw.Brush
import com.family.puzzlepop.engine.draw.ColouringPage
import com.family.puzzlepop.engine.draw.DrawOp
import com.family.puzzlepop.engine.draw.Drawing
import com.family.puzzlepop.engine.draw.FillOp
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.Paper
import com.family.puzzlepop.engine.draw.PaperKind
import com.family.puzzlepop.engine.draw.PointList
import com.family.puzzlepop.engine.draw.StampOp
import com.family.puzzlepop.engine.draw.StampShape
import com.family.puzzlepop.engine.draw.StrokeOp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The drawing the draw screens are shown with. */
internal const val STORE_DRAWING = "drawing-sample-rainbow"

/** A slightly shaky line through [n] steps of [at] (0 to 1), as a small hand would draw it. */
private fun line(brush: Brush, ink: Ink, size: Int, n: Int, seed: Int = 7, at: (Float) -> Pair<Float, Float>): StrokeOp {
    val p = PointList()
    for (i in 0..n) {
        val (x, y) = at(i / n.toFloat())
        p.add(x + sin(i * 1.7f) * 2.4f, y + cos(i * 1.3f) * 2.4f)
    }
    return StrokeOp(brush, ink, size, seed, p.toArray())
}

private fun stamp(shape: StampShape, x: Int, y: Int, size: Int, turn: Float) = StampOp(shape, x.toFloat(), y.toFloat(), size, turn)

private fun fill(x: Int, y: Int, ink: Ink) = FillOp(x.toFloat(), y.toFloat(), ink)

private fun rainbow(): List<DrawOp> = buildList {
    add(line(Brush.CRAYON, Ink.SKY, 2, 150) { t -> 30 + t * 940 to 70 + 52 * sin(t * 46) })
    listOf(Ink.CORAL, Ink.ORANGE, Ink.SUN, Ink.LEAF, Ink.SKY, Ink.GRAPE).forEachIndexed { i, ink ->
        add(line(Brush.PAINT, ink, 1, 46) { t -> 560 + (360 - i * 34) * cos(PI.toFloat() * (1 + t)) to 640 + (420 - i * 36) * sin(PI.toFloat() * (1 + t)) })
    }
    add(line(Brush.PAINT, Ink.LEAF, 2, 50) { t -> -10 + t * 1020 to 655 + 16 * sin(t * 9) })
    add(line(Brush.PAINT, Ink.LEAF, 2, 50) { t -> 1010 - t * 1020 to 712 + 8 * sin(t * 9) })
    add(line(Brush.CRAYON, Ink.TEAL, 1, 230) { t -> 20 + t * 960 to 690 + 34 * sin(t * 90) })
    add(stamp(StampShape.SUN, 112, 130, 2, -0.1f))
    add(stamp(StampShape.HOUSE, 560, 560, 2, 0.02f))
    add(stamp(StampShape.FLOWER, 175, 600, 1, -0.1f))
    add(stamp(StampShape.FLOWER, 290, 625, 0, 0.12f))
    add(stamp(StampShape.FLOWER, 870, 600, 1, 0.1f))
    add(stamp(StampShape.CAT, 735, 625, 1, -0.08f))
    add(line(Brush.SPARKLE, Ink.PINK, 1, 60, seed = 21) { t -> 330 + t * 430 to 300 - 150 * sin(t * 3.1f) - 28 * sin(t * 19) })
    add(stamp(StampShape.BUTTERFLY, 790, 250, 1, 0.3f))
    add(stamp(StampShape.HEART, 400, 600, 0, -0.2f))
}

private fun night(): List<DrawOp> = listOf(
    line(Brush.RAINBOW, Ink.SKY, 1, 170) { t -> 120 + t * 430 + 70 * cos(t * 25) to 640 - t * 330 + 70 * sin(t * 25) },
    stamp(StampShape.ROCKET, 640, 240, 2, 0.55f),
    stamp(StampShape.MOON, 860, 150, 1, 0f),
    line(Brush.SPARKLE, Ink.SUN, 2, 60, seed = 4) { t -> 60 + t * 880 to 690 + 20 * sin(t * 12) },
    line(Brush.PAINT, Ink.TEAL, 0, 40) { t -> 180 + 90 * cos(t * 6.4f) to 190 + 34 * sin(t * 6.4f) },
    line(Brush.PAINT, Ink.PINK, 1, 30) { t -> 180 + 44 * cos(t * 6.4f) to 190 + 44 * sin(t * 6.4f) },
    stamp(StampShape.STAR, 430, 120, 0, 0.2f),
    stamp(StampShape.STAR, 880, 480, 0, -0.2f),
)

private fun sea(): List<DrawOp> = listOf(
    fill(500, 60, Ink.SKY), fill(560, 710, Ink.SUN),
    fill(330, 420, Ink.ORANGE), fill(490, 400, Ink.WHITE), fill(620, 400, Ink.ORANGE), fill(770, 360, Ink.CORAL), fill(500, 170, Ink.CORAL), fill(400, 420, Ink.CORAL),
    fill(170, 130, Ink.PINK), fill(820, 120, Ink.GRAPE), fill(75, 500, Ink.LEAF), fill(915, 500, Ink.TEAL), fill(610, 620, Ink.PINK),
)

/** The first is the oldest. */
internal val SAMPLE_DRAWINGS: List<Pair<String, Drawing>> = listOf(
    "drawing-sample-night" to Drawing(Paper(PaperKind.NIGHT), night()),
    "drawing-sample-sea" to Drawing(Paper(PaperKind.PAGE, ColouringPage.SEA), sea()),
    STORE_DRAWING to Drawing(Paper(PaperKind.WHITE), rainbow()),
)
