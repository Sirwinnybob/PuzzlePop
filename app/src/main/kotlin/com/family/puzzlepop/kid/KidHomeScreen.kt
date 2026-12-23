package com.family.puzzlepop.kid

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.R
import com.family.puzzlepop.data.PhotoEntity
import com.family.puzzlepop.data.PuzzleEntity
import com.family.puzzlepop.draw.CrayonCircle
import com.family.puzzlepop.library.ThumbImage
import com.family.puzzlepop.ui.PopIns
import com.family.puzzlepop.ui.TappableMascot
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.isShortLandscape
import com.family.puzzlepop.ui.popIn
import com.family.puzzlepop.ui.rememberIdleSeconds
import com.family.puzzlepop.ui.rememberPopIns
import com.family.puzzlepop.ui.squish
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/** The cheerful palette for kid screens: (fill, border) pairs from res/values/icon_colors.xml. */
@Composable
internal fun kidPalette(): List<Pair<Color, Color>> = listOf(
    colorResource(R.color.icon_coral_light) to colorResource(R.color.icon_coral),
    colorResource(R.color.icon_sun_light) to colorResource(R.color.icon_sun),
    colorResource(R.color.icon_sky_light) to colorResource(R.color.icon_sky),
    colorResource(R.color.icon_leaf_light) to colorResource(R.color.icon_leaf),
    colorResource(R.color.icon_grape_light) to colorResource(R.color.icon_grape),
)

/**
 * Kid mode's home: big picture tiles with the newest unfinished puzzle as a large one, and (after a tap on a
 * picture) the [SizePicker]. No text to read. System Back does nothing here; the only way out is the grown-up
 * button, which unpins the screen and goes to the library.
 *
 * @param onOpenPuzzle opens a puzzle in kid play.
 * @param onLeave called after the gate was passed and kid mode has been switched off.
 * @param onDraw opens draw mode with a drawing to carry on with, or null for a new one.
 * @param startWith a photo to open the size picker for straight away (store screenshots).
 */
@Composable
fun KidHomeScreen(onOpenPuzzle: (String) -> Unit, onLeave: () -> Unit, onDraw: (String?) -> Unit, startWith: String? = null) {
    val context = LocalContext.current
    val container = (context.applicationContext as PuzzlePopApp).container
    val vm: KidHomeViewModel = viewModel(factory = KidHomeViewModel.factory(container))
    val ui by vm.ui.collectAsStateWithLifecycle()
    var pickedId by rememberSaveable { mutableStateOf(startWith) }
    val popIns = rememberPopIns()
    val scroll = rememberLazyListState() // kept while the size picker stands in for the tiles

    BackHandler {} // she can't back out of kid mode
    EnsureKidModeOn()
    LaunchedEffect(vm) { vm.created.collect { id -> pickedId = null; onOpenPuzzle(id) } }

    val palette = kidPalette()
    val short = isShortLandscape() // phone held sideways: slimmer strip and gaps so pictures get the height
    val side = if (short) 20.dp else 32.dp
    val strip = if (short) 72.dp else 88.dp
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colorResource(R.color.icon_sky_light), colorResource(R.color.icon_sun_light)))),
    ) {
        DriftingDots(palette, Modifier.fillMaxSize())
        val picked = ui.photos.firstOrNull { it.id == pickedId }
        if (picked == null) {
            KidTiles(
                ui = ui,
                vm = vm,
                palette = palette,
                popIns = popIns,
                scroll = scroll,
                side = side,
                strip = strip,
                onOpenPuzzle = onOpenPuzzle,
                onPick = { vm.reset(); pickedId = it.id },
                onDraw = onDraw,
            )
        } else {
            SizePicker(
                photo = picked,
                ui = ui,
                thumb = vm.thumbFile(picked),
                file = vm.photoFile(picked),
                onPick = { count -> vm.start(picked, count) },
                onBack = { if (!ui.creating) { pickedId = null; vm.reset() } },
            )
        }

        val exit = rememberKidExitController(onLeave)
        GrownUpButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = (strip - 64.dp) / 2, end = side)
                .grownUpChip(),
            onUnlocked = {},
            onHeld = { exit.request(alreadyGated = false) },
        )
        exit.Gate()
    }
}

/** The pale round backing that makes the 48 dp grown-up button a 64 dp circle on the kid screens. */
internal fun Modifier.grownUpChip(): Modifier = background(Color.White.copy(alpha = 0.55f), CircleShape).padding(8.dp)

/** The leaf green in [kidPalette]. */
private const val HERO_COLOUR = 3

/**
 * A tile after the big one: an unfinished [puzzle], a [drawing] to carry on with, a photo to make a puzzle from, or
 * (no [photo]) a new drawing.
 */
private class HomeTile(val photo: PhotoEntity?, val puzzle: PuzzleEntity?, val colour: Int, val drawing: Boolean = false) {
    val key: String = puzzle?.id ?: photo?.id ?: "new-drawing"
}

/** The purple in [kidPalette], for the "new drawing" tile. */
private const val DRAW_COLOUR = 4

/**
 * The tiles. Landscape puts the big unfinished puzzle on two columns by two rows with smaller ones beside it;
 * portrait gives it the full width. Row heights are chosen so that one more row peeks in at the bottom, which
 * tells her there is more to scroll to.
 */
@Composable
private fun KidTiles(
    ui: KidHomeUi,
    vm: KidHomeViewModel,
    palette: List<Pair<Color, Color>>,
    popIns: PopIns,
    scroll: LazyListState,
    side: Dp,
    strip: Dp,
    onOpenPuzzle: (String) -> Unit,
    onPick: (PhotoEntity) -> Unit,
    onDraw: (String?) -> Unit,
) {
    val short = isShortLandscape()
    val gap = if (short) 16.dp else 24.dp
    val peek = if (short) 48.dp else 80.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val start = insets.calculateStartPadding(dir)
        val end = insets.calculateEndPadding(dir)
        val width = maxWidth - start - end - side * 2
        val height = maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding()
        val landscape = maxWidth > maxHeight
        val columns = when {
            landscape -> if (short || width >= 900.dp) 4 else 3
            else -> if (width >= 540.dp) 3 else 2
        }
        val cell = (width - gap * (columns - 1)) / columns

        val hero = ui.inProgress.firstOrNull()
        // Puzzles carry on round the palette after the hero's green; photos start at coral.
        val tiles = (if (ui.drawingOn) listOf(HomeTile(null, null, DRAW_COLOUR, drawing = true)) else emptyList()) +
            ui.inProgress.drop(1).mapIndexed { i, it -> HomeTile(it.photo, it.puzzle, HERO_COLOUR + 1 + i) } +
            (ui.drawings.map { it to true } + ui.photos.map { it to false }).mapIndexed { i, (it, drawing) -> HomeTile(it, null, i, drawing) }
        var space = height - strip
        val wideHeroHeight = min(width * 0.75f, space * 0.5f)
        if (hero != null && !landscape) space -= wideHeroHeight + gap
        // At least two rows beside a landscape hero, so it is never taller than the screen.
        val minRows = if (hero != null && landscape) 2 else 1
        val rows = max(minRows, ((space - peek) / (cell + gap)).roundToInt())
        val rowHeight = min((space - peek) / rows - gap, cell * 1.15f)
        val beside = if (hero != null && landscape) tiles.take((columns - 2) * 2) else emptyList()

        @Composable
        fun tileRow(row: List<HomeTile>, first: Int) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { i, tile ->
                    key(tile.key) {
                        val index = first + i
                        val (fill, edge) = palette[tile.colour % palette.size]
                        KidTile(
                            fill = fill,
                            edge = edge,
                            a11y = stringResource(
                                when {
                                    tile.puzzle != null -> R.string.library_keep_playing
                                    tile.photo == null -> R.string.draw_new_a11y
                                    tile.drawing -> R.string.draw_open_a11y
                                    else -> R.string.kid_photo_a11y
                                },
                            ),
                            onClick = {
                                when {
                                    tile.puzzle != null -> onOpenPuzzle(tile.puzzle.id)
                                    tile.drawing || tile.photo == null -> onDraw(tile.photo?.id)
                                    else -> onPick(tile.photo)
                                }
                            },
                            modifier = Modifier.size(cell, rowHeight).popIn(popIns, tile.key, index),
                        ) {
                            val inside = Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp))
                            if (tile.photo == null) {
                                NewDrawing(inside)
                            } else {
                                ThumbImage(vm.thumbFile(tile.photo), inside)
                            }
                            val badge = Modifier.align(Alignment.BottomStart).padding(16.dp)
                            if (tile.puzzle != null) PlayCircle(if (short) 40.dp else 56.dp, badge)
                            else if (tile.drawing && tile.photo != null) CrayonCircle(if (short) 40.dp else 56.dp, badge)
                        }
                    }
                }
            }
        }

        LazyColumn(
            state = scroll,
            contentPadding = PaddingValues(
                start = start + side,
                end = end + side,
                top = insets.calculateTopPadding(),
                bottom = insets.calculateBottomPadding() + side,
            ),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                val name = stringResource(R.string.app_name)
                // The list's spacing follows the strip, so it is that much shorter itself.
                Box(Modifier.height(strip - gap).semantics { contentDescription = name; heading() }) {
                    val mascot = if (short) 44.dp else 64.dp
                    TappableMascot(R.drawable.ic_kid_mode, Modifier.offset(y = (strip - mascot) / 2).size(mascot))
                }
            }
            if (ui.loaded && ui.photos.isEmpty() && tiles.isEmpty()) {
                item(key = "empty") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                    ) {
                        Icon(iconPainter(R.drawable.ic_empty_library), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(160.dp))
                        Text(
                            stringResource(R.string.kid_home_empty),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = colorResource(R.color.icon_ink),
                        )
                    }
                }
            }
            if (hero != null) {
                item(key = "hero") {
                    val (fill, edge) = palette[HERO_COLOUR]
                    val heroWidth = if (landscape) cell * 2 + gap else width
                    val heroHeight = if (landscape) rowHeight * 2 + gap else wideHeroHeight
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        key(hero.puzzle.id) {
                            HeroTile(
                                thumb = vm.thumbFile(hero.photo),
                                file = vm.photoFile(hero.photo),
                                fill = fill,
                                edge = edge,
                                progress = hero.puzzle.placedCount / hero.puzzle.pieceCount.coerceAtLeast(1).toFloat(),
                                small = heroHeight < 240.dp,
                                onClick = { onOpenPuzzle(hero.puzzle.id) },
                                modifier = Modifier.size(heroWidth, heroHeight).popIn(popIns, hero.puzzle.id, 0),
                            )
                        }
                        if (beside.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                beside.chunked(columns - 2).forEachIndexed { r, row -> tileRow(row, 1 + r * (columns - 2)) }
                            }
                        }
                    }
                }
            }
            val heroCount = if (hero != null) 1 else 0
            itemsIndexed(tiles.drop(beside.size).chunked(columns), key = { _, row -> row.first().key }) { r, row ->
                tileRow(row, heroCount + beside.size + r * columns)
            }
        }
    }
}

/**
 * Kid mode stays on across restarts: marks it active (this screen can be reached by "always open in kid
 * mode" alone) and asks the system to pin the app if it is not pinned yet.
 */
@Composable
internal fun EnsureKidModeOn() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val settings = (context.applicationContext as PuzzlePopApp).container.settings
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { settings.setKidModeActive(true) }
    LifecycleResumeEffect(Unit) {
        if (activity != null) {
            scope.launch { if (!KidModeExit.pinSuppressed(settings)) ScreenPinning.ensurePinned(activity) }
        }
        onPauseOrDispose { }
    }
}

/** A big rounded picture with a thick coloured border; [content] is the picture and whatever lies on it. */
@Composable
internal fun KidTile(
    fill: Color,
    edge: Color,
    a11y: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    border: Dp = 8.dp,
    corner: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .squish(interaction)
            .clip(shape)
            .background(fill)
            .border(BorderStroke(border, edge), shape)
            .clickable(interaction, LocalIndication.current, onClick = onClick)
            .semantics { contentDescription = a11y },
        content = content,
    )
}

/** The newest unfinished puzzle: a large picture with a big play button and how far she has got. */
@Composable
private fun HeroTile(
    thumb: File,
    file: File,
    fill: Color,
    edge: Color,
    progress: Float,
    small: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KidTile(fill, edge, stringResource(R.string.library_keep_playing), onClick, modifier, border = 10.dp, corner = 40.dp) {
        SharpPhoto(thumb, file, Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(30.dp)), ContentScale.Crop)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(if (small) 18.dp else 34.dp),
        ) {
            PlayCircle(if (small) 64.dp else 104.dp)
            val bar = if (small) 18.dp else 28.dp
            Box(
                Modifier
                    .weight(1f)
                    .height(bar)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.75f))
                    .progressSemantics(progress),
            ) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(bar).background(edge, CircleShape))
            }
        }
    }
}

/** White paper with a rainbow and a crayon: draw something new. */
@Composable
private fun NewDrawing(modifier: Modifier) {
    BoxWithConstraints(modifier.background(Color.White)) {
        val side = min(maxWidth, maxHeight)
        Icon(iconPainter(R.drawable.ic_sort_color), null, Modifier.align(Alignment.Center).offset(x = side * -0.12f, y = side * 0.1f).size(side * 0.7f), Color.Unspecified)
        Icon(iconPainter(R.drawable.ic_crayon), null, Modifier.align(Alignment.Center).offset(x = side * 0.24f, y = side * -0.14f).size(side * 0.56f), Color.Unspecified)
    }
}

/** The white "keep playing" button; decoration only, the whole tile is the target. */
@Composable
private fun PlayCircle(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Icon(iconPainter(R.drawable.ic_play), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(size * 0.7f))
    }
}

private const val DOTS = 18
private const val DOT_ALPHA = 0.14f

/** Soft puzzle-coloured bubbles drifting slowly up behind the tiles; one Canvas, moved only by its draw. */
@Composable
internal fun DriftingDots(palette: List<Pair<Color, Color>>, modifier: Modifier) {
    val seconds = rememberIdleSeconds()
    // x, start height, size, rise speed and sway phase of each dot, all 0..1.
    val dots = remember { Random(7).let { r -> Array(DOTS) { FloatArray(5) { r.nextFloat() } } } }
    Canvas(modifier.graphicsLayer()) {
        val t = seconds.floatValue
        for (i in 0 until DOTS) {
            val d = dots[i]
            val radius = (14f + 34f * d[2]).dp.toPx()
            val span = size.height + 2 * radius
            val rise = (d[1] + t * (0.008f + 0.014f * d[3])) % 1f
            val x = d[0] * size.width + 14.dp.toPx() * sin(t * 0.4f + d[4] * 6.28f)
            drawCircle(palette[i % palette.size].second, radius, Offset(x, size.height + radius - rise * span), alpha = DOT_ALPHA)
        }
    }
}
