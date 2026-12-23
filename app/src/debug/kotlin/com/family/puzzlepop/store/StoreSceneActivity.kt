package com.family.puzzlepop.store

import android.net.Uri
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.family.puzzlepop.AppContainer
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.data.PhotoEntity
import com.family.puzzlepop.draw.DrawScreen
import com.family.puzzlepop.draw.DrawViewModel
import com.family.puzzlepop.draw.DrawingRef
import com.family.puzzlepop.draw.Painting
import com.family.puzzlepop.draw.paperArt
import com.family.puzzlepop.engine.PieceStyle
import com.family.puzzlepop.engine.PuzzleGenerator
import com.family.puzzlepop.engine.PuzzleSpec
import com.family.puzzlepop.engine.game.PuzzleGame
import com.family.puzzlepop.engine.options.PlayOptions
import com.family.puzzlepop.engine.options.Preset
import com.family.puzzlepop.engine.options.Presets
import com.family.puzzlepop.engine.options.RotationMode
import com.family.puzzlepop.kid.BreakScreen
import com.family.puzzlepop.kid.KidHomeScreen
import com.family.puzzlepop.library.LibraryScreen
import com.family.puzzlepop.nav.AppNavHost
import com.family.puzzlepop.newpuzzle.NewPuzzleSheet
import com.family.puzzlepop.newpuzzle.NewPuzzleViewModel
import com.family.puzzlepop.play.PlayScreen
import com.family.puzzlepop.play.PlayViewModel
import com.family.puzzlepop.play.tableFor
import com.family.puzzlepop.settings.GrownUpSettingsScreen
import com.family.puzzlepop.ui.IconStyle
import com.family.puzzlepop.ui.LocalIconStyle
import com.family.puzzlepop.ui.StatusBarIcons
import com.family.puzzlepop.ui.theme.PuzzlePopTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * One screen of the app with sample puzzles in it, for the Play listing (tools/store_screenshots.py runs it):
 * `am start -S -n <package>/com.family.puzzlepop.store.StoreSceneActivity --es scene play`.
 *
 * The scenes "kid_draw", "kid_papers" and "kid_drawn" are draw mode; "app" is the whole app, starting in kid mode with
 * PIN 1234 but without pinning the screen, for trying things out by hand.
 *
 * For checking by hand it also takes `--ez grown_up_icons true` and `--es turning QUARTER` (or ANY), and
 * `--ez drawings true` for drawings in the library, `--ez sideways true` to lie on its side however the tablet is held.
 *
 * It empties the library and fills it with the pictures in files/store/ (named NN-name.jpg, first = newest), so
 * it is only for an emulator. "ready <scene>" goes to the log when the screen is up.
 */
class StoreSceneActivity : FragmentActivity() {
    private val container: AppContainer get() = (application as PuzzlePopApp).container

    /** Kid screens pin the app; the system's question about that would cover the picture. */
    override fun startLockTask() = Unit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(null)
        enableEdgeToEdge()
        if (intent.getBooleanExtra("sideways", false)) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        val scene = intent.getStringExtra("scene") ?: "library"
        lifecycleScope.launch {
            val photos = fillLibrary()
            fun photo(name: String) = photos[name] ?: photos.values.first()
            val kid = scene.startsWith("kid")
            // Oldest first: the library lists the last one first.
            if (kid || scene == "app" || intent.getBooleanExtra("drawings", false)) drawings()
            val open = when (scene) {
                "play", "hint" -> puzzle(photo("balloon"), Preset.MEDIUM, share = 0.55f, minutes = 12)
                "finish" -> puzzle(photo("kitten"), Preset.EASY, share = 1f, minutes = 4)
                "kid_play" -> puzzle(photo("corgi"), pieces = 12, share = 0.5f, kid = true)
                "kid_finish" -> puzzle(photo("puppies"), pieces = 12, share = 1f, kid = true)
                else -> {
                    if (kid) {
                        puzzle(photo("lotus"), pieces = 24, share = 0.3f, kid = true)
                        puzzle(photo("puppies"), pieces = 12, share = 0.7f, kid = true)
                    } else {
                        puzzle(photo("lotus"), Preset.HARD, share = 0.2f, minutes = 30)
                        puzzle(photo("puppies"), Preset.EASY, share = 0.45f, minutes = 6)
                        puzzle(photo("balloon"), Preset.MEDIUM, share = 0.7f, minutes = 14)
                    }
                    ""
                }
            }
            val icons = if (intent.getBooleanExtra("grown_up_icons", false) && !kid) IconStyle.GROWN_UP else IconStyle.PLAYFUL
            setContent {
                PuzzlePopTheme {
                    StatusBarIcons(paleScreen = kid || open.isNotEmpty())
                    Surface(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalIconStyle provides icons) { Scene(scene, open, kid, photo("kitten")) }
                    }
                }
            }
            delay(SETTLE_MS)
            if (scene.endsWith("finish")) placeLastPiece(open, kid)
            if (scene == "kid_drawn") ViewModelProvider(this@StoreSceneActivity)["draw", DrawViewModel::class.java].finish()
            if (scene == "hint") playModel(open, kid).requestHint()
            Log.i(TAG, "ready $scene")
        }
    }

    @Composable
    private fun Scene(scene: String, puzzleId: String, kid: Boolean, photo: PhotoEntity) {
        when (scene) {
            "library" -> LibraryScreen({}, {}, {})
            "sheet" -> {
                LibraryScreen({}, {}, {})
                val vm: NewPuzzleViewModel = viewModel(factory = NewPuzzleViewModel.factory(container))
                NewPuzzleSheet(photo, container.photoRepository.photoFile(photo), container.photoRepository.thumbFile(photo), vm) {}
            }
            "settings" -> GrownUpSettingsScreen({}, testRow = false)
            "kid_home" -> KidHomeScreen({}, {}, {})
            "kid_sizes" -> KidHomeScreen({}, {}, {}, startWith = photo.id)
            "kid_draw", "kid_drawn" -> DrawScreen(STORE_DRAWING, {}, {}, {})
            "kid_papers" -> DrawScreen(null, {}, {}, {})
            "app" -> AppNavHost()
            "kid_break" -> {
                val now = remember { MutableStateFlow(System.currentTimeMillis()) }
                BreakScreen(remember { now.value + 11 * 60_000L }, now, {}, {}, {})
            }
            else -> PlayScreen(puzzleId, {}, {}, {}, kid)
        }
    }

    private suspend fun fillLibrary(): Map<String, PhotoEntity> {
        val repo = container.photoRepository
        repo.observePhotos().first().forEach { repo.delete(it.id) }
        val settings = container.settings
        settings.setTrayCollapsed(intent.getBooleanExtra("tray", true).not())
        settings.setLastPreset(Preset.MEDIUM.name)
        if (intent.getStringExtra("scene") == "app") {
            settings.setPin("1234")
            settings.setKidModeActive(true)
        }
        val files = File(filesDir, "store").listFiles().orEmpty().filter { it.extension == "jpg" }.sortedByDescending { it.name }
        check(files.isNotEmpty()) { "no pictures in files/store" }
        return files.associate { it.nameWithoutExtension.substringAfter('-') to repo.importFromUri(Uri.fromFile(it)) }
    }

    private suspend fun puzzle(photo: PhotoEntity, preset: Preset, share: Float, minutes: Int): String =
        puzzle(photo, Presets.targetCount(preset), share, minutes, Presets.style(preset), Presets.options(preset).copy(startInTray = false, rotation = RotationMode.valueOf(intent.getStringExtra("turning") ?: "OFF")))

    /** A puzzle with [share] of its pieces in place (1: all but the last), as a person would have it part way. */
    private suspend fun puzzle(
        photo: PhotoEntity,
        pieces: Int,
        share: Float,
        minutes: Int = 0,
        style: PieceStyle = PieceStyle.CHUNKY,
        options: PlayOptions = PlayOptions(helper = true, boxPicture = true),
        kid: Boolean = false,
    ): String {
        val spec = PuzzleSpec(photo.width, photo.height, pieces, style, seed = 7L)
        val layout = PuzzleGenerator.generate(spec)
        val area = container.playArea(kid)
        val table = tableFor(layout, kid, area.aspect)
        val game = PuzzleGame.newGame(layout, table, spec.seed, avoid = area.underCard(table, photo.width.toFloat() / photo.height))
        val w = spec.imageWidth.toFloat()
        val h = spec.imageHeight.toFloat()
        // The border first, then inwards from the top left corner, with a ragged edge.
        val order = layout.pieces.indices.sortedBy { i ->
            val b = layout.pieces[i].bounds
            val x = (b.left + b.right) / 2 / w
            val y = (b.top + b.bottom) / 2 / h
            val border = !kid && (b.left <= 1f || b.top <= 1f || b.right >= w - 1f || b.bottom >= h - 1f)
            (if (border) 0f else 1f) + 0.4f * x + 0.6f * y + 0.12f * ((i * 37) % 10) / 10f
        }
        val placed = minOf((order.size * share).toInt(), order.size - 1)
        for (i in order.take(placed)) place(game, i)
        game.addElapsed(minutes * 60_000L + 24_000L)
        return container.puzzleRepository.create(photo.id, spec, game.state, options)
    }

    /** Sample drawings, the one for the pictures last so that it is the newest. */
    private suspend fun drawings() {
        val repo = container.drawingRepository
        for ((id, drawing) in SAMPLE_DRAWINGS) {
            val picture = withContext(Dispatchers.Default) {
                val painting = Painting(this@StoreSceneActivity, drawing.paper, paperArt(this@StoreSceneActivity, drawing.paper))
                drawing.ops.forEach(painting::apply)
                painting.flatten()
            }
            repo.save(DrawingRef(id), drawing, { picture }, null).await()
        }
    }

    private fun place(game: PuzzleGame, piece: Int) {
        val home = game.layout.pieces[piece].bounds
        game.moveGroup(piece, home.left - game.x(piece), home.top - game.y(piece))
        game.drop(piece, 2f)
    }

    /** The model the play screen on show is using. */
    private fun playModel(id: String, kid: Boolean): PlayViewModel =
        ViewModelProvider(this, PlayViewModel.factory(id, container, this, kid))["play-$id-$kid", PlayViewModel::class.java]

    /** Puts the last piece in through the play screen's own model, so the real finish show runs. */
    private fun placeLastPiece(id: String, kid: Boolean) {
        val vm = playModel(id, kid)
        val game = vm.game
        val last = game.layout.pieces.indices.first { !game.isLocked(it) }
        val home = game.layout.pieces[last].bounds
        game.moveGroup(last, home.left - game.x(last), home.top - game.y(last))
        vm.onArrived(vm.onDrop(last))
    }

    private companion object {
        const val TAG = "PuzzlePopScene"

        /** For pictures to load and the tiles' pop-in to end, also on a slow emulator. */
        const val SETTLE_MS = 3500L
    }
}
