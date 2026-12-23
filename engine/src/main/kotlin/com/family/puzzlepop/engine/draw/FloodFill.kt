package com.family.puzzlepop.engine.draw

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The pixels a fill covers: [mask] (0 or 1) of the whole [width] wide picture, and the bounds of the ones in it (right and bottom exclusive). */
class FillArea(val mask: ByteArray, val width: Int, val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * The area around ([x], [y]) in [pixels] (ARGB) whose colours are within [tolerance] (sum over red, green and blue)
 * of the one there, grown by [grow] pixels on every side so that it also runs under the soft edge of the lines around it.
 * Null when the point is outside the picture.
 */
fun floodFill(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, tolerance: Int, grow: Int): FillArea? {
    if (x !in 0 until width || y !in 0 until height) return null
    val target = pixels[y * width + x]
    val tr = target shr 16 and 0xFF
    val tg = target shr 8 and 0xFF
    val tb = target and 0xFF
    val mask = ByteArray(width * height)

    fun open(i: Int): Boolean {
        if (mask[i] != 0.toByte()) return false
        val p = pixels[i]
        return abs((p shr 16 and 0xFF) - tr) + abs((p shr 8 and 0xFF) - tg) + abs((p and 0xFF) - tb) <= tolerance
    }

    var left = x
    var right = x
    var top = y
    var bottom = y
    var stack = IntArray(1024)
    var depth = 0
    stack[depth++] = y * width + x
    while (depth > 0) {
        val i = stack[--depth]
        if (!open(i)) continue
        val row = i / width
        val rowStart = row * width
        var l = i
        while (l > rowStart && open(l - 1)) l--
        var r = i
        while (r < rowStart + width - 1 && open(r + 1)) r++
        mask.fill(1, l, r + 1)
        left = min(left, l - rowStart)
        right = max(right, r - rowStart)
        top = min(top, row)
        bottom = max(bottom, row)
        // One new start for every open run in the rows above and below.
        for (next in intArrayOf(-width, width)) {
            if (row + next / width !in 0 until height) continue
            var inRun = false
            for (j in l..r) {
                val o = open(j + next)
                if (o && !inRun) {
                    if (depth == stack.size) stack = stack.copyOf(depth * 2)
                    stack[depth++] = j + next
                }
                inRun = o
            }
        }
    }
    return grown(FillArea(mask, width, left, top, right + 1, bottom + 1), height, grow)
}

/** [a] with every pixel spread by [by]: first along the rows, then down the columns. */
private fun grown(a: FillArea, height: Int, by: Int): FillArea {
    if (by <= 0) return a
    val w = a.width
    val l = max(0, a.left - by)
    val r = min(w, a.right + by)
    val t = max(0, a.top - by)
    val b = min(height, a.bottom + by)
    val across = ByteArray(a.mask.size)
    for (y in a.top until a.bottom) {
        var until = -1 // filled up to here
        for (x in a.left until a.right) {
            if (a.mask[y * w + x] == 0.toByte()) continue
            val from = max(max(l, x - by), until + 1)
            until = min(r - 1, x + by)
            if (from <= until) across.fill(1, y * w + from, y * w + until + 1)
        }
    }
    val out = ByteArray(a.mask.size)
    for (y in a.top until a.bottom) for (dy in -by..by) {
        val to = y + dy
        if (to !in t until b) continue
        for (x in l until r) if (across[y * w + x] != 0.toByte()) out[to * w + x] = 1
    }
    return FillArea(out, w, l, t, r, b)
}
