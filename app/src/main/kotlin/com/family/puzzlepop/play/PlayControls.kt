package com.family.puzzlepop.play

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.Box as EngineBox
import com.family.puzzlepop.kid.CountdownBadge
import com.family.puzzlepop.kid.PlayTimeKeeper.Status
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.isDesktop
import com.family.puzzlepop.ui.popOnChange
import com.family.puzzlepop.ui.squish
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where the play screen's floating buttons go. */
internal enum class ControlsPlace {
    /** Tablets: a row along the top. */
    TOP,

    /** A phone held upright: home and progress on top, the tools at the bottom near the thumbs. */
    TOP_AND_BOTTOM,

    /** A phone held sideways, where height is scarce: down the left side. */
    SIDE,

    /** A laptop window: a roomy panel down the left side, with the keyboard shortcuts written on the tools. */
    PANEL;

    /** The "You did it!" card goes to the right of the finished picture instead of under it. */
    val cardBeside: Boolean get() = this == SIDE || this == PANEL
}

/** [desktop]: on a laptop; a small window there gets the phone or tablet layout that fits it. Kid mode has no panel. */
internal fun controlsPlace(width: Dp, height: Dp, desktop: Boolean, kid: Boolean): ControlsPlace = when {
    desktop && !kid && width >= 960.dp && height >= 480.dp && width > height -> ControlsPlace.PANEL
    width > height && height < 500.dp -> ControlsPlace.SIDE
    height > width && width < 600.dp -> ControlsPlace.TOP_AND_BOTTOM
    else -> ControlsPlace.TOP
}

/** Space on each side of the screen that table and pieces keep clear of at the fitted view. */
internal data class Edges<T>(val left: T, val top: T, val right: T, val bottom: T)

internal val NO_EDGES = Edges(0f, 0f, 0f, 0f)

/** What the floating buttons take of the screen. [card]: the box picture sits in its own spot at the top left. */
internal fun controlsSpace(place: ControlsPlace, kid: Boolean, card: Boolean): Edges<Dp> = when (place) {
    ControlsPlace.TOP -> Edges(0.dp, if (kid) KID_CARD_H + 16.dp else 72.dp, 0.dp, 0.dp)
    ControlsPlace.PANEL -> Edges(PANEL_W + 16.dp, 0.dp, 0.dp, 0.dp)
    ControlsPlace.SIDE -> Edges(if (kid) KID_CARD_W_SIDE + 16.dp else 80.dp, 0.dp, 0.dp, 0.dp)
    // An upright phone has height to spare: the card gets a strip of its own instead of covering pieces.
    ControlsPlace.TOP_AND_BOTTOM ->
        if (kid) Edges(0.dp, KID_CARD_H_NARROW + 16.dp, 0.dp, 0.dp)
        else Edges(0.dp, if (card) 152.dp else 68.dp, 0.dp, TOOLBAR_H + 16.dp)
}

private val PANEL_W = 224.dp
private val KID_CARD_W = 200.dp
private val KID_CARD_H = 124.dp
private val KID_CARD_W_NARROW = 112.dp
private val KID_CARD_H_NARROW = 84.dp
private val KID_CARD_W_SIDE = 108.dp

/** The upright phone's bottom bar of tools; the tray's button beside it is as tall (see [TrayLayout]). */
internal val TOOLBAR_H = 64.dp

/** Roughly the free table of the play screen (dp), for laying out a new puzzle before that screen exists. */
class PlayArea internal constructor(internal val width: Float, internal val height: Float, private val card: ((aspect: Float) -> Size)?, private val cardAt: Offset) {
    /** Width / height. The canvas corrects any difference. */
    val aspect: Float get() = (width / height).coerceIn(0.3f, 4f)

    /** The part of [table] (which fills this area) that the box picture covers, for a photo of [photoAspect]. */
    internal fun underCard(table: EngineBox, photoAspect: Float): EngineBox? {
        val size = card?.invoke(photoAspect) ?: return null
        val k = table.width / width
        val l = table.left + cardAt.x * k
        val t = table.top + cardAt.y * k
        return EngineBox(l, t, l + size.width * k, t + size.height * k)
    }
}

/** The [PlayArea] on this screen now. [tray]: the pieces start in the open tray. [boxScale]: the box picture's size. */
internal fun playArea(context: Context, kid: Boolean, tray: Boolean, boxScale: Float): PlayArea {
    val m = context.resources.displayMetrics
    val w = (m.widthPixels / m.density).dp
    val h = (m.heightPixels / m.density).dp
    val place = controlsPlace(w, h, isDesktop(context), kid)
    val s = controlsSpace(place, kid, card = !kid)
    val strip = if (tray) TRAY_THICKNESS_DP.dp else if (kid || place == ControlsPlace.TOP_AND_BOTTOM) 0.dp else TRAY_HANDLE_DP.dp
    val freeW = w - s.left - s.right - 32.dp - (if (w > h) strip else 0.dp)
    val freeH = h - s.top - s.bottom - 32.dp - (if (w > h) 0.dp else strip)
    // The picture's default corner, seen from the free table's (which has 16 dp of padding).
    val own = controlsSpace(place, kid, card = false)
    val cardW = w - own.left - own.right
    val cardH = h - own.top - own.bottom
    return PlayArea(
        freeW.value, freeH.value,
        if (kid) null else { aspect -> boxCardSize(cardW.value, cardH.value, aspect, 1f, boxScale) },
        Offset((own.left - s.left).value - 8f, (own.top - s.top).value - 8f),
    )
}

/** What the floating buttons show and do. */
internal class ControlsState(
    val ready: Boolean,
    val placed: Int,
    val total: Int,
    val onHome: () -> Unit,
    val onPeek: (Boolean) -> Unit,
    /** Kid mode: the picture that is held to peek. */
    val picture: ImageBitmap?,
    val timeStatus: Status,
    val hintShown: Boolean,
    val onHint: () -> Unit,
    val peekHidden: Boolean,
    val peeksLeft: Int?,
    val boxShown: Boolean,
    val onBox: () -> Unit,
    val timerShown: Boolean,
    val timerRunning: Boolean,
    val elapsedNow: () -> Long,
    val onDebugSolve: (() -> Unit)?,
    /** The laptop panel's zoom buttons. */
    val zoom: CanvasZoom,
)

/** Lets buttons and keys move the canvas's camera; the canvas fills these in. */
internal class CanvasZoom {
    var by: (Float) -> Unit = {}
    var fit: () -> Unit = {}
}

/** One press of a zoom button or key. */
internal const val ZOOM_STEP = 1.25f

/** The kid's buttons: home, the picture to hold for a peek, and dots that fill as pieces go in. Nothing to read. */
@Composable
internal fun KidControls(s: ControlsState, place: ControlsPlace, modifier: Modifier = Modifier) {
    val dots = @Composable { rows: Int -> if (s.ready) ProgressDots(s.placed, s.total, rows, s.onDebugSolve) }
    if (place == ControlsPlace.SIDE) {
        Box(modifier.fillMaxSize().padding(8.dp)) {
            Column(
                Modifier.width(KID_CARD_W_SIDE),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ControlButton(R.drawable.ic_gallery, stringResource(R.string.kid_my_pictures), s.onHome, Look.ICON, Modifier.size(72.dp))
                s.picture?.let { PeekCard(it, s.onPeek, KID_CARD_W_SIDE, 108.dp) }
                dots(3) // four across: as wide as the column
            }
            CountdownBadge(s.timeStatus, Modifier.align(Alignment.TopCenter))
        }
        return
    }
    val narrow = place == ControlsPlace.TOP_AND_BOTTOM
    Box(modifier.fillMaxWidth().padding(8.dp)) {
        ControlButton(
            R.drawable.ic_gallery, stringResource(R.string.kid_my_pictures), s.onHome,
            if (narrow) Look.ICON else Look.WIDE, Modifier.heightIn(min = 72.dp).widthIn(min = 72.dp), fontSize = 24.sp,
        )
        if (narrow) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(end = KID_CARD_W_NARROW - 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                dots(2)
                CountdownBadge(s.timeStatus)
            }
        } else {
            Row(
                Modifier.align(Alignment.TopCenter).heightIn(min = 72.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                dots(1)
                CountdownBadge(s.timeStatus)
            }
        }
        s.picture?.let {
            val w = if (narrow) KID_CARD_W_NARROW else KID_CARD_W
            val h = if (narrow) KID_CARD_H_NARROW else KID_CARD_H
            PeekCard(it, s.onPeek, w, h, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The grown-up's buttons, floating over the table: Home, the piece count and clock, Hint, Box and Peek. */
@Composable
internal fun GrownUpControls(s: ControlsState, place: ControlsPlace, width: Dp, modifier: Modifier = Modifier) {
    val home = @Composable { look: Look -> ControlButton(R.drawable.ic_home, stringResource(R.string.play_home), s.onHome, look) }
    when (place) {
        ControlsPlace.TOP -> {
            // A tablet held upright: the label goes under the icon.
            val look = if (width < 840.dp) Look.STACKED else Look.WIDE
            Box(modifier.fillMaxWidth().padding(8.dp)) {
                home(look)
                if (s.ready) {
                    Box(Modifier.align(Alignment.Center)) { CountPill(s, small = false) }
                    Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Tools(s, look, flat = false) }
                }
            }
        }
        ControlsPlace.TOP_AND_BOTTOM -> Box(modifier.fillMaxSize().padding(8.dp)) {
            home(Look.ICON)
            if (s.ready) {
                Box(Modifier.align(Alignment.TopCenter).heightIn(min = 52.dp), contentAlignment = Alignment.Center) { CountPill(s, small = false) }
                // The tray's own button sits to the right of this bar.
                ToolGroup(
                    Modifier.align(Alignment.BottomStart).padding(end = TRAY_BAR_BUTTON_W_DP.dp + 4.dp),
                    RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Tools(s, Look.STACKED, flat = true, Modifier.weight(1f).heightIn(min = TOOLBAR_H)) }
                }
            }
        }
        ControlsPlace.PANEL -> DesktopPanel(s, modifier)
        ControlsPlace.SIDE -> Column(
            modifier.padding(8.dp).width(64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            home(Look.ICON)
            if (s.ready) {
                CountPill(s, small = true)
                ToolGroup { Column { Tools(s, Look.STACKED, flat = true, Modifier.fillMaxWidth().heightIn(min = 52.dp)) } }
            }
        }
    }
}

/** The laptop layout: everything in one panel, so the table gets the window's full height. */
@Composable
private fun DesktopPanel(s: ControlsState, modifier: Modifier) {
    val row = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    Column(modifier.fillMaxHeight().padding(8.dp).width(PANEL_W), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ControlButton(R.drawable.ic_home, stringResource(R.string.play_home), s.onHome, Look.ROW, row, shortcut = "Esc")
        if (!s.ready) return@Column
        val a11y = stringResource(R.string.play_pieces_placed_a11y, s.placed, s.total)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().debugSolve(s.onDebugSolve),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.play_pieces_placed, s.placed, s.total),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.weight(1f).semantics { contentDescription = a11y },
                    )
                    if (s.timerShown) ToolbarTimer(s.elapsedNow, s.timerRunning, small = false)
                }
                LinearProgressIndicator(progress = { s.placed.toFloat() / maxOf(1, s.total) }, modifier = Modifier.fillMaxWidth())
            }
        }
        ToolGroup { Column { Tools(s, Look.ROW, flat = true, row) } }
        Spacer(Modifier.weight(1f))
        ToolGroup {
            Row {
                val part = Modifier.weight(1f).heightIn(min = 48.dp)
                ZoomButton("−", stringResource(R.string.cd_zoom_out), part) { s.zoom.by(1 / ZOOM_STEP) }
                ZoomButton(stringResource(R.string.play_zoom_fit), stringResource(R.string.cd_zoom_fit), part) { s.zoom.fit() }
                ZoomButton("+", stringResource(R.string.cd_zoom_in), part) { s.zoom.by(ZOOM_STEP) }
            }
        }
    }
}

@Composable
private fun ZoomButton(text: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(24.dp), color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer, modifier = modifier.semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
    }
}

/** The tools share one floating surface where they stand close together (phones). */
@Composable
private fun ToolGroup(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(24.dp), content: @Composable () -> Unit) {
    Surface(shape = shape, color = MaterialTheme.colorScheme.secondaryContainer, shadowElevation = 3.dp, modifier = modifier, content = content)
}

/** Hint, Box and Peek, laid out by the row or column they are called in. */
@Composable
private fun Tools(s: ControlsState, look: Look, flat: Boolean, modifier: Modifier = Modifier) {
    if (s.hintShown) {
        val wiggle = remember { Animatable(0f) } // 1 -> 0 after a tap
        val scope = rememberCoroutineScope()
        ControlButton(
            R.drawable.ic_hint, stringResource(R.string.play_hint),
            {
                s.onHint()
                scope.launch {
                    wiggle.snapTo(1f)
                    wiggle.animateTo(0f, tween(600, easing = LinearEasing))
                }
            },
            look, modifier, flat, shortcut = "H",
            iconModifier = Modifier.graphicsLayer { rotationZ = 25f * wiggle.value * sin(wiggle.value * 4 * PI.toFloat()) },
        )
    }
    // The icon shows what is now: a closed box (picture hidden) or its lid propped up (showing).
    val box = if (s.boxShown) R.drawable.ic_box_open else R.drawable.ic_box_closed
    ControlButton(
        box, stringResource(R.string.play_box), s.onBox, look, modifier, flat, shortcut = "B",
        description = stringResource(if (s.boxShown) R.string.cd_box_hide else R.string.cd_box_show),
        iconModifier = Modifier.popOnChange(box),
    )
    if (!s.peekHidden) PeekButton(s.onPeek, s.peeksLeft, look, flat, modifier)
}

/** How a button shows its icon and label. */
internal enum class Look {
    WIDE, STACKED, ICON,

    /** Icon and label from the left, and the keyboard shortcut at the right: the laptop panel. */
    ROW,
}

/** A floating button. [flat]: part of a [ToolGroup], which brings the background. */
@Composable
private fun ControlButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    look: Look,
    modifier: Modifier = Modifier,
    flat: Boolean = false,
    description: String? = null,
    fontSize: TextUnit = 18.sp,
    shortcut: String = "",
    iconModifier: Modifier = Modifier,
) {
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = press,
        shape = RoundedCornerShape(28.dp),
        color = if (flat) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = if (flat) 0.dp else 3.dp,
        modifier = Modifier.squish(press).then(modifier).heightIn(min = 52.dp).widthIn(min = 52.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(lookPadding(look))) { IconLabel(icon, label, fontSize, iconModifier, look = look, shortcut = shortcut) }
    }
}

private fun lookPadding(look: Look): PaddingValues = when (look) {
    Look.WIDE -> PaddingValues(horizontal = 20.dp, vertical = 8.dp)
    Look.STACKED -> PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    Look.ICON -> PaddingValues(8.dp)
    Look.ROW -> PaddingValues(horizontal = 16.dp, vertical = 8.dp)
}

/** Placed / total and, if the puzzle has one, the clock. */
@Composable
private fun CountPill(s: ControlsState, small: Boolean) {
    val a11y = stringResource(R.string.play_pieces_placed_a11y, s.placed, s.total)
    val count = @Composable {
        Text(
            stringResource(R.string.play_pieces_placed, s.placed, s.total),
            style = if (small) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.semantics { contentDescription = a11y },
        )
    }
    val clock = @Composable { if (s.timerShown) ToolbarTimer(s.elapsedNow, s.timerRunning, small) }
    Surface(
        shape = RoundedCornerShape(if (small) 14.dp else 24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 3.dp,
        modifier = Modifier.debugSolve(s.onDebugSolve),
    ) {
        if (small) {
            Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { count(); clock() }
        } else {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { count(); clock() }
        }
    }
}

/**
 * Debug builds: long-press the progress to solve the top half, then again for all but one. A hidden gesture
 * rather than a button, so debug screens look like release (store screenshots).
 */
private fun Modifier.debugSolve(solve: (() -> Unit)?): Modifier =
    if (solve == null) this else pointerInput(Unit) { detectTapGestures(onLongPress = { solve() }) }

/** A small m:ss clock. It ticks once a second in its own composable, so the canvas never recomposes. */
@Composable
private fun ToolbarTimer(elapsedNow: () -> Long, running: Boolean, small: Boolean) {
    var text by remember { mutableStateOf(formatElapsed(elapsedNow())) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(running, lifecycleOwner) {
        // The loop only runs while the screen is visible (started); it stops when the app is in the background.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                text = formatElapsed(elapsedNow())
                if (!running) break
                delay(1000)
            }
        }
    }
    val a11y = stringResource(R.string.play_timer_a11y)
    Text(
        text = text,
        style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.semantics { contentDescription = "$a11y $text" },
    )
}

/** Calls [onHold] with true while a finger holds this, and false once that finger is really up. */
@Composable
private fun Modifier.holdToPeek(enabled: Boolean, onHold: (Boolean) -> Unit): Modifier {
    // Read inside the gesture: the last allowed peek turns this off on press and must not restart the gesture.
    val enabledNow = rememberUpdatedState(enabled)
    val onHoldNow = rememberUpdatedState(onHold)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (!enabledNow.value) return@awaitEachGesture
            down.consume()
            onHoldNow.value(true)
            try {
                // Hold means hold: keep peeking even if the finger drifts off (toddlers wander). Cancellation
                // ends it via the finally.
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                }
            } finally {
                onHoldNow.value(false)
            }
        }
    }
}

/** Hold to see the whole picture; let go to hide it again. */
@Composable
private fun PeekButton(onPeek: (Boolean) -> Unit, peeksLeft: Int?, look: Look, flat: Boolean, modifier: Modifier) {
    val used = peeksLeft == 0
    var pressed by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (pressed) colors.secondary else if (flat) Color.Transparent else colors.secondaryContainer,
        contentColor = if (pressed) colors.onSecondary else colors.onSecondaryContainer,
        shadowElevation = if (flat) 0.dp else 3.dp,
        modifier = Modifier
            .squish(pressed)
            .then(modifier)
            .heightIn(min = 52.dp)
            .widthIn(min = 52.dp)
            .alpha(if (used && !pressed) 0.5f else 1f)
            .holdToPeek(!used) { pressed = it; onPeek(it) },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(lookPadding(look))) {
            val label = when {
                pressed || peeksLeft == null -> stringResource(R.string.play_peek)
                used -> stringResource(R.string.play_peek_none_left)
                else -> stringResource(R.string.play_peek_left, peeksLeft)
            }
            val icon = if (pressed) R.drawable.ic_peek else R.drawable.ic_peek_hidden
            IconLabel(icon, label, 18.sp, Modifier.popOnChange(icon), look = look, shortcut = stringResource(R.string.key_space))
        }
    }
}

/** Kid mode: the finished picture. Holding it shows it over the board; the eye says it can be pressed. */
@Composable
private fun PeekCard(picture: ImageBitmap, onPeek: (Boolean) -> Unit, maxW: Dp, maxH: Dp, modifier: Modifier = Modifier) {
    var pressed by remember { mutableStateOf(false) }
    val aspect = picture.width.toFloat() / picture.height
    val h = minOf(maxH, maxW / aspect)
    val a11y = stringResource(R.string.play_peek_hold_a11y)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier.squish(pressed).size(h * aspect, h)
            .semantics { contentDescription = a11y }
            .holdToPeek(true) { pressed = it; onPeek(it) },
    ) {
        Box(Modifier.padding(4.dp)) {
            Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)))
            val icon = if (pressed) R.drawable.ic_peek else R.drawable.ic_peek_hidden
            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)) {
                Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.padding(4.dp).popOnChange(icon).size(24.dp))
            }
        }
    }
}

/** At most this many dots: a bigger puzzle fills each dot over several pieces. */
private const val MAX_DOTS = 12

/** How full dot [k] of [dots] is (0..1) with [placed] of [total] pieces in. */
internal fun dotFill(k: Int, dots: Int, placed: Float, total: Int): Float =
    if (total <= 0) 0f else (placed * dots / total - k).coerceIn(0f, 1f)

/** Progress she can see without reading: a row (or [rows] rows) of dots that fill up as pieces go in. */
@Composable
private fun ProgressDots(placed: Int, total: Int, rows: Int, onDebugSolve: (() -> Unit)?) {
    val dots = minOf(total, MAX_DOTS)
    val shown by animateFloatAsState(placed.toFloat(), tween(300), label = "dots")
    val a11y = stringResource(R.string.play_pieces_placed_a11y, placed, total)
    val full = colorResource(R.color.icon_sun_dark)
    val empty = MaterialTheme.colorScheme.outlineVariant
    val cols = (dots + rows - 1) / rows
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 3.dp,
        modifier = Modifier.semantics { contentDescription = a11y }.debugSolve(onDebugSolve),
    ) {
        Canvas(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).size(DOT_CELL * cols, DOT_CELL * rows)) {
            val cell = DOT_CELL.toPx()
            val r = 0.36f * cell
            for (k in 0 until dots) {
                val c = Offset((k % cols + 0.5f) * cell, (k / cols + 0.5f) * cell)
                val fill = dotFill(k, dots, shown, total)
                drawRoundRect(empty, c - Offset(r, r), Size(2 * r, 2 * r), CornerRadius(r))
                if (fill > 0f) clipRect(top = c.y + r - 2 * r * fill) { drawCircle(full, r, c) }
            }
        }
    }
}

private val DOT_CELL = 20.dp

/** A button label: icon and text. The icon is decorative; the text already names the action. */
@Composable
internal fun IconLabel(
    @DrawableRes icon: Int, text: String, fontSize: TextUnit, iconModifier: Modifier = Modifier, tint: Color = Color.Unspecified, look: Look = Look.WIDE,
    shortcut: String = "",
) {
    when (look) {
        // No room for words: the label is still read out by screen readers.
        Look.ICON -> Icon(iconPainter(icon), contentDescription = text, tint = tint, modifier = iconModifier.size(32.dp))
        Look.STACKED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(iconPainter(icon), contentDescription = null, tint = tint, modifier = iconModifier.size(26.dp))
            Text(text, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        Look.ROW -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(iconPainter(icon), contentDescription = null, tint = tint, modifier = iconModifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // The key on the keyboard that does the same; the button already says what it does.
            Text(
                shortcut, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                modifier = Modifier.clearAndSetSemantics {}
                    .border(1.dp, LocalContentColor.current.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Look.WIDE -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(iconPainter(icon), contentDescription = null, tint = tint, modifier = iconModifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, fontSize = fontSize, maxLines = 1, softWrap = false)
        }
    }
}
