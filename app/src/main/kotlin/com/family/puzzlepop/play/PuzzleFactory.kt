package com.family.puzzlepop.play

import com.family.puzzlepop.data.PuzzleRepository
import com.family.puzzlepop.engine.Box
import com.family.puzzlepop.engine.PuzzleGenerator
import com.family.puzzlepop.engine.PuzzleLayout
import com.family.puzzlepop.engine.PuzzleSpec
import com.family.puzzlepop.engine.game.PuzzleGame
import com.family.puzzlepop.engine.options.PlayOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.sqrt

/** Grown-up mode: the table has the area of a board with a margin of this fraction of its size on every side. */
internal const val TABLE_MARGIN_FRACTION = 0.6f

/** ...and at least this many piece cells on each side, so small puzzles have room to sort pieces. */
internal const val TABLE_MARGIN_CELLS = 3.5f

/** The board never comes closer to the table's edge than this fraction of its size. */
internal const val TABLE_MIN_MARGIN = 0.15f

/** Kid mode: every piece gets this much of its own size to itself, so none hides under another. */
private const val KID_SPACING = 0.95f

/**
 * The play table: the board (0,0)-(W,H) centred on a table of the shape [aspect] (width / height) of the screen
 * area it is shown in, so an upright phone has its loose pieces above and below a wide board. The canvas grows
 * it to hold every piece of a save ([tableToFill]).
 *
 * Kid mode takes the smallest table with a spot of its own for every piece: the biggest board for her.
 */
fun tableFor(layout: PuzzleLayout, kid: Boolean = false, aspect: Float? = null): Box {
    val w = layout.spec.imageWidth.toFloat()
    val h = layout.spec.imageHeight.toFloat()
    val shape = aspect ?: (w / h)
    if (!kid) return tableBox(w, h, layout.cellWidth, layout.cellHeight, shape)
    var area = 1.5f * w * h
    var table = tableOfShape(w, h, area, shape)
    while (area < 12f * w * h && PuzzleGame.scatterRoom(layout, table, KID_SPACING) < layout.pieces.size) {
        area *= 1.03f
        table = tableOfShape(w, h, area, shape)
    }
    return table
}

/** The grown-up [tableFor] as a pure function of the board and cell sizes. */
internal fun tableBox(boardW: Float, boardH: Float, cellW: Float, cellH: Float, aspect: Float): Box {
    val mx = max(TABLE_MARGIN_FRACTION * boardW, TABLE_MARGIN_CELLS * cellW)
    val my = max(TABLE_MARGIN_FRACTION * boardH, TABLE_MARGIN_CELLS * cellH)
    return tableOfShape(boardW, boardH, (boardW + 2 * mx) * (boardH + 2 * my), aspect)
}

/** A table of [area] and [aspect] around the board; bigger if the board would come too close to an edge. */
private fun tableOfShape(boardW: Float, boardH: Float, area: Float, aspect: Float): Box {
    val w = maxOf(sqrt(area * aspect), (1 + 2 * TABLE_MIN_MARGIN) * boardW, (1 + 2 * TABLE_MIN_MARGIN) * boardH * aspect)
    val h = w / aspect
    return Box((boardW - w) / 2, (boardH - h) / 2, (boardW + w) / 2, (boardH + h) / 2)
}

/**
 * The table as the canvas uses it: [base] grown to take in every point of [extra] (loose pieces' centres,
 * as left, top, right, bottom; a save can hold pieces outside a smaller table), then widened or heightened
 * about its centre to the aspect ([areaW] / [areaH]) of the screen area it is fitted into, so a fitted camera
 * shows no screen space that pieces can't be dragged to. It never shrinks [base].
 */
internal fun tableToFill(base: Box, extra: FloatArray?, areaW: Float, areaH: Float): Box {
    var l = base.left
    var t = base.top
    var r = base.right
    var b = base.bottom
    if (extra != null) {
        l = minOf(l, extra[0]); t = minOf(t, extra[1]); r = maxOf(r, extra[2]); b = maxOf(b, extra[3])
    }
    if (areaW > 0f && areaH > 0f) {
        val w = r - l
        val h = b - t
        val aspect = areaW / areaH
        if (w / h < aspect) {
            val grow = (h * aspect - w) / 2
            l -= grow; r += grow
        } else {
            val grow = (w / aspect - h) / 2
            t -= grow; b += grow
        }
    }
    return Box(l, t, r, b)
}

/**
 * Generates [spec]'s pieces, scatters them on the table (or, with [startInTray], puts them all in the tray)
 * and saves the new puzzle. Returns its id. Kid creation passes [kid] and options with no tray and no rotation.
 * [area] is the screen area the table will fill; no piece starts under the box picture there.
 */
suspend fun createPuzzle(
    puzzles: PuzzleRepository,
    photoId: String,
    spec: PuzzleSpec,
    options: PlayOptions,
    kid: Boolean = false,
    area: PlayArea,
): String {
    val state = withContext(Dispatchers.Default) {
        val layout = PuzzleGenerator.generate(spec)
        val table = tableFor(layout, kid, area.aspect)
        val card = if (options.boxPicture) area.underCard(table, spec.imageWidth.toFloat() / spec.imageHeight) else null
        PuzzleGame.newGame(layout, table, spec.seed, options.startInTray, options.rotation, avoid = card).state
    }
    return puzzles.create(photoId, spec, state, options)
}
