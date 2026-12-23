package com.family.puzzlepop.draw

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.draw.DrawOp
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.StrokeOp
import com.family.puzzlepop.engine.draw.replayWeight
import com.family.puzzlepop.kid.BackPill
import com.family.puzzlepop.play.Confetti
import com.family.puzzlepop.ui.Mascot
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.isShortLandscape
import com.family.puzzlepop.ui.squish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPLAY_MS = 4200f

/** Quick drawings don't take the full time: at least this much of them is drawn each second. */
private const val REPLAY_MIN_PER_MS = 0.12f

/** The finished picture on the wall, being drawn again, beside a big puzzle piece: make a puzzle of it. */
@Composable
internal fun FinishedDrawing(vm: DrawViewModel, session: DrawingSession, onHome: () -> Unit) {
    val short = isShortLandscape()
    val paper = session.painting.paper
    var run by remember { mutableIntStateOf(0) }
    var cheered by rememberSaveable { mutableStateOf(false) }
    val cheer = remember { !cheered }
    LaunchedEffect(Unit) { cheered = true }
    val side = if (short) 20.dp else 32.dp
    val strip = if (short) 72.dp else 100.dp

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.height(strip).padding(horizontal = side), contentAlignment = Alignment.CenterStart) { BackPill(if (short) 56.dp else 72.dp, onHome) }
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = side, end = side, top = strip, bottom = side)) {
            val landscape = maxWidth > maxHeight
            val gap = if (short) 24.dp else 48.dp
            // Big enough to be the thing to press; the two small ones sit under it.
            val big = if (landscape) min(352.dp, min(maxWidth * 0.27f, maxHeight * 0.62f)) else min(300.dp, min(maxWidth * 0.5f, maxHeight * 0.25f))
            val buttons = @Composable {
                // The mascot itself, waving to be picked.
                PictureButton(R.string.draw_make_puzzle, Ink.GRAPE, big, vm::makePuzzle) { Mascot(it, greets = true) }
                val small = @Composable {
                    PictureButton(R.drawable.ic_play_again, R.string.draw_watch_again, Ink.LEAF, big * 0.466f) { run++ }
                    PictureButton(R.drawable.ic_crayon, R.string.draw_keep_drawing, Ink.CORAL, big * 0.466f, vm::keepDrawing)
                }
                if (landscape) Row(horizontalArrangement = Arrangement.spacedBy(big * 0.068f)) { small() }
                else Column(verticalArrangement = Arrangement.spacedBy(big * 0.068f)) { small() }
            }
            @Composable
            fun Framed(maxW: Dp, maxH: Dp) {
                val aspect = paper.width / paper.height.toFloat()
                val w = min(maxW - 40.dp, (maxH - 56.dp) * aspect)
                FramedReplay(session, run, w, w / aspect)
            }
            if (landscape) {
                val left = maxWidth - big - gap
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
                    Box(Modifier.size(left, this@BoxWithConstraints.maxHeight), Alignment.Center) { Framed(left, this@BoxWithConstraints.maxHeight) }
                    Column(verticalArrangement = Arrangement.spacedBy(big * 0.08f)) { buttons() }
                }
            } else {
                val above = maxHeight - big - gap
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(above), Alignment.Center) { Framed(this@BoxWithConstraints.maxWidth, above) }
                    Row(horizontalArrangement = Arrangement.spacedBy(big * 0.08f)) { buttons() }
                }
            }
        }
        if (cheer) Confetti(Modifier.fillMaxSize(), durationMs = 2600, count = 70)
    }
}

/** A white frame, a bit askew, held up with a strip of tape. */
@Composable
private fun FramedReplay(session: DrawingSession, run: Int, width: Dp, height: Dp) {
    val context = LocalContext.current
    var painting by remember { mutableStateOf<Painting?>(null) }
    var frame by remember { mutableIntStateOf(0) }
    val label = stringResource(R.string.draw_finished_a11y)
    LaunchedEffect(session, run) {
        val fresh = withContext(Dispatchers.Default) { Painting(context, session.painting.paper, session.painting.art) }
        val replay = Replay(fresh, session.drawing().ops)
        painting = fresh
        if (!ValueAnimator.areAnimatorsEnabled()) {
            replay.advance(1f)
            frame++
            return@LaunchedEffect
        }
        val ms = minOf(REPLAY_MS, replay.weight / REPLAY_MIN_PER_MS)
        var start = -1L
        var done = 0f
        while (done < 1f) {
            withFrameNanos { now ->
                if (start < 0) start = now
                done = ((now - start) / 1e6f / ms).coerceAtMost(1f)
                replay.advance(done)
                frame++
            }
        }
    }
    Box(contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.padding(top = 20.dp).rotate(-1.6f).shadow(6.dp, RoundedCornerShape(26.dp)).background(Color.White, RoundedCornerShape(26.dp)).padding(14.dp),
        ) {
            Canvas(Modifier.size(width, height).clip(RoundedCornerShape(14.dp)).background(Color.White).semantics { contentDescription = label }) {
                frame
                painting?.let { drawPainting(it) }
            }
        }
        Box(Modifier.offset(y = 2.dp).rotate(2f).size(width * 0.22f, 40.dp).background(Color(0xD9FFB74D)))
    }
}

/** Draws [ops] on [painting] again, a bit more at each [advance]. */
private class Replay(private val painting: Painting, private val ops: List<DrawOp>) {
    val weight = ops.sumOf { it.replayWeight() }.coerceAtLeast(1)
    private var done = 0
    private var next = 0 // the step being drawn
    private var point = 0 // and how far into it
    private var painter: StrokePainter? = null

    fun advance(to: Float) {
        val until = if (to >= 1f) Int.MAX_VALUE else (weight * to).toInt()
        while (next < ops.size && done < until) {
            val op = ops[next]
            if (op is StrokeOp) {
                val pen = painter ?: StrokePainter(painting, op.brush, op.ink, op.size, op.seed).also { painter = it }
                val n = op.points.size / 2
                while (point < n && done < until) {
                    pen.add(op.points[2 * point], op.points[2 * point + 1])
                    point++
                    done++
                }
                if (point < n) return
                pen.end()
            } else {
                painting.apply(op)
                done += op.replayWeight()
            }
            painter = null
            point = 0
            next++
        }
    }
}

@Composable
private fun PictureButton(@DrawableRes icon: Int, label: Int, hue: Ink, size: Dp, onClick: () -> Unit) =
    PictureButton(label, hue, size, onClick) { Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = it) }

/** [picture] gets the modifier that sizes it. */
@Composable
private fun PictureButton(label: Int, hue: Ink, size: Dp, onClick: () -> Unit, picture: @Composable (Modifier) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(size * if (size > 200.dp) 0.115f else 0.2f)
    val name = stringResource(label)
    Box(
        Modifier
            .squish(interaction)
            .size(size)
            .clip(shape)
            .background(Color(hue.look.light))
            .border(BorderStroke(min(8.dp, size * 0.05f), Color(hue.look.base)), shape)
            .clickable(interaction, LocalIndication.current, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        picture(Modifier.size(size * 0.65f))
    }
}
