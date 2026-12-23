package com.family.puzzlepop.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.ui.input.pointer.positionChange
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
 * The round grip on the corner nearest the middle of the screen resizes it, and so does pinching it.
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
    /** Size, times the usual one. */
    scale: Float,
    /** The new size, and the new [pos] with it. */
    onResize: (Float, Offset) -> Unit,
    onHide: () -> Unit,
    space: PaddingValues,
) {
    val density = LocalDensity.current
    var enlarged by remember { mutableStateOf(false) }
    var dragTopLeft by remember { mutableStateOf<Offset?>(null) }
    val onMoveNow by rememberUpdatedState(onMove)
    val onResizeNow by rememberUpdatedState(onResize)
    // While it is being resized: its size, and the corner the grip was on when that began.
    var liveScale by remember { mutableStateOf<Float?>(null) }
    var liveCorner by remember { mutableStateOf<Alignment?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(space)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val aspect = image.width.toFloat() / image.height.toFloat()
        val margin = with(density) { 8.dp.toPx() }
        val frame = with(density) { 4.dp.toPx() }
        val scaleNow = liveScale ?: scale
        val card = boxCardSize(w, h, aspect, density.density, scaleNow)
        val bounds = Rect(0f, 0f, maxOf(0f, w - card.width), maxOf(0f, h - card.height))

        fun clampIn(tl: Offset) = Offset(tl.x.coerceIn(bounds.left, bounds.right), tl.y.coerceIn(bounds.top, bounds.bottom))

        val base = if (pos != null && pos.x >= 0f && pos.y >= 0f) Offset(pos.x * bounds.right, pos.y * bounds.bottom)
        else Offset(margin, margin)
        val shown = clampIn(dragTopLeft ?: base)
        // The grip goes on the corner nearest the middle of the screen, where there is room to grow.
        val left = shown.x + card.width / 2 > w / 2 + 1f
        val top = shown.y + card.height / 2 > h / 2 + 1f
        val corner = liveCorner ?: when {
            left && top -> Alignment.TopStart
            left -> Alignment.BottomStart
            top -> Alignment.TopEnd
            else -> Alignment.BottomEnd
        }
        // The gesture handlers below start once, so they read the live geometry through this.
        val geo = rememberUpdatedState(BoxGeo(shown, scaleNow, corner) { boxCardSize(w, h, aspect, density.density, it) })

        // Several touch events can come between two frames, so the gestures build on these and not on [geo] alone.
        fun liveSize() = geo.value.let { g -> g.sizeAt(liveScale ?: g.scale) }
        fun moveTo(tl: Offset, size: Size) {
            dragTopLeft = Offset(tl.x.coerceIn(0f, maxOf(0f, w - size.width)), tl.y.coerceIn(0f, maxOf(0f, h - size.height)))
        }

        /** Resizes by [factor] keeping the point at ([ax], [ay]) (0..1 of the card) where it is. */
        fun zoomBy(factor: Float, ax: Float, ay: Float) {
            val g = geo.value
            val old = liveSize()
            val at = dragTopLeft ?: g.shown
            val wanted = ((liveScale ?: g.scale) * factor).coerceIn(BOX_SCALE_MIN, BOX_SCALE_MAX)
            val size = g.sizeAt(wanted)
            // No further than what fits, or shrinking again would do nothing at first.
            liveScale = minOf(wanted, (size.width - 2 * frame) / (g.sizeAt(1f).width - 2 * frame)).coerceAtLeast(BOX_SCALE_MIN)
            moveTo(Offset(at.x + ax * (old.width - size.width), at.y + ay * (old.height - size.height)), size)
        }

        /** The fingers are up: hand over the new place, and the new size if it was resized. */
        fun settle() {
            val size = liveSize()
            val tl = dragTopLeft ?: geo.value.shown
            val at = Offset(
                if (w > size.width) (tl.x / (w - size.width)).coerceIn(0f, 1f) else 0f,
                if (h > size.height) (tl.y / (h - size.height)).coerceIn(0f, 1f) else 0f,
            )
            val resized = liveScale
            if (resized != null) onResizeNow(resized, at) else onMoveNow(at)
            liveScale = null
            liveCorner = null
            dragTopLeft = null
        }

        val colors = MaterialTheme.colorScheme
        val desc = stringResource(R.string.cd_box_picture)
        Box(
            Modifier
                .offset { IntOffset(shown.x.roundToInt(), shown.y.roundToInt()) }
                .size(with(density) { card.width.toDp() }, with(density) { card.height.toDp() })
                .shadow(8.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer)
                .semantics { contentDescription = desc }
                .pointerInput(Unit) { detectTapGestures(onTap = { enlarged = true }) }
                .pointerInput(movable) {
                    if (!movable) return@pointerInput
                    // One finger moves it, two resize it.
                    awaitEachGesture {
                        awaitFirstDown()
                        var travel = Offset.Zero
                        var moving = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                            if (!moving && event.changes.any { it.isConsumed }) break
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            if (!moving) {
                                travel += pan
                                moving = travel.getDistance() > viewConfiguration.touchSlop || event.changes.count { it.pressed } > 1
                                if (moving) {
                                    dragTopLeft = geo.value.shown
                                    liveCorner = geo.value.corner
                                }
                            }
                            if (moving) {
                                if (zoom != 1f) zoomBy(zoom, 0.5f, 0.5f)
                                moveTo((dragTopLeft ?: geo.value.shown) + pan, liveSize())
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (moving) settle()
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
                    .align(if (corner == Alignment.TopEnd) Alignment.TopStart else Alignment.TopEnd)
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
            if (movable) {
                val resizeDesc = stringResource(R.string.cd_box_resize)
                val signX = if (corner == Alignment.TopStart || corner == Alignment.BottomStart) -1f else 1f
                val signY = if (corner == Alignment.TopStart || corner == Alignment.TopEnd) -1f else 1f
                val signs = rememberUpdatedState(Offset(signX, signY))
                Box(
                    Modifier
                        .align(corner)
                        .size(44.dp) // the touch area; the grip itself is smaller
                        .semantics { contentDescription = resizeDesc }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                liveCorner = geo.value.corner
                                dragTopLeft = geo.value.shown
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val d = change.positionChange()
                                    change.consume()
                                    val size = liveSize()
                                    val sx = signs.value.x
                                    val sy = signs.value.y
                                    // Follows the finger along the picture's diagonal; the opposite corner stays put.
                                    val grow = (sx * d.x * size.width + sy * d.y * size.height) /
                                        (size.width * size.width + size.height * size.height)
                                    zoomBy(1f + grow, if (sx < 0) 1f else 0f, if (sy < 0) 1f else 0f)
                                }
                                settle()
                            }
                        },
                    contentAlignment = corner,
                ) {
                    val ink = Color(0xFF3B3252)
                    Canvas(Modifier.padding(4.dp).size(28.dp).background(Color.White.copy(alpha = 0.85f), CircleShape)) {
                        // A double-headed arrow along the diagonal it moves on.
                        val sw = 2.5.dp.toPx()
                        val a = 6.dp.toPx()
                        val head = 5.dp.toPx()
                        val k = signX * signY
                        for (e in floatArrayOf(-1f, 1f)) {
                            val tip = Offset(center.x + e * k * a, center.y + e * a)
                            drawLine(ink, center, tip, sw, StrokeCap.Round)
                            drawLine(ink, tip, Offset(tip.x - e * k * head, tip.y), sw, StrokeCap.Round)
                            drawLine(ink, tip, Offset(tip.x, tip.y - e * head), sw, StrokeCap.Round)
                        }
                    }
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

/** How far the box picture can be resized, times its usual size. */
internal const val BOX_SCALE_MIN = 0.8f
internal const val BOX_SCALE_MAX = 5f

/** ...and it never takes more than this much of the screen's width or height. */
private const val BOX_MAX_FRACTION = 0.7f

/**
 * The box card's outer size (picture plus frame) in px for a w x h view: 18 % of the short side with a 100 dp
 * floor, times [scale] (the user's choice), as far as that fits.
 */
internal fun boxCardSize(w: Float, h: Float, aspect: Float, density: Float, scale: Float = 1f): Size {
    val usual = maxOf(CARD_FRACTION * minOf(w, h), 100f * density)
    val fits = BOX_MAX_FRACTION * if (aspect >= 1f) minOf(w, h * aspect) else minOf(h, w / aspect)
    val longSide = minOf(usual * scale, maxOf(usual, fits))
    val cw = if (aspect >= 1f) longSide else longSide * aspect
    val ch = if (aspect >= 1f) longSide / aspect else longSide
    val frame = 4f * density
    return Size(cw + 2 * frame, ch + 2 * frame)
}

private class BoxGeo(val shown: Offset, val scale: Float, val corner: Alignment, val sizeAt: (Float) -> Size)
