package com.family.puzzlepop.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.family.puzzlepop.R
import kotlin.math.roundToInt

private const val CARD_FRACTION = 0.18f
private const val ENLARGED_FRACTION = 0.60f

/**
 * The picture on the puzzle box: a small card that shows the whole photo, like a propped-up box lid. Tap to
 * see it big. It sits above the canvas and consumes its own touches.
 *
 * It stays exactly where it is dragged, over the board or anywhere inside [space] (which keeps it out from
 * under the floating buttons); it never moves by itself.
 *
 * @param pos top-left as 0..1 of the area it can move in; null (or negative) = the default corner, top left.
 */
@Composable
fun BoxPicture(
    image: ImageBitmap,
    pos: Offset?,
    movable: Boolean,
    onMove: (Offset) -> Unit,
    onHide: () -> Unit,
    space: PaddingValues,
) {
    val density = LocalDensity.current
    var enlarged by remember { mutableStateOf(false) }
    var dragTopLeft by remember { mutableStateOf<Offset?>(null) }
    val onMoveNow by rememberUpdatedState(onMove)

    BoxWithConstraints(Modifier.fillMaxSize().padding(space)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val aspect = image.width.toFloat() / image.height.toFloat()
        val margin = with(density) { 8.dp.toPx() }
        val frame = with(density) { 4.dp.toPx() }
        val card = boxCardSize(w, h, aspect, density.density)
        val cardW = card.width
        val cardH = card.height
        val bounds = Rect(0f, 0f, maxOf(0f, w - cardW), maxOf(0f, h - cardH))

        fun clampIn(tl: Offset) = Offset(tl.x.coerceIn(bounds.left, bounds.right), tl.y.coerceIn(bounds.top, bounds.bottom))

        val base = if (pos != null && pos.x >= 0f && pos.y >= 0f) Offset(pos.x * bounds.right, pos.y * bounds.bottom)
        else Offset(margin, margin)
        val shown = clampIn(dragTopLeft ?: base)
        // The drag handler below is keyed only on `movable`, so it reads the live geometry through this.
        val geo = rememberUpdatedState(BoxGeo(shown, bounds))

        val colors = MaterialTheme.colorScheme
        val desc = stringResource(R.string.cd_box_picture)
        Box(
            Modifier
                .offset { IntOffset(shown.x.roundToInt(), shown.y.roundToInt()) }
                .size(with(density) { cardW.toDp() }, with(density) { cardH.toDp() })
                .shadow(8.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer)
                .semantics { contentDescription = desc }
                .pointerInput(Unit) { detectTapGestures(onTap = { enlarged = true }) }
                .pointerInput(movable) {
                    if (movable) {
                        detectDragGestures(
                            onDragStart = { dragTopLeft = geo.value.shown },
                            onDragEnd = {
                                val g = geo.value
                                val end = dragTopLeft?.let { Offset(it.x.coerceIn(g.bounds.left, g.bounds.right), it.y.coerceIn(g.bounds.top, g.bounds.bottom)) }
                                dragTopLeft = null
                                if (end != null) {
                                    onMoveNow(Offset(
                                        if (g.bounds.right > 0f) end.x / g.bounds.right else 0f,
                                        if (g.bounds.bottom > 0f) end.y / g.bounds.bottom else 0f,
                                    ))
                                }
                            },
                            onDragCancel = { dragTopLeft = null },
                        ) { change, drag ->
                            change.consume()
                            val g = geo.value
                            val next = (dragTopLeft ?: g.shown) + drag
                            dragTopLeft = Offset(next.x.coerceIn(g.bounds.left, g.bounds.right), next.y.coerceIn(g.bounds.top, g.bounds.bottom))
                        }
                    }
                }
                .padding(with(density) { frame.toDp() }),
        ) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
            )
            val hideDesc = stringResource(R.string.cd_box_hide)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
                    .semantics { contentDescription = hideDesc }
                    .clickable { onHide() },
                contentAlignment = Alignment.Center,
            ) {
                val ink = Color(0xFF3B3252) // on the white circle, whatever the theme
                Canvas(Modifier.size(12.dp)) {
                    val sw = 2.5.dp.toPx()
                    drawLine(ink, Offset(0f, 0f), Offset(size.width, size.height), sw, StrokeCap.Round)
                    drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), sw, StrokeCap.Round)
                }
            }
        }
    }

    if (enlarged) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val frame = with(density) { 4.dp.toPx() }
            val colors = MaterialTheme.colorScheme
            val desc = stringResource(R.string.cd_box_picture)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { enlarged = false },
                contentAlignment = Alignment.Center,
            ) {
                val maxW = ENLARGED_FRACTION * w
                val maxH = ENLARGED_FRACTION * h
                val fit = minOf(maxW / image.width, maxH / image.height)
                val bw = image.width * fit
                val bh = image.height * fit
                Box(
                    Modifier
                        .size(with(density) { (bw + 2 * frame).toDp() }, with(density) { (bh + 2 * frame).toDp() })
                        .shadow(16.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.primaryContainer)
                        .padding(with(density) { frame.toDp() })
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { enlarged = false },
                ) {
                    Image(
                        bitmap = image,
                        contentDescription = desc,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
}

/** The box card's outer size (picture plus frame) in px for a w x h view: 18 % of the short side, 100 dp floor. */
internal fun boxCardSize(w: Float, h: Float, aspect: Float, density: Float): Size {
    val longSide = maxOf(CARD_FRACTION * minOf(w, h), 100f * density)
    val cw = if (aspect >= 1f) longSide else longSide * aspect
    val ch = if (aspect >= 1f) longSide / aspect else longSide
    val frame = 4f * density
    return Size(cw + 2 * frame, ch + 2 * frame)
}

private class BoxGeo(val shown: Offset, val bounds: Rect)
