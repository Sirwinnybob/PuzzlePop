package com.family.puzzlepop.engine.draw

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The longest side of every paper, in paper units. All sizes and points of a drawing are in these units. */
const val PAPER_LONG_SIDE = 1000

/** The shorter side of plain paper and colouring pages (4:3). */
const val PAPER_SHORT_SIDE = 750

/**
 * A drawing as what was done, in order, on a [paper]. The picture is always made from this, so undo, carrying on
 * later and the "watch it being drawn" show all come from the same list.
 */
@Serializable
data class Drawing(val paper: Paper, val ops: List<DrawOp> = emptyList(), val version: Int = 1)

@Serializable
enum class PaperKind { WHITE, NIGHT, PAGE, PHOTO }

/** What is drawn on. [page]: which colouring page. A [PaperKind.PHOTO]'s picture is kept beside the drawing. */
@Serializable
data class Paper(
    val kind: PaperKind,
    val page: ColouringPage? = null,
    val width: Int = PAPER_LONG_SIDE,
    val height: Int = PAPER_SHORT_SIDE,
)

@Serializable
enum class ColouringPage { GARDEN, SEA, STREET, SPACE }

@Serializable
enum class Ink { CORAL, ORANGE, SUN, LEAF, TEAL, SKY, INDIGO, GRAPE, PINK, BROWN, BLACK, WHITE }

@Serializable
enum class StampShape { STAR, HEART, SUN, MOON, FLOWER, BUTTERFLY, CAT, FISH, CAR, ROCKET, HOUSE, PUZZLE }

/** The brushes, with their line widths (small, medium, big) in paper units. */
@Serializable
enum class Brush(private vararg val widths: Float) {
    CRAYON(12f, 22f, 38f),
    PAINT(20f, 38f, 66f),
    RAINBOW(18f, 34f, 58f),
    SPARKLE(22f, 38f, 62f),
    ERASER(34f, 60f, 100f),
    ;

    fun width(size: Int): Float = widths[size.coerceIn(widths.indices)]
}

/** One step of a drawing. */
@Serializable
sealed interface DrawOp

/** A line through [points] (x, y, x, y, ...). [seed] scatters the sparkles and grain the same way every time. */
@Serializable
@SerialName("stroke")
class StrokeOp(val brush: Brush, val ink: Ink, val size: Int, val seed: Int, val points: FloatArray) : DrawOp

@Serializable
@SerialName("stamp")
data class StampOp(val shape: StampShape, val x: Float, val y: Float, val size: Int, val turn: Float) : DrawOp {
    val width: Float get() = WIDTHS[size.coerceIn(WIDTHS.indices)]

    private companion object {
        val WIDTHS = floatArrayOf(90f, 140f, 210f)
    }
}

@Serializable
@SerialName("fill")
data class FillOp(val x: Float, val y: Float, val ink: Ink) : DrawOp

/** The points of a line while it is being drawn, rounded to a tenth so that the saved file draws the same line. */
class PointList {
    private var data = FloatArray(128)
    var count = 0
        private set

    fun add(x: Float, y: Float) {
        if (count * 2 + 2 > data.size) data = data.copyOf(data.size * 2)
        data[count * 2] = x
        data[count * 2 + 1] = y
        count++
    }

    val lastX: Float get() = data[count * 2 - 2]
    val lastY: Float get() = data[count * 2 - 1]

    fun toArray(): FloatArray = data.copyOf(count * 2)

    companion object {
        fun round(v: Float): Float = Math.round(v * 10f) / 10f
    }
}

/** How long [this] takes in the replay, compared with other steps: lines by their length, the rest a fixed beat. */
fun DrawOp.replayWeight(): Int = if (this is StrokeOp) points.size / 2 else REPLAY_BEAT

private const val REPLAY_BEAT = 16
