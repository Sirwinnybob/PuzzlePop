package com.family.puzzlepop.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.ui.iconPainter

/** A [tool]'s picture; the crayon, the brush and the bucket are in the colour they draw in. */
@Composable
internal fun ToolIcon(tool: DrawTool, ink: Ink, size: Dp, modifier: Modifier = Modifier) {
    when (tool) {
        DrawTool.CRAYON -> InkIcon(CRAYON, ink, modifier.size(size))
        DrawTool.PAINT -> InkIcon(BRUSH, ink, modifier.size(size))
        DrawTool.FILL -> InkIcon(BUCKET, ink, modifier.size(size))
        else -> {
            val icon = when (tool) {
                DrawTool.RAINBOW -> R.drawable.ic_sort_color
                DrawTool.SPARKLE -> R.drawable.ic_wand
                DrawTool.STAMPS -> R.drawable.ic_stamp
                else -> R.drawable.ic_eraser
            }
            Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = modifier.size(size))
        }
    }
}

/** A shape on the icons' 24 x 24 grid: filled in [ink]'s colour (null: the chosen one), or only a line when [open]. */
private class Part(path: String, val ink: Ink?, val edge: Float, val light: Boolean = false, val open: Boolean = false) {
    val path: Path = PathParser().parsePathString(path).toPath()
}

private class InkPicture(val turn: Float, val parts: List<Part>)

// Drawn like res/drawable/ic_*.xml: a fill, a darker shade along the lower right, and a dark edge.
private val CRAYON by lazy {
    InkPicture(
        35f,
        listOf(
            Part("M8.2,9L10.7,2.8Q12,1.2 13.3,2.8L15.8,9Z", null, 1.6f),
            Part("M7.6,8.6H16.4V21Q16.4,22.4 15,22.4H9Q7.6,22.4 7.6,21Z", null, 1.8f),
            Part("M8.6,11.8H15.4M8.6,19H15.4", null, 1.3f, open = true),
        ),
    )
}
private val BRUSH by lazy {
    InkPicture(
        35f,
        listOf(
            Part("M10.5,11H13.5L13.1,21.6Q12,23.2 10.9,21.6Z", Ink.SUN, 1.5f),
            Part("M9.2,8.4H14.8V11.8H9.2Z", Ink.SKY, 1.5f, light = true),
            Part("M9,8.8Q7.6,4.8 12,.9Q16.4,4.8 15,8.8Z", null, 1.7f),
        ),
    )
}
private val BUCKET by lazy {
    InkPicture(
        0f,
        listOf(
            Part("M4.8,8Q4.8,1.8 12,1.8Q19.2,1.8 19.2,8", Ink.BLACK, 1.4f, open = true),
            Part("M4.8,8H19.2L17.8,20Q17.5,22 15.8,22H8.2Q6.5,22 6.2,20Z", Ink.SKY, 1.8f, light = true),
            Part("M4,8.2Q4,5.6 12,5.6Q20,5.6 20,8.2Q20,10 17.8,10.4V14.4a1.5,1.5 0 0 1 -3,0V11.2Q12.6,11.4 11,11.2V13a1.3,1.3 0 0 1 -2.6,0V10.9Q4,10.4 4,8.2Z", null, 1.6f),
        ),
    )
}

@Composable
private fun InkIcon(picture: InkPicture, ink: Ink, modifier: Modifier) = Canvas(modifier) {
    scale(size.minDimension / 24f, Offset.Zero) {
        rotate(picture.turn, Offset(12f, 12f)) { for (part in picture.parts) draw(part, (part.ink ?: ink).look) }
    }
}

private fun DrawScope.draw(part: Part, look: InkLook) {
    val dark = Color(look.dark)
    if (!part.open) {
        val fill = Color(if (part.light) look.light else look.base)
        drawPath(part.path, fill)
        clipPath(part.path) {
            drawPath(part.path, dark, alpha = 0.38f)
            translate(-0.7f, -1.5f) { drawPath(part.path, fill) }
        }
    }
    drawPath(part.path, dark, style = Stroke(part.edge, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
