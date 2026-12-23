package com.family.puzzlepop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.colorResource
import com.family.puzzlepop.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Who is drawn: the purple puzzle piece, or kid mode's star. They move alike. */
enum class MascotBody { PIECE, STAR }

/**
 * How the mascot stands and looks at one moment. Everything at 0 is the still icon. Angles are degrees,
 * clockwise; the rest runs 0..1 unless noted.
 */
class MascotPose {
    /** Jump height, in mascot heights. */
    var lift = 0f

    /** Leaning, around the feet. */
    var sway = 0f

    /** Turning, around the middle. */
    var turn = 0f

    /** Squashed flat (above 0) or stretched tall (below 0). */
    var squash = 0f

    /** The top tab, bending like jelly. */
    var head = 0f

    /** The right-hand tab, which waves; below 0 is up. */
    var hand = 0f
    var blink = 0f

    /** Where the eyes look: -1..1, right and down are above 0. */
    var lookX = 0f
    var lookY = 0f

    /** Above a half, the eyes are happy arches. */
    var joy = 0f

    /** The smile opens into a laugh. */
    var laugh = 0f

    /** From a calm smile, over round eyes and a little "o", to huge eyes, raised brows, a big "O" and a sweat drop. */
    var shock = 0f

    /** Mind blown: the top bursts into a puff of colour with sparks. May overshoot 1. Only the puzzle piece. */
    var blast = 0f

    fun reset() {
        lift = 0f
        sway = 0f
        turn = 0f
        squash = 0f
        head = 0f
        hand = 0f
        blink = 0f
        lookX = 0f
        lookY = 0f
        joy = 0f
        laugh = 0f
        shock = 0f
        blast = 0f
    }
}

/** The icon palette (res/values/icon_colors.xml) as Compose colours, for the mascot drawn live. */
internal class MascotColors(
    val fill: Color,
    val edge: Color,
    val ink: Color,
    val blush: Color,
    val coral: Color,
    val sun: Color,
    val sky: Color,
    val skyDark: Color,
    val leaf: Color,
    val grape: Color,
    val grapeLight: Color,
)

/** Where a body keeps its face, in the 24-unit viewport of the icons. [k] scales what the surprise adds. */
private class FaceSpec(
    val cx: Float,
    val eyeDx: Float,
    val eyeY: Float,
    val eyeR: Float,
    val mouthY: Float,
    val mouthHalf: Float,
    val mouthDrop: Float,
    val line: Float,
    val blushDx: Float,
    val blushY: Float,
    val blushW: Float,
    val blushH: Float,
    val k: Float,
)

private val PIECE_FACE = FaceSpec(11.2f, 2.4f, 12.7f, 1.1f, 14.7f, 1.8f, 2.5f, 1.2f, 3.6f, 15.2f, 1.15f, 1.15f, 1f)
private val STAR_FACE = FaceSpec(12f, 1.8f, 11.5f, 1.05f, 13.6f, 1.5f, 2f, 1.1f, 3.2f, 13.3f, 0.95f, 0.7f, 0.72f)

/** The star's corners, tips first and every other one. */
private val STAR_POINTS = floatArrayOf(
    12f, 2.4f, 14.7f, 8.3f, 21.5f, 8.9f, 16.4f, 13.4f, 17.9f, 20.1f, 12f, 16.6f, 6.1f, 20.1f, 7.6f, 13.4f, 2.5f, 8.9f, 9.3f, 8.3f,
)

internal const val MASCOT_UNITS = 24f
private const val TAB_CURVES = 4

internal fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun radians(degrees: Float) = degrees * (Math.PI.toFloat() / 180f)

/** An arc from one corner of a tab's neck to the other as [TAB_CURVES] cubics: three points each, x then y. */
private fun tabCurves(x0: Float, y0: Float, x1: Float, y1: Float, r: Float): FloatArray {
    val half = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)) / 2
    val away = sqrt(r * r - half * half) // the circle's centre lies this far out from the neck
    val dx = (x1 - x0) / (2 * half)
    val dy = (y1 - y0) / (2 * half)
    val cx = (x0 + x1) / 2 + dy * away
    val cy = (y0 + y1) / 2 - dx * away
    val start = atan2(y0 - cy, x0 - cx)
    val step = (2 * Math.PI.toFloat() - 2 * atan2(half, away)) / TAB_CURVES
    val c = 4f / 3f * tan(step / 4) * r
    val out = FloatArray(TAB_CURVES * 6)
    for (i in 0 until TAB_CURVES) {
        val a = start + i * step
        val b = a + step
        out[i * 6] = cx + r * cos(a) - c * sin(a)
        out[i * 6 + 1] = cy + r * sin(a) + c * cos(a)
        out[i * 6 + 2] = cx + r * cos(b) + c * sin(b)
        out[i * 6 + 3] = cy + r * sin(b) - c * cos(b)
        out[i * 6 + 4] = cx + r * cos(b)
        out[i * 6 + 5] = cy + r * sin(b)
    }
    return out
}

/**
 * Draws the mascot in a [MascotPose], filling this DrawScope's width like the 24-unit icon does (ic_puzzle_piece,
 * ic_kid_mode): in the resting pose the two look the same. Keeps its paths, so a frame allocates next to nothing.
 */
internal class MascotArt(private val who: MascotBody, private val c: MascotColors) {
    private val face = if (who == MascotBody.PIECE) PIECE_FACE else STAR_FACE
    private val outline = Path()
    private val shade = Path().apply { fillType = PathFillType.EvenOdd }
    private val shine = Path().apply {
        if (who == MascotBody.PIECE) {
            moveTo(13.2f, 9.2f)
            quadraticTo(14.4f, 9.2f, 15f, 10.2f)
        } else {
            moveTo(11.5f, 5.6f)
            lineTo(10.6f, 7.6f)
        }
    }
    private val line = Path()
    private val drop = Path()
    private val headTab = tabCurves(8.7f, 6.4f, 12.1f, 6.4f, 2.4f)
    private val handTab = tabCurves(17.8f, 12.26f, 17.8f, 15.66f, 2.4f)
    private val sparkColors = arrayOf(c.coral, c.sun, c.sky, c.leaf, c.grape, c.sun, c.coral)
    private var builtHead = Float.NaN
    private var builtHand = Float.NaN

    private val edge = Stroke(if (who == MascotBody.PIECE) 1.9f else 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val shineLine = Stroke(if (who == MascotBody.PIECE) 1.4f else 1.1f, cap = StrokeCap.Round)
    private val faceLine = Stroke(face.line, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val eyeRing = Stroke(0.55f * face.k)
    private val dropLine = Stroke(0.45f * face.k)

    /** [sticker] is the width, in icon units, of a white rim around the body (0: none). */
    fun DrawScope.draw(p: MascotPose, sticker: Float = 0f) {
        build(p.head, p.hand)
        withTransform({
            scale(size.width / MASCOT_UNITS, size.width / MASCOT_UNITS, Offset.Zero)
            stand(p, MASCOT_UNITS, who)
        }) {
            if (sticker > 0f) {
                drawPath(outline, Color.White)
                drawPath(outline, Color.White, style = Stroke(edge.width + 2 * sticker, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(outline, c.fill)
            clipPath(outline) { drawPath(shade, c.edge, alpha = 0.38f) }
            drawPath(outline, c.edge, style = edge)
            drawPath(shine, Color.White, alpha = 0.85f, style = shineLine)
            drawFace(p)
            if (who == MascotBody.PIECE && p.blast > 0.01f) drawBlast(p.blast)
        }
    }

    private fun build(head: Float, hand: Float) {
        if (head == builtHead && hand == builtHand) return
        builtHead = head
        builtHand = hand
        outline.reset()
        // The piece's round tabs need to bend further than the star's long points to show as much.
        if (who == MascotBody.PIECE) buildPiece(1.3f * head, 1.5f * hand) else buildStar(head, hand)
        shade.reset()
        shade.fillType = PathFillType.EvenOdd // reset() clears it
        shade.addRect(Rect(-24f, -24f, 48f, 48f))
        shade.addPath(outline, Offset(-0.7f, -1.5f))
    }

    private fun buildPiece(head: Float, hand: Float) = with(outline) {
        moveTo(6.4f, 6.4f)
        lineTo(8.7f, 6.4f)
        tab(headTab, 10.4f, 6.4f, 0f, -1f, head)
        lineTo(14.4f, 6.4f)
        arcTo(Rect(11f, 6.4f, 17.8f, 13.2f), 270f, 90f, false)
        lineTo(17.8f, 12.26f)
        tab(handTab, 17.8f, 13.96f, 1f, 0f, hand)
        lineTo(17.8f, 17.8f)
        arcTo(Rect(11f, 14.4f, 17.8f, 21.2f), 0f, 90f, false)
        lineTo(6.4f, 21.2f)
        arcTo(Rect(3f, 14.4f, 9.8f, 21.2f), 90f, 90f, false)
        lineTo(3f, 12.42f)
        // The dent on the left: a 2.1 circle about (4.47, 10.92).
        arcTo(Rect(2.37f, 8.82f, 6.57f, 13.02f), 134.4f, -268.8f, false)
        lineTo(3f, 9.8f)
        arcTo(Rect(3f, 6.4f, 9.8f, 13.2f), 180f, 90f, false)
        close()
    }

    /** Adds a tab, bent by [degrees]: the further a point is out from the neck, the more it turns about it. */
    private fun Path.tab(curves: FloatArray, neckX: Float, neckY: Float, outX: Float, outY: Float, degrees: Float) {
        val last = curves.size - 2
        fun bend(i: Int): Offset {
            val dx = curves[i] - neckX
            val dy = curves[i + 1] - neckY
            val a = if (i == last) 0f else radians(degrees) * smooth(0f, 2.6f, dx * outX + dy * outY)
            return Offset(neckX + dx * cos(a) - dy * sin(a), neckY + dx * sin(a) + dy * cos(a))
        }
        for (i in 0 until TAB_CURVES) {
            val a = bend(i * 6)
            val b = bend(i * 6 + 2)
            val end = bend(i * 6 + 4)
            cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
        }
    }

    /** The star's top point nods and its right point waves. */
    private fun buildStar(head: Float, hand: Float) {
        for (i in 0 until STAR_POINTS.size / 2) {
            var x = STAR_POINTS[i * 2]
            var y = STAR_POINTS[i * 2 + 1]
            val a = radians(if (i == 0) head else if (i == 2) hand else 0f)
            if (a != 0f) {
                val cx = if (i == 0) 12f else 15.5f
                val cy = if (i == 0) 8.3f else 10.8f
                val dx = x - cx
                val dy = y - cy
                x = cx + dx * cos(a) - dy * sin(a)
                y = cy + dx * sin(a) + dy * cos(a)
            }
            if (i == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
        }
        outline.close()
    }

    private fun DrawScope.drawFace(p: MascotPose) {
        val f = face
        val k = f.k
        val s = p.shock.coerceIn(0f, 1f)
        val wide = smooth(0.12f, 0.9f, s)
        val lookX = p.lookX.coerceIn(-1f, 1f)
        val lookY = p.lookY.coerceIn(-1f, 1f)
        // The whole face shifts a little with the eyes, which turns the head without a third dimension.
        val cx = f.cx + 0.45f * k * lookX
        val dy = 0.3f * k * lookY

        // Blush fades a little as the shock grows.
        val blushAlpha = 0.8f * (1f - 0.6f * smooth(0.4f, 1f, s))
        for (side in SIDES) {
            val x = cx + side * (f.blushDx + 0.3f * k * wide)
            drawOval(c.blush, Offset(x - f.blushW, f.blushY + dy - f.blushH), Size(2 * f.blushW, 2 * f.blushH), alpha = blushAlpha)
        }

        // Eyes: dots that grow whites and drift apart and up.
        val eyeY = f.eyeY - 0.7f * k * wide + dy
        val eyeDx = f.eyeDx + 0.5f * k * wide
        val whites = 2f * k * smooth(0.05f, 0.75f, s)
        val pupil = f.eyeR * (1f - 0.05f * s) * (1f - 0.45f * p.blast.coerceIn(0f, 1f))
        val open = 1f - p.blink.coerceIn(0f, 1f)
        for (side in SIDES) {
            val ex = cx + side * eyeDx
            when {
                p.joy > 0.5f -> eyeLine(ex, eyeY + 0.5f * f.eyeR, -1.9f * f.eyeR)
                open < 0.18f -> eyeLine(ex, eyeY, 0.9f * f.eyeR)
                else -> {
                    if (whites > 0.1f) {
                        val h = whites * open
                        drawOval(Color.White, Offset(ex - whites, eyeY - h), Size(2 * whites, 2 * h))
                        drawOval(c.ink, Offset(ex - whites, eyeY - h), Size(2 * whites, 2 * h), style = eyeRing)
                    }
                    val roam = max(0.35f * k, whites - pupil)
                    val px = ex + lookX * roam
                    val py = eyeY + lookY * roam * open
                    drawOval(c.ink, Offset(px - pupil, py - pupil * open), Size(2 * pupil, 2 * pupil * open))
                    val glint = 0.36f * f.eyeR
                    drawCircle(Color.White, glint * open, Offset(px + 0.36f * f.eyeR, py - 0.4f * f.eyeR * open))
                }
            }
        }

        // Brows shoot up near the top.
        val brows = smooth(0.55f, 0.85f, s)
        if (brows > 0f) {
            val by = eyeY - whites - (1f + 0.6f * brows) * k
            for (side in SIDES) {
                val ex = cx + side * eyeDx
                drawLine(c.ink, Offset(ex - side * 1.2f * k, by - 0.2f * k), Offset(ex + side * 1.5f * k, by + 0.5f * k), k, StrokeCap.Round, alpha = brows)
            }
        }

        // Mouth: a smile that opens into a laugh, or fades out as an "o" opens and grows into a big "O".
        val smiling = 1f - smooth(0.08f, 0.28f, s)
        val my = f.mouthY + dy
        if (smiling > 0f) {
            val laugh = p.laugh.coerceIn(0f, 1f)
            val low = f.mouthDrop * (1f + 0.9f * laugh)
            line.reset()
            line.moveTo(cx - f.mouthHalf, my)
            line.quadraticTo(cx, my + low, cx + f.mouthHalf, my)
            if (laugh > 0.05f) {
                line.close()
                drawPath(line, c.ink, alpha = smiling)
                val w = f.mouthHalf * 0.95f * laugh
                val h = f.mouthDrop * 0.36f * laugh
                drawPath(line, c.ink, alpha = smiling, style = faceLine)
                drawOval(c.blush, Offset(cx - w / 2, my + low / 2 - h * 0.75f), Size(w, h), alpha = smiling)
            } else {
                drawPath(line, c.ink, alpha = smiling, style = faceLine)
            }
        }
        val round = smooth(0.15f, 0.35f, s)
        if (round > 0f) {
            val mw = mix(1.3f, 3.0f, wide) * round * k
            val mh = mix(1.6f, 3.8f, wide) * round * k
            val oy = my + (1.5f + 0.3f * wide) * k
            drawOval(c.ink, Offset(cx - mw / 2, oy - mh / 2), Size(mw, mh))
            if (wide > 0.4f) {
                val tw = mw * 0.55f
                val th = mh * 0.3f
                drawOval(c.blush, Offset(cx - tw / 2, oy + mh / 2 - th - 0.25f * k), Size(tw, th), alpha = smooth(0.4f, 0.8f, wide))
            }
        }

        // A sweat drop at the very top of the range.
        val sweat = smooth(0.62f, 0.8f, s) * (1f - smooth(0f, 0.6f, p.blast))
        if (sweat > 0f) {
            val x = cx + 5.8f * k
            val y = eyeY - 4.7f * k
            drop.reset()
            drop.moveTo(x, y)
            drop.quadraticTo(x + 1.5f * k, y + 2f * k, x + 1.1f * k, y + 2.9f * k)
            drop.quadraticTo(x, y + 4.5f * k, x - 1.1f * k, y + 2.9f * k)
            drop.quadraticTo(x - 1.5f * k, y + 2f * k, x, y)
            drop.close()
            drawPath(drop, c.sky, alpha = sweat)
            drawPath(drop, c.skyDark, alpha = sweat, style = dropLine)
        }
    }

    /** A shut eye: [bend] below 0 arches up (happy), above 0 hangs down (blinking, asleep). */
    private fun DrawScope.eyeLine(x: Float, y: Float, bend: Float) {
        val half = (if (who == MascotBody.PIECE) 1.15f else 0.8f) * face.eyeR
        line.reset()
        line.moveTo(x - half, y)
        line.quadraticTo(x, y + bend, x + half, y)
        drawPath(line, c.ink, style = faceLine)
    }

    /** Mind blown: sparks fanning up out of the head, then a puff cloud where the top tab was. */
    private fun DrawScope.drawBlast(blast: Float) {
        val cx = 10.4f
        val cy = 3.2f
        for (i in 0..6) {
            val a = radians(-160f + i * (140f / 6))
            val r0 = 5.2f * blast
            val r1 = 8.6f * blast
            drawLine(
                sparkColors[i],
                Offset(cx + cos(a) * r0, cy + sin(a) * r0),
                Offset(cx + cos(a) * r1, cy + sin(a) * r1),
                1.3f,
                StrokeCap.Round,
            )
        }
        fun puff(dx: Float, dy: Float, r: Float, color: Color) = drawCircle(color, r * blast, Offset(cx + dx * blast, cy + dy * blast))
        // A white rim first, so the puffs read as one soft cloud.
        puff(-3.4f, 1.6f, 2.9f, Color.White)
        puff(3.4f, 1.6f, 2.9f, Color.White)
        puff(-1.8f, -1.3f, 3.1f, Color.White)
        puff(1.9f, -1.1f, 3.0f, Color.White)
        puff(-3.4f, 1.6f, 2.3f, c.coral)
        puff(3.4f, 1.6f, 2.3f, c.sky)
        puff(-1.8f, -1.3f, 2.5f, c.sun)
        puff(1.9f, -1.1f, 2.4f, c.leaf)
        puff(0f, 1.2f, 2.8f, c.grapeLight)
        // Little shine dots so the cloud reads as soft puffs.
        drawCircle(Color.White, 0.6f * blast, Offset(cx - 2.4f * blast, cy - 2.2f * blast), alpha = 0.85f)
        drawCircle(Color.White, 0.5f * blast, Offset(cx + 0.9f * blast, cy + 0.3f * blast), alpha = 0.85f)
    }

    private companion object {
        val SIDES = floatArrayOf(-1f, 1f)
    }
}

/** Applies the pose's jump, lean, squash and turn to a drawing [size] big: also used for the flat grown-up icon. */
internal fun DrawTransform.stand(p: MascotPose, size: Float, who: MascotBody) {
    val u = size / MASCOT_UNITS
    val middle = Offset((if (who == MascotBody.PIECE) 11.2f else 12f) * u, (if (who == MascotBody.PIECE) 13f else 12f) * u)
    val feet = Offset(middle.x, (if (who == MascotBody.PIECE) 21.9f else 20.6f) * u)
    translate(0f, -p.lift * size)
    rotate(p.sway, feet)
    scale(1f + 0.18f * p.squash, 1f - 0.22f * p.squash, feet)
    rotate(p.turn, middle)
}

@Composable
internal fun rememberMascotArt(who: MascotBody): MascotArt {
    val star = who == MascotBody.STAR
    val colors = MascotColors(
        fill = colorResource(if (star) R.color.icon_sun else R.color.icon_grape),
        edge = colorResource(if (star) R.color.icon_sun_dark else R.color.icon_grape_dark),
        ink = colorResource(R.color.icon_ink),
        blush = colorResource(R.color.icon_blush),
        coral = colorResource(R.color.icon_coral),
        sun = colorResource(R.color.icon_sun),
        sky = colorResource(R.color.icon_sky),
        skyDark = colorResource(R.color.icon_sky_dark),
        leaf = colorResource(R.color.icon_leaf),
        grape = colorResource(R.color.icon_grape),
        grapeLight = colorResource(R.color.icon_grape_light),
    )
    // The outline and ink shades are the ones that change with dark mode.
    return remember(who, colors.edge, colors.ink, colors.skyDark) { MascotArt(who, colors) }
}
