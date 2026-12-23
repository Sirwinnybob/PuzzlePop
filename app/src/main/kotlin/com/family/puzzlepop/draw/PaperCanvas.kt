package com.family.puzzlepop.draw

import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import com.family.puzzlepop.engine.draw.StampOp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** A touch whose contact is longer than this (dp, MotionEvent touchMajor) is a palm, as on the puzzle table. */
private const val PALM_TOUCH_MAJOR_DP = 80f

/** A palm often lands small: a line this young (ms) is still taken back when its contact grows. */
private const val PALM_GROWS_MS = 300

/** Touches are ignored for this long after the pen was last seen: that's the hand holding it. */
private const val PEN_QUIET_MS = 1200L

private const val POP_MS = 260

private val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG)

/** The paper with its paint, and the fingers and pen drawing on it. Its shape should be the paper's. */
@Composable
internal fun PaperCanvas(vm: DrawViewModel, session: DrawingSession, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val pop = remember(session) { Animatable(1f) }
    var frame by remember { mutableIntStateOf(0) }
    val painting = session.painting

    Canvas(
        modifier.pointerInput(session) {
            val palm = PALM_TOUCH_MAJOR_DP * density
            var penSeen = -PEN_QUIET_MS
            val began = HashMap<Int, Long>() // when each line now being drawn began
            val androidIds = HashMap<Int, Int>() // Compose numbers pointers its own way; contact sizes need Android's
            fun toPaper(px: Float) = px * painting.paper.width / size.width

            fun handle(event: PointerEvent) {
                val me = event.motionEvent
                val action = me?.actionMasked
                // Each pointer lands and lifts in an event of its own, so the action index is the one that did.
                val landing = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN
                // Android's own palm rejection takes a pointer back: POINTER_UP with FLAG_CANCELED, or all at once.
                val takenBack = action == MotionEvent.ACTION_POINTER_UP && me.flags and MotionEvent.FLAG_CANCELED != 0
                val allCancelled = me == null || action == MotionEvent.ACTION_CANCEL
                var dirty = false
                var ended = false
                for (ch in event.changes) {
                    val id = ch.id.value.toInt()
                    val pen = ch.type == PointerType.Stylus || ch.type == PointerType.Eraser
                    val touch = ch.type == PointerType.Touch
                    if (pen) penSeen = ch.uptimeMillis
                    val lands = ch.pressed && !ch.previousPressed
                    if (lands && landing && me != null) androidIds[id] = me.getPointerId(me.actionIndex)
                    val at = if (touch) androidIds[id]?.let { me?.findPointerIndex(it) } ?: -1 else -1
                    val contact = if (at >= 0 && me != null) me.getTouchMajor(at) else 0f
                    if (lands) {
                        if (ch.isConsumed || touch && (contact > palm || ch.uptimeMillis - penSeen < PEN_QUIET_MS)) continue
                        if (ch.type == PointerType.Mouse && !event.buttons.isPrimaryPressed) continue
                        // The pen wins: what the resting hand has just drawn goes away.
                        if (pen && session.drop { _, byTouch -> byTouch }) began.entries.removeAll { it.key != id }
                        if (me != null) view.requestUnbufferedDispatch(me)
                        if (vm.down(id, toPaper(ch.position.x), toPaper(ch.position.y), touch)) began[id] = ch.uptimeMillis
                        else if (session.popping != null) {
                            // At once, so the stamp isn't seen at full size for a frame before it pops.
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                pop.snapTo(0f)
                                pop.animateTo(1f, tween(POP_MS, easing = LinearEasing))
                                session.settle()
                                frame++
                            }
                        }
                        ch.consume()
                        dirty = true
                    } else if (ch.pressed) {
                        val since = began[id] ?: continue
                        if (contact > palm && ch.uptimeMillis - since < PALM_GROWS_MS) {
                            session.drop { pointer, _ -> pointer == id }
                            began.remove(id)
                            ended = true
                            continue
                        }
                        for (h in ch.historical) dirty = session.move(id, toPaper(h.position.x), toPaper(h.position.y)) || dirty
                        dirty = session.move(id, toPaper(ch.position.x), toPaper(ch.position.y)) || dirty
                        ch.consume()
                    } else if (began.remove(id) != null) {
                        val hand = allCancelled && touch && ch.uptimeMillis - penSeen < PEN_QUIET_MS
                        if (takenBack || hand) {
                            session.drop { pointer, _ -> pointer == id }
                        } else {
                            session.move(id, toPaper(ch.position.x), toPaper(ch.position.y))
                            session.up(id)
                        }
                        ended = true
                    }
                }
                if (ended) vm.changed()
                if (dirty || ended) frame++
            }

            awaitPointerEventScope {
                try {
                    while (true) handle(awaitPointerEvent())
                } finally {
                    session.upAll() // the screen went away under the fingers
                }
            }
        },
    ) {
        frame
        vm.repaint
        drawPainting(painting, session.popping, popScale(pop.value))
    }
}

/** Paper, paint, a stamp on its way at [stampScale], and the outlines on top, filling the canvas. */
internal fun DrawScope.drawPainting(painting: Painting, stamp: StampOp? = null, stampScale: Float = 1f) = drawIntoCanvas { canvas ->
    val c: Canvas = canvas.nativeCanvas
    c.save()
    c.scale(size.width / painting.paint.width, size.height / painting.paint.height)
    c.drawBitmap(painting.art.base, 0f, 0f, SMOOTH)
    c.drawBitmap(painting.paint, 0f, 0f, SMOOTH)
    if (stamp != null) {
        c.save()
        c.scale(PAINT_SCALE, PAINT_SCALE)
        painting.drawStamp(c, stamp, stampScale)
        c.restore()
    }
    painting.art.lines?.let { c.drawBitmap(it, 0f, 0f, SMOOTH) }
    c.restore()
}

/** From small over a little too big to just right. */
private fun popScale(t: Float): Float = if (t >= 1f) 1f else (1f + 0.5f * sin(t * 9f) * (1f - t) - (1f - t) * 0.6f).coerceAtLeast(0.05f)
