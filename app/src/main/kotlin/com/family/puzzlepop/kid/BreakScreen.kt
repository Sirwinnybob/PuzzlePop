package com.family.puzzlepop.kid

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.FloatState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.settings.KidSettings
import com.family.puzzlepop.ui.isShortLandscape
import com.family.puzzlepop.ui.popOnChange
import com.family.puzzlepop.R
import com.family.puzzlepop.play.formatElapsed
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import com.family.puzzlepop.ui.drawStar
import com.family.puzzlepop.ui.idleBob
import com.family.puzzlepop.ui.rememberIdleSeconds
import kotlin.math.sin
import kotlin.random.Random
import com.family.puzzlepop.ui.iconPainter

/** A countdown shown to a child: whole seconds, rounded up, as m:ss. */
internal fun formatCountdown(ms: Long): String = formatElapsed(((ms.coerceAtLeast(0) + 999) / 1000) * 1000)

/**
 * The calm full-screen break: a sleepy moon in a ring that empties as the break passes, and stars that light up
 * one by one, so a child can see how long is left without reading. It covers whatever is below and swallows
 * every touch; only the grown-up button works.
 */
@Composable
fun BreakScreen(
    endsAtEpochMs: Long,
    now: StateFlow<Long>,
    onAddTime: (Int) -> Unit,
    onEndBreak: () -> Unit,
    onLeaveKidMode: () -> Unit,
) {
    val nowEpochMs by now.collectAsState() // collected here so only this screen recomposes each second
    val context = LocalContext.current
    val settingsFlow = remember { (context.applicationContext as PuzzlePopApp).container.settings.kidSettings }
    val settings by settingsFlow.collectAsState(initial = KidSettings())
    val progress = breakProgress(endsAtEpochMs, nowEpochMs, settings.breakMin)
    val short = isShortLandscape()
    SkyFrame(
        gradient = listOf(colorResource(R.color.icon_grape_light), colorResource(R.color.icon_sky_light)),
        onAddTime = onAddTime,
        onEndBreak = onEndBreak,
        onLeaveKidMode = onLeaveKidMode,
    ) { seconds ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val words: @Composable (Dp) -> Unit = { width ->
                TimeTitle(stringResource(R.string.time_break_title), if (short) 34.sp else 46.sp)
                BreakStars(progress.starsLit, min(64.dp, (width - STAR_GAP * (BREAK_STARS - 1)) / BREAK_STARS))
                Text(
                    stringResource(R.string.time_break_back, formatCountdown(endsAtEpochMs - nowEpochMs)),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = colorResource(R.color.icon_ink),
                )
            }
            if (short) {
                val ring = min(maxHeight - 32.dp, maxWidth * 0.4f)
                val beside = maxWidth - ring - 80.dp
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    MoonRing(progress.fractionLeft, seconds, ring)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.widthIn(max = beside),
                    ) { words(beside) }
                }
            } else {
                // Room under the ring for the title, stars and time.
                val ring = min(min(432.dp, maxWidth - 64.dp), max(240.dp, maxHeight - 260.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                ) {
                    MoonRing(progress.fractionLeft, seconds, ring)
                    words(this@BoxWithConstraints.maxWidth - 48.dp)
                }
            }
        }
    }
}

/** The moon inside a ring showing the [fractionLeft] of the break, clockwise from the top. */
@Composable
private fun MoonRing(fractionLeft: Float, seconds: FloatState, size: Dp) {
    val color = colorResource(R.color.icon_grape)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = this.size.width * 28f / 432f
            val inset = this.size.width * 20f / 432f
            val arc = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            drawCircle(Color.White, radius = arc.width / 2, alpha = 0.65f, style = Stroke(width))
            drawArc(color, -90f, 360f * fractionLeft, useCenter = false, topLeft = Offset(inset, inset), size = arc, style = Stroke(width, cap = StrokeCap.Round))
        }
        SleepyMoon(seconds, size * (260f / 432f))
    }
}

@Composable
private fun SleepyMoon(seconds: FloatState, size: Dp) {
    Icon(
        iconPainter(R.drawable.ic_moon),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = Modifier.size(size).idleBob(periodSeconds = 5.2f).sleepyZs { seconds.floatValue },
    )
}

/** [BREAK_STARS] outlined stars, the first [lit] of them gold; each pops as it lights. */
@Composable
private fun BreakStars(lit: Int, size: Dp) {
    val label = stringResource(R.string.kid_break_stars_a11y, lit, BREAK_STARS)
    val gold = colorResource(R.color.icon_sun)
    val goldEdge = colorResource(R.color.icon_sun_dark)
    val path = remember { PathParser().parsePathString(STAR_PATH).toPath() }
    Row(horizontalArrangement = Arrangement.spacedBy(STAR_GAP), modifier = Modifier.semantics { contentDescription = label }) {
        for (i in 0 until BREAK_STARS) {
            val on = i < lit
            Canvas(Modifier.size(size).popOnChange(on)) {
                scale(this.size.width / 40f, pivot = Offset.Zero) {
                    drawPath(path, if (on) gold else Color.White.copy(alpha = 0.6f))
                    drawPath(path, if (on) goldEdge else STAR_OFF_EDGE, style = Stroke(2f, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
private fun TimeTitle(text: String, size: TextUnit = 46.sp) {
    Text(
        text,
        fontSize = size,
        lineHeight = size * 1.15f,
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        color = colorResource(R.color.icon_grape_dark),
    )
}

/** A [SkyFrame] with the sleeping moon, a [title] and maybe a [subtitle]; used by [DoneForTodayScreen]. */
@Composable
internal fun TimeScreenFrame(
    gradient: List<Color>,
    title: String,
    subtitle: String?,
    onAddTime: (Int) -> Unit,
    onEndBreak: (() -> Unit)?,
    onLeaveKidMode: () -> Unit,
) {
    SkyFrame(gradient, onAddTime, onEndBreak, onLeaveKidMode) { seconds ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 24.dp),
        ) {
            SleepyMoon(seconds, 240.dp)
            TimeTitle(title)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = colorResource(R.color.icon_ink),
                )
            }
        }
    }
}

/**
 * Shared by the break and done screens: the starry sky, the grown-up button and its options.
 * [onEndBreak] null hides "End break". [content] gets the idle clock.
 */
@Composable
private fun SkyFrame(
    gradient: List<Color>,
    onAddTime: (Int) -> Unit,
    onEndBreak: (() -> Unit)?,
    onLeaveKidMode: () -> Unit,
    content: @Composable (seconds: FloatState) -> Unit,
) {
    BackHandler {}
    val seconds = rememberIdleSeconds()
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradient))
            // Being a pointer-input node on top is enough: nothing underneath receives touches.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        TwinklingStars({ seconds.floatValue }, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content(seconds) }
        var options by remember { mutableStateOf(false) }
        GrownUpButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 12.dp, end = if (isShortLandscape()) 20.dp else 32.dp)
                .grownUpChip(),
            onUnlocked = { options = true },
        )
        if (options) {
            GrownUpOptionsDialog(
                onDismiss = { options = false },
                onAddTime = { options = false; onAddTime(10) },
                onEndBreak = onEndBreak?.let { f -> { options = false; f() } },
                onLeaveKidMode = { options = false; onLeaveKidMode() },
            )
        }
    }
}

private val STAR_GAP = 14.dp
private val STAR_OFF_EDGE = Color(0xFFA98FD8)
private const val STAR_PATH = "M20 3 L25 14 L37 15 L28 23 L31 35 L20 29 L9 35 L12 23 L3 15 L15 14 Z"
private const val STARS = 14
private const val ZS = 3
private const val Z_LIFE_S = 6f

/** A few soft stars that slowly brighten and dim. */
@Composable
private fun TwinklingStars(seconds: () -> Float, modifier: Modifier) {
    // x, y, size and twinkle phase of each star, all 0..1.
    val stars = remember { Random(3).let { r -> Array(STARS) { FloatArray(4) { r.nextFloat() } } } }
    val path = remember { Path() }
    Canvas(modifier.graphicsLayer()) {
        val t = seconds()
        for (s in stars) {
            val glow = 0.5f + 0.5f * sin(t * 0.9f + s[3] * 6.28f)
            drawStar(path, Offset(s[0] * size.width, s[1] * size.height), (6f + 8f * s[2]).dp.toPx(), Color.White, 0.25f + 0.45f * glow)
        }
    }
}

/** Small "z"s drifting up and away from the sleeping moon. */
@Composable
private fun Modifier.sleepyZs(seconds: () -> Float): Modifier {
    val color = colorResource(R.color.icon_grape_dark)
    return drawWithContent {
        drawContent()
        for (k in 0 until ZS) {
            val age = (seconds() / Z_LIFE_S + k.toFloat() / ZS) % 1f
            val side = size.width * (0.05f + 0.06f * age)
            val x = size.width * (0.72f + 0.25f * age) + 6.dp.toPx() * sin(age * 9f)
            val y = size.height * (0.3f - 0.3f * age)
            val alpha = 0.35f * sin(age * 3.14f)
            val w = 3.dp.toPx()
            drawLine(color, Offset(x, y), Offset(x + side, y), w, StrokeCap.Round, alpha = alpha)
            drawLine(color, Offset(x + side, y), Offset(x, y + side), w, StrokeCap.Round, alpha = alpha)
            drawLine(color, Offset(x, y + side), Offset(x + side, y + side), w, StrokeCap.Round, alpha = alpha)
        }
    }
}

/** What a grown-up can do after unlocking on the break / done screens. */
@Composable
private fun GrownUpOptionsDialog(
    onDismiss: () -> Unit,
    onAddTime: () -> Unit,
    onEndBreak: (() -> Unit)?,
    onLeaveKidMode: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.time_options_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OptionButton(R.drawable.ic_add_time, stringResource(R.string.time_add_10), onAddTime, primary = true)
                if (onEndBreak != null) OptionButton(R.drawable.ic_play, stringResource(R.string.time_end_break), onEndBreak)
                OptionButton(R.drawable.ic_kid_mode, stringResource(R.string.time_leave_kid), onLeaveKidMode)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.grownup_close), fontSize = 18.sp)
            }
        },
    )
}

@Composable
private fun OptionButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit, primary: Boolean = false) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
    val m = Modifier.fillMaxWidth().heightIn(min = 60.dp)
    if (primary) Button(onClick = onClick, modifier = m) { content() } else FilledTonalButton(onClick = onClick, modifier = m) { content() }
}
