package com.family.puzzlepop.engine.draw

import java.io.File
import java.nio.file.Files
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DrawTest {
    private val white = 0xFFFFFFFF.toInt()
    private val ink = 0xFF000000.toInt()

    /** '#' is a line, everything else open. */
    private fun picture(vararg rows: String) = IntArray(rows.size * rows[0].length) { i -> if (rows[i / rows[0].length][i % rows[0].length] == '#') ink else white }

    private fun FillArea.rows() = (0 until mask.size / width).map { y -> (0 until width).joinToString("") { x -> mask[y * width + x].toString() } }

    @Test fun `a fill stays inside its lines and goes round corners`() {
        val p = picture(
            "......",
            ".####.",
            ".#..#.",
            ".#.##.",
            ".###..",
        )
        assertEquals(listOf("000000", "000000", "001100", "001000", "000000"), floodFill(p, 6, 5, 2, 2, 100, 0)!!.rows())
        assertEquals(listOf("111111", "100001", "100001", "100001", "100011"), floodFill(p, 6, 5, 0, 0, 100, 0)!!.rows())
    }

    @Test fun `growing covers the edge of the lines but not the far side`() {
        val p = picture(".......", ".#####.", ".#...#.", ".#...#.", ".#####.", ".......")
        val a = floodFill(p, 7, 6, 3, 2, 100, 1)!!
        assertEquals(listOf("0000000", "0111110", "0111110", "0111110", "0111110", "0000000"), a.rows())
        assertEquals(listOf(1, 1, 6, 5), listOf(a.left, a.top, a.right, a.bottom))
    }

    @Test fun `a fill outside the paper does nothing`() = assertNull(floodFill(picture("..", ".."), 2, 2, 2, 0, 100, 1))

    @Test fun `a drawing comes back as it was saved`() {
        val dir = Files.createTempDirectory("draw").toFile()
        try {
            val store = DrawingStore(File(dir, "drawings"))
            val points = floatArrayOf(1.5f, 2f, 300.1f, 40.7f)
            val d = Drawing(
                Paper(PaperKind.PAGE, ColouringPage.SEA),
                listOf(StrokeOp(Brush.SPARKLE, Ink.PINK, 1, 42, points), StampOp(StampShape.CAT, 10f, 20f, 2, 0.2f), FillOp(5f, 6f, Ink.TEAL)),
            )
            store.write("a", d)
            val back = store.read("a")!!
            assertEquals(d.paper, back.paper)
            assertArrayEquals(points, (back.ops[0] as StrokeOp).points)
            assertEquals(d.ops.drop(1), back.ops.drop(1))
            assertEquals(setOf("a"), store.ids())
            File(dir, "drawings/a.json").writeText("{ broken")
            assertNull(store.read("a"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
