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
    val out = if (grow > 0) ByteArray(width * height) else mask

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
        // Grown run by run, straight into the result: cheaper than going over the whole picture again afterwards.
        if (grow > 0) for (to in max(0, row - grow)..min(height - 1, row + grow)) {
            out.fill(1, to * width + max(0, l - rowStart - grow), to * width + min(width, r - rowStart + 1 + grow))
        }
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
    return FillArea(out, width, max(0, left - grow), max(0, top - grow), min(width, right + 1 + grow), min(height, bottom + 1 + grow))
}
