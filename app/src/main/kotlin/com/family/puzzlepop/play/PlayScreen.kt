package com.family.puzzlepop.play

import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.systemBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.family.puzzlepop.ui.isDesktop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.family.puzzlepop.BuildConfig
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.engine.options.PeekMode
import com.family.puzzlepop.R
import com.family.puzzlepop.kid.EnsureKidModeOn
import com.family.puzzlepop.kid.PlayTimeKeeper.Status
import com.family.puzzlepop.kid.rememberKidTimeViewModel
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.TransformOrigin
import com.family.puzzlepop.ui.PopIns
import com.family.puzzlepop.ui.LocalIconStyle
import com.family.puzzlepop.ui.IconStyle
import androidx.compose.material3.LocalContentColor
import com.family.puzzlepop.ui.popIn
import com.family.puzzlepop.ui.squish
import kotlin.math.PI
import kotlin.math.sin
import com.family.puzzlepop.ui.iconPainter

/** @param kid kid mode: a few big buttons (My pictures, the picture to peek at), toddler snapping, no tray, Back does nothing. */
@Composable
fun PlayScreen(
    puzzleId: String,
    onHome: () -> Unit,
    onPlayAgain: (String) -> Unit,
    onNewPhoto: () -> Unit,
    kid: Boolean = false,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as PuzzlePopApp).container
    val vm: PlayViewModel = viewModel(
        key = "play-$puzzleId-$kid",
        factory = PlayViewModel.factory(puzzleId, container, context, kid),
    )
    val ui by vm.ui.collectAsState()
    val peeking = rememberUpdatedState(ui.peeking)
    val opts by vm.options.collectAsState()
    val peeksLeft by vm.peeksLeft.collectAsState()
    val boxShown by vm.boxShown.collectAsState()
    val boxPos by vm.boxPos.collectAsState()
    val boxScale by vm.boxScale.collectAsState()
    // The finish show plays once: turning the tablet afterwards doesn't start it again (it would be silent).
    var showPlayed by rememberSaveable { mutableStateOf(false) }
    val finishShow = remember(ui.celebrate) {
        if (!ui.celebrate || showPlayed) null else if (ui.bigParty) FinishShow.BIG else FinishShow.SIMPLE
    }
    LaunchedEffect(finishShow) { if (finishShow != null) showPlayed = true }

    val timeVm = rememberKidTimeViewModel()
    val timeStatus by timeVm.status.collectAsState()
    // Kid time: counts only while this kid puzzle is on screen and resumed.
    LifecycleResumeEffect(vm) {
        vm.onResume()
        if (kid) timeVm.setPlaying(true)
        onPauseOrDispose {
            vm.onPause()
            if (kid) timeVm.setPlaying(false)
        }
    }
    if (kid) {
        LaunchedEffect(ui.placed, ui.total, ui.rendered != null, ui.complete) {
            // A finished puzzle reports nothing, so its last-piece celebration is not cut short by a break.
            if (ui.rendered != null && !ui.complete) timeVm.piecesLeft(ui.total - ui.placed)
        }
        val activity = LocalActivity.current
        // Leaving the puzzle: forget its piece count (not on rotation, which also disposes this screen).
        DisposableEffect(Unit) { onDispose { if (activity?.isChangingConfigurations != true) timeVm.piecesLeft(Int.MAX_VALUE) } }
        // A finished puzzle may be enjoyed for a while; then (or as soon as she leaves it) 0 pieces left is
        // reported so a limit that was waiting for the finish takes effect.
        LaunchedEffect(ui.complete) {
            if (ui.complete) {
                delay(FINISHED_CARD_MS)
                timeVm.piecesLeft(0)
            }
        }
        val breakNow = timeStatus is Status.OnBreak || timeStatus is Status.DoneForToday
        val napNow by timeVm.napping.collectAsState()
        LaunchedEffect(napNow) { if (napNow) vm.saveNow() } // the screen is going black for a while: save first
        LaunchedEffect(breakNow) { if (breakNow) vm.saveNow() } // the break screen covers the puzzle: save first
    }
    // The helper's timer must not run (and a hint comes down) while a nap or break screen, or the done card, covers the puzzle.
    val napping by timeVm.napping.collectAsState()
    val helperHold = ui.complete || (kid && (napping || timeStatus is Status.OnBreak || timeStatus is Status.DoneForToday))
    LaunchedEffect(helperHold) { vm.setHelperPaused(helperHold) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onStop() }
    val leaveFinished = { if (kid && ui.complete) timeVm.piecesLeft(0) }
    val currentLeaveFinished by rememberUpdatedState(leaveFinished)
    LaunchedEffect(vm) { vm.newPuzzle.collect { currentLeaveFinished(); onPlayAgain(it) } }
    val goHome = {
        traced("Home.click") {
            vm.saveIfChanged()
            leaveFinished()
            onHome()
        }
    }
    if (kid) {
        BackHandler {} // she can't back out of kid mode
        EnsureKidModeOn()
    } else {
        BackHandler(onBack = goHome)
    }

    val rendered = ui.rendered
    val desktop = remember { isDesktop(context) }
    val zoom = remember { CanvasZoom() }
    val onPeek = { on: Boolean -> if (!on) vm.setPeek(false) else if (vm.tryPeek()) vm.setPeek(true) }
    // Keyboard shortcuts (any device with a keyboard). Kid mode has none, so banging on keys does nothing.
    val keys = remember { FocusRequester() }
    val playing = rendered != null && !ui.complete
    LaunchedEffect(playing) { if (!kid && playing) keys.requestFocus() }
    fun onKey(e: KeyEvent): Boolean {
        if (kid || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return false
        val down = e.type == KeyEventType.KeyDown
        val first = down && e.nativeKeyEvent.repeatCount == 0
        if (e.key == Key.Escape) {
            if (first) goHome()
            return true
        }
        if (!playing) return false
        when (e.key) {
            Key.Spacebar -> if (opts.peek == PeekMode.NEVER) return false else if (first) onPeek(true) else if (!down) onPeek(false)
            Key.H -> if (first && opts.hintButton) vm.requestHint()
            Key.B -> if (first) { if (boxShown) vm.hideBox() else vm.showBox() }
            Key.T -> if (first && opts.showTray) vm.setTrayCollapsed(!vm.trayCollapsed.value)
            Key.Plus, Key.Equals, Key.NumPadAdd -> if (down) zoom.by(ZOOM_STEP)
            Key.Minus, Key.NumPadSubtract -> if (down) zoom.by(1 / ZOOM_STEP)
            Key.Zero, Key.NumPad0 -> if (first) zoom.fit()
            else -> return false
        }
        return true
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            // Preview: Space must peek even when a button that was clicked still has the focus.
            .onPreviewKeyEvent(::onKey).focusRequester(keys).focusable(),
    ) {
        val place = controlsPlace(maxWidth, maxHeight, desktop, kid)
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val space = controlsSpace(place, kid, card = boxShown)
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val insets = with(density) {
            Edges(
                space.left.toPx() + bars.getLeft(this, direction), space.top.toPx() + bars.getTop(this),
                space.right.toPx() + bars.getRight(this, direction), space.bottom.toPx() + bars.getBottom(this),
            )
        }
        when {
            ui.missing -> MissingPuzzle(onHome = onHome)
            rendered == null -> LoadingPuzzle(ui.loading ?: 0f)
            else -> PuzzleCanvas(
                vm, rendered, peeking = { peeking.value }, modifier = Modifier.fillMaxSize(),
                showTray = opts.showTray && !ui.complete, kid = kid, insets = insets, place = place, finish = finishShow, zoom = zoom,
            )
        }
        if (rendered != null && boxShown && !kid && !ui.complete) {
            // Kept clear of the buttons (its default corner is just below or beside Home).
            val own = controlsSpace(place, kid = false, card = false)
            BoxPicture(
                image = rendered.ghost,
                pos = boxPos?.let { Offset(it.x, it.y) },
                movable = opts.boxMovable,
                onMove = { vm.moveBox(it.x, it.y) },
                scale = boxScale,
                onResize = { k, at -> vm.resizeBox(k, at.x, at.y) },
                onHide = vm::hideBox,
                space = PaddingValues(own.left, own.top, own.right, own.bottom) + bars.asPaddingValues(),
            )
        }
        // The finished picture gets the screen to itself: the tools step aside for the "You did it!" card.
        if (!ui.missing) AnimatedVisibility(visible = !ui.complete, enter = fadeIn(), exit = fadeOut()) {
            val state = ControlsState(
                ready = rendered != null,
                placed = ui.placed,
                total = ui.total,
                onHome = goHome,
                onPeek = onPeek,
                picture = rendered?.ghost?.takeIf { opts.peek != PeekMode.NEVER },
                timeStatus = timeStatus,
                hintShown = opts.hintButton,
                onHint = vm::requestHint,
                peekHidden = opts.peek == PeekMode.NEVER,
                peeksLeft = peeksLeft,
                boxShown = boxShown,
                onBox = { if (boxShown) vm.hideBox() else vm.showBox() },
                timerShown = opts.timer,
                timerRunning = !ui.complete,
                elapsedNow = vm::elapsedNow,
                onDebugSolve = if (BuildConfig.DEBUG) vm::debugSolveStep else null,
                zoom = zoom,
            )
            if (kid) KidControls(state, place, Modifier.windowInsetsPadding(bars))
            else GrownUpControls(state, place, this@BoxWithConstraints.maxWidth, Modifier.windowInsetsPadding(bars))
        }
        if (kid && rendered != null && !ui.complete) {
            MilestoneCheer(ui.placed, ui.total, Modifier.align(Alignment.BottomCenter))
        }
        if (ui.complete && rendered != null) {
            when (finishShow) {
                FinishShow.BIG -> Celebration(Modifier.fillMaxSize())
                FinishShow.SIMPLE -> Confetti(Modifier.fillMaxSize(), startMs = (CHIME_LAND_S * 1000).toLong())
                null -> Unit
            }
            var showCard by remember { mutableStateOf(finishShow == null) }
            LaunchedEffect(Unit) {
                delay(finishShow?.cardAtMs ?: 0) // first a good look at the picture; the card comes with the big chord
                showCard = true
            }
            DoneOverlay(
                visible = showCard,
                side = place.cardBeside,
                elapsedMs = ui.elapsedMs,
                moves = ui.moves,
                newBest = ui.newBest,
                creatingAgain = ui.creatingAgain,
                againFailed = ui.againFailed,
                onPlayAgain = vm::playAgain,
                onNewPhoto = { leaveFinished(); onNewPhoto() },
                onHome = goHome,
                kid = kid,
            )
        }
    }
}

@Composable
private fun LoadingPuzzle(progress: Float) {
    val hop by rememberInfiniteTransition(label = "loading").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
        label = "hop",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize(),
    ) {
        Icon(
            iconPainter(R.drawable.ic_puzzle_piece),
            contentDescription = stringResource(R.string.cd_loading_puzzle),
            tint = Color.Unspecified,
            modifier = Modifier.size(96.dp).graphicsLayer {
                val height = sin(hop * PI.toFloat())
                // Squashed flat where it lands, a little stretched in the air.
                val squash = (1f - height / 0.3f).coerceAtLeast(0f)
                transformOrigin = TransformOrigin(0.5f, 1f)
                translationY = -48.dp.toPx() * height
                scaleX = 1f + 0.2f * squash - 0.06f * height
                scaleY = 1f - 0.2f * squash + 0.08f * height
            },
        )
        Text(stringResource(R.string.play_loading), style = MaterialTheme.typography.headlineSmall)
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.width(320.dp))
    }
}

@Composable
private fun MissingPuzzle(onHome: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(24.dp),
    ) {
        Icon(
            iconPainter(R.drawable.ic_peek_hidden),
            contentDescription = stringResource(R.string.cd_puzzle_hiding),
            tint = Color.Unspecified,
            modifier = Modifier.size(96.dp),
        )
        Text(
            stringResource(R.string.play_missing),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onHome, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(R.string.play_home), fontSize = 18.sp)
        }
    }
}

/**
 * The "You did it!" card, docked at the bottom so the finished picture stays visible above it, or with [side]
 * (a phone held sideways) at the right, beside the picture.
 */
@Composable
private fun DoneOverlay(
    visible: Boolean,
    side: Boolean,
    elapsedMs: Long,
    moves: Int,
    newBest: Boolean,
    creatingAgain: Boolean,
    againFailed: Boolean,
    onPlayAgain: () -> Unit,
    onNewPhoto: () -> Unit,
    onHome: () -> Unit,
    kid: Boolean,
) {
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).padding(if (side) 12.dp else 16.dp),
        contentAlignment = if (side) Alignment.CenterEnd else Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it / 2 } + scaleIn(initialScale = 0.9f),
        ) {
            DoneCard(side, elapsedMs, moves, newBest, creatingAgain, againFailed, onPlayAgain, onNewPhoto, onHome, kid)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoneCard(
    side: Boolean,
    elapsedMs: Long,
    moves: Int,
    newBest: Boolean,
    creatingAgain: Boolean,
    againFailed: Boolean,
    onPlayAgain: () -> Unit,
    onNewPhoto: () -> Unit,
    onHome: () -> Unit,
    kid: Boolean,
) {
    Card(
        shape = RoundedCornerShape(32.dp),
        modifier = if (side) Modifier.width((DONE_CARD_SIDE_W_DP - 24f).dp) else Modifier,
        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        // Title and time sit above the buttons; the buttons wrap onto a second line when the card is narrow.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = if (side) 20.dp else 28.dp, vertical = if (side) 12.dp else 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val shake = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(300) // once the card has arrived
                    shake.animateTo(1f, tween(1200, easing = LinearEasing))
                }
                Image(
                    iconPainter(R.drawable.ic_celebrate),
                    contentDescription = stringResource(R.string.cd_celebrate),
                    modifier = Modifier.size(if (side) 44.dp else 56.dp).graphicsLayer {
                        val t = shake.value
                        rotationZ = 18f * (1f - t) * sin(t * 6 * PI.toFloat())
                    },
                )
                Column {
                    Text(
                        stringResource(R.string.play_done_title),
                        style = if (side) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (againFailed) {
                        Text(
                            stringResource(R.string.play_again_failed),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.widthIn(max = 260.dp),
                        )
                    } else if (!kid) {
                        Text(
                            stringResource(R.string.play_done_time, formatElapsed(elapsedMs)) + "  ·  " +
                                stringResource(R.string.play_done_moves, moves),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (newBest) {
                            val trophy = remember { PopIns() }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(iconPainter(R.drawable.ic_trophy), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.popIn(trophy, "trophy", 8).size(28.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(R.string.play_new_best),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
            }
            // Beside the picture the buttons stack, each as wide as the card.
            val wide = if (side) Modifier.fillMaxWidth() else Modifier
            val high = if (side) 52.dp else 64.dp
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val again = remember { MutableInteractionSource() }
                val pictures = remember { MutableInteractionSource() }
                val newPhoto = remember { MutableInteractionSource() }
                val home = remember { MutableInteractionSource() }
                Button(onClick = onPlayAgain, enabled = !creatingAgain, interactionSource = again, modifier = Modifier.squish(again).heightIn(min = high).then(wide)) {
                    // The flat arrow is one colour, which the filled button would swallow: it takes the text's colour.
                    val tint = if (LocalIconStyle.current == IconStyle.GROWN_UP) LocalContentColor.current else Color.Unspecified
                    IconLabel(R.drawable.ic_play_again, stringResource(R.string.play_again), 20.sp, tint = tint)
                }
                if (kid) {
                    // Kid mode: only "again" and "My pictures"; no time, no new-photo step.
                    FilledTonalButton(onClick = onHome, interactionSource = pictures, modifier = Modifier.squish(pictures).heightIn(min = if (side) 64.dp else 72.dp).then(wide)) {
                        IconLabel(R.drawable.ic_gallery, stringResource(R.string.kid_my_pictures), 24.sp)
                    }
                } else {
                    FilledTonalButton(onClick = onNewPhoto, interactionSource = newPhoto, modifier = Modifier.squish(newPhoto).heightIn(min = high).then(wide)) {
                        IconLabel(R.drawable.ic_new_photo, stringResource(R.string.play_new_photo), 20.sp)
                    }
                    FilledTonalButton(onClick = onHome, interactionSource = home, modifier = Modifier.squish(home).heightIn(min = high).then(wide)) {
                        IconLabel(R.drawable.ic_home, stringResource(R.string.play_home), 20.sp)
                    }
                }
            }
        }
    }
}

/** "m:ss", or "h:mm:ss" from an hour on. */
internal fun formatElapsed(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** How long a finished kid puzzle may sit on its "You did it" card before a waiting limit applies. */
private const val FINISHED_CARD_MS = 20_000L
