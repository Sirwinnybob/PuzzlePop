package com.family.puzzlepop.draw

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.times
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.draw.ColouringPage
import com.family.puzzlepop.kid.BackPill
import com.family.puzzlepop.kid.CountdownBadge
import com.family.puzzlepop.kid.DriftingDots
import com.family.puzzlepop.kid.EnsureKidModeOn
import com.family.puzzlepop.kid.GrownUpButton
import com.family.puzzlepop.kid.KidHomeViewModel
import com.family.puzzlepop.kid.KidTile
import com.family.puzzlepop.kid.PlayTimeKeeper.Status
import com.family.puzzlepop.kid.SizePicker
import com.family.puzzlepop.kid.grownUpChip
import com.family.puzzlepop.kid.kidPalette
import com.family.puzzlepop.kid.rememberKidExitController
import com.family.puzzlepop.kid.rememberKidTimeViewModel
import com.family.puzzlepop.library.ThumbImage
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.isShortLandscape
import com.family.puzzlepop.ui.popIn
import com.family.puzzlepop.ui.rememberPopIns

private val TABLE = Color(0xFFD3CBBE)
private val NIGHT_PAPER = Color(0xFF1A1433)

/**
 * Draw mode, part of kid mode: pick a paper, draw, and see the finished picture being drawn again; from there it can
 * become a puzzle. Nothing to read and nothing to lose: every drawing is kept in "My pictures" by itself.
 *
 * @param drawingId a drawing to carry on with, or null for a new one.
 * @param onOpenPuzzle opens the puzzle just made of a drawing, in kid play.
 * @param onLeave called after the grown-up gate was passed and kid mode has been switched off.
 */
@Composable
fun DrawScreen(drawingId: String?, onHome: () -> Unit, onOpenPuzzle: (String) -> Unit, onLeave: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as PuzzlePopApp).container
    val vm: DrawViewModel = viewModel(key = "draw", factory = DrawViewModel.factory(container, context, drawingId))
    val timeVm = rememberKidTimeViewModel()
    val timeStatus by timeVm.status.collectAsState()
    val napping by timeVm.napping.collectAsState()

    BackHandler {} // she can't back out of kid mode
    EnsureKidModeOn()
    // Drawing is play time like a puzzle is.
    LifecycleResumeEffect(vm) {
        timeVm.setPlaying(true)
        onPauseOrDispose { timeVm.setPlaying(false) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.save() }
    val covered = napping || timeStatus is Status.OnBreak || timeStatus is Status.DoneForToday
    LaunchedEffect(covered) { if (covered) vm.save() }

    val goHome = { vm.save(); onHome() }
    val session = vm.session
    val puzzlePhoto = vm.puzzlePhoto
    Box(Modifier.fillMaxSize()) {
        when {
            puzzlePhoto != null -> KidScreenFrame(onLeave) {
                val sizes: KidHomeViewModel = viewModel(factory = KidHomeViewModel.factory(container))
                val ui by sizes.ui.collectAsStateWithLifecycle()
                LaunchedEffect(sizes) { sizes.reset(); sizes.created.collect(onOpenPuzzle) }
                SizePicker(puzzlePhoto, ui, vm.thumbFile(puzzlePhoto), vm.photoFile(puzzlePhoto), onPick = { sizes.start(puzzlePhoto, it) }, onBack = { if (!ui.creating) vm.backFromSizes() })
            }
            vm.stage == DrawStage.PAPERS || session == null -> KidScreenFrame(onLeave) {
                if (vm.stage == DrawStage.PAPERS) PaperPicker(vm, goHome)
            }
            vm.stage == DrawStage.DRAW -> DrawBoard(vm, session, timeStatus, goHome)
            else -> KidScreenFrame(onLeave) { FinishedDrawing(vm, session, goHome) }
        }
        if (vm.busy) CircularProgressIndicator(Modifier.align(Alignment.Center).size(72.dp), color = colorResource(R.color.icon_grape), strokeWidth = 8.dp)
    }
}

/** The bright background of the kid screens, with the grown-up button in its corner. */
@Composable
private fun KidScreenFrame(onLeave: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val short = isShortLandscape()
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colorResource(R.color.icon_sky_light), colorResource(R.color.icon_sun_light)))),
    ) {
        DriftingDots(kidPalette(), Modifier.fillMaxSize())
        content()
        val exit = rememberKidExitController(onLeave)
        GrownUpButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = if (short) 4.dp else 12.dp, end = if (short) 20.dp else 32.dp)
                .grownUpChip(),
            onUnlocked = {},
            onHeld = { exit.request(alreadyGated = false) },
        )
        exit.Gate()
    }
}

/** The papers: white and night, the colouring pages, and her photos. */
@Composable
private fun PaperPicker(vm: DrawViewModel, onHome: () -> Unit) {
    val photos by vm.paperPhotos.collectAsStateWithLifecycle()
    val popIns = rememberPopIns()
    val short = isShortLandscape()
    val side = if (short) 20.dp else 32.dp
    val gap = if (short) 16.dp else 24.dp
    val palette = kidPalette()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val upright = maxHeight > maxWidth
        val columns = if (upright) 2 else 4
        val papers = listOf(PaperChoice.White, PaperChoice.Night) + ColouringPage.entries.map { PaperChoice.Page(it) } + photos.map { PaperChoice.Photo(it) }
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val strip = if (short) 72.dp else 100.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(side, insets.calculateTopPadding() + strip, side, insets.calculateBottomPadding() + side),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            itemsIndexed(
                papers,
                // Plain paper is what she'll want most: twice as wide.
                span = { i, _ -> GridItemSpan(if (i < 2 && !upright) 2 else 1) },
                key = { _, it -> if (it is PaperChoice.Photo) it.photo.id else it.toString() },
            ) { i, choice ->
                val (fill, edge) = palette[i % palette.size]
                val label = when (choice) {
                    PaperChoice.White -> stringResource(R.string.paper_white)
                    PaperChoice.Night -> stringResource(R.string.paper_night)
                    is PaperChoice.Page -> stringResource(R.string.paper_page_a11y, stringResource(choice.page.label))
                    is PaperChoice.Photo -> stringResource(R.string.paper_photo_a11y)
                }
                KidTile(
                    fill, edge, label,
                    onClick = { vm.pickPaper(choice, upright) },
                    modifier = Modifier.aspectRatio(if (i < 2 && !upright) (8f + gap / 100.dp) / 3f else 4f / 3f).popIn(popIns, "paper$i", i),
                ) {
                    val inside = Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp))
                    when (choice) {
                        PaperChoice.White -> Box(inside.background(Color.White), Alignment.Center) { Icon(iconPainter(R.drawable.ic_crayon), null, Modifier.fillMaxHeight(0.62f).aspectRatio(1f), Color.Unspecified) }
                        PaperChoice.Night -> Box(inside.background(NIGHT_PAPER), Alignment.Center) { Icon(iconPainter(R.drawable.ic_moon), null, Modifier.fillMaxHeight(0.62f).aspectRatio(1f), Color.Unspecified) }
                        is PaperChoice.Page -> androidx.compose.foundation.Image(painterResource(choice.page.drawable), null, inside.background(Color.White), contentScale = ContentScale.Crop)
                        is PaperChoice.Photo -> {
                            ThumbImage(vm.thumbFile(choice.photo), inside)
                            CrayonCircle(if (short) 40.dp else 56.dp, Modifier.align(Alignment.BottomStart).padding(16.dp))
                        }
                    }
                }
            }
        }
        Box(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).height(strip).padding(horizontal = side),
            contentAlignment = Alignment.CenterStart,
        ) { BackPill(if (short) 56.dp else 72.dp, onHome) }
    }
}

/** The white badge that says "draw on this"; decoration only, the whole tile is the target. */
@Composable
internal fun CrayonCircle(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).shadow(3.dp, CircleShape).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Icon(iconPainter(R.drawable.ic_crayon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(size * 0.72f))
    }
}

/**
 * The drawing table: the paper as big as it gets, tools on one side, colours on the other and three buttons on top.
 * On an upright screen tools and colours go under the paper; on a phone held sideways everything stands in columns.
 */
@Composable
private fun DrawBoard(vm: DrawViewModel, session: DrawingSession, timeStatus: Status, onHome: () -> Unit) {
    val home = stringResource(R.string.kid_my_pictures)
    val paper = session.painting.paper

    @Composable
    fun Sheet(modifier: Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = min(maxWidth, maxHeight * (paper.width / paper.height.toFloat()))
        PaperCanvas(vm, session, Modifier.size(w, w * (paper.height / paper.width.toFloat())).shadow(5.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)))
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(TABLE).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
        val w = maxWidth
        val h = maxHeight
        when {
            w > h && h < 500.dp -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTray(vm, 1, Modifier.width(min(72.dp, h / 6)).fillMaxHeight())
                Sheet(Modifier.weight(1f).fillMaxHeight())
                ColourTray(vm, 2, Modifier.width(min(132.dp, h / 3)).fillMaxHeight())
                Column(Modifier.fillMaxHeight(), Arrangement.SpaceBetween) {
                    BoardButton(R.drawable.ic_gallery, home, onHome, Modifier.size(64.dp))
                    ActionButtons(vm, across = false, width = 64.dp, height = 60.dp, tick = 96.dp)
                }
            }
            w > h -> {
                // Sized for the family's 1400 x 876 dp tablet, about 2 cm a button, and shrunk for smaller ones.
                val k = minOf(1.15f, w / 1384.dp, h / 860.dp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp * k)) {
                    Box(Modifier.fillMaxWidth().height(88.dp * k)) {
                        BackPill(72.dp * k.coerceAtLeast(0.8f), onHome)
                        ActionsRow(vm, k, Modifier.align(Alignment.TopEnd))
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp * k)) {
                        ToolTray(vm, 1, Modifier.width(126.dp * k).fillMaxHeight())
                        Sheet(Modifier.weight(1f).fillMaxHeight())
                        ColourTray(vm, 2, Modifier.width(226.dp * k).fillMaxHeight())
                    }
                }
            }
            else -> {
                val k = minOf(1f, w / 784.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().height(88.dp * k.coerceAtLeast(0.7f))) {
                        BoardButton(R.drawable.ic_gallery, home, onHome, Modifier.size(88.dp * k.coerceAtLeast(0.7f)))
                        ActionsRow(vm, k.coerceAtLeast(0.7f), Modifier.align(Alignment.TopEnd))
                    }
                    Sheet(Modifier.weight(1f).fillMaxWidth())
                    ColourTray(vm, 6, Modifier.fillMaxWidth().height(min(w / 6 * 2, h * 0.2f)))
                    ToolTray(vm, 7, Modifier.fillMaxWidth().height(w / 7 + 6.dp))
                }
            }
        }
        CountdownBadge(timeStatus, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ActionsRow(vm: DrawViewModel, k: Float, modifier: Modifier) = Box(modifier) {
    ActionButtons(vm, across = true, width = 100.dp * k, height = 88.dp * k, tick = if (k < 0.75f) 100.dp * k * 1.3f else 226.dp * k)
}
