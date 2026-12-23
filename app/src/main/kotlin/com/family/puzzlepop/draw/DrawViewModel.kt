package com.family.puzzlepop.draw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.family.puzzlepop.AppContainer
import com.family.puzzlepop.data.PhotoEntity
import com.family.puzzlepop.data.PhotoRepository
import com.family.puzzlepop.data.decodeSampled
import com.family.puzzlepop.engine.draw.Brush
import com.family.puzzlepop.engine.draw.ColouringPage
import com.family.puzzlepop.engine.draw.Drawing
import com.family.puzzlepop.engine.draw.FillOp
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.PAPER_LONG_SIDE
import com.family.puzzlepop.engine.draw.PAPER_SHORT_SIDE
import com.family.puzzlepop.engine.draw.Paper
import com.family.puzzlepop.engine.draw.PaperKind
import com.family.puzzlepop.engine.draw.StampOp
import com.family.puzzlepop.engine.draw.StampShape
import com.family.puzzlepop.play.SoundFx
import com.family.puzzlepop.settings.SettingsRepository
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DrawTool(val brush: Brush?) {
    CRAYON(Brush.CRAYON), PAINT(Brush.PAINT), RAINBOW(Brush.RAINBOW), SPARKLE(Brush.SPARKLE), STAMPS(null), FILL(null), ERASER(Brush.ERASER);

    val hasSizes: Boolean get() = this != FILL

    /** Paints in the chosen colour. */
    val hasInk: Boolean get() = this != RAINBOW && this != ERASER && this != STAMPS
}

enum class DrawStage { PAPERS, DRAW, FINISHED }

/** What she can pick to draw on. */
sealed interface PaperChoice {
    data object White : PaperChoice
    data object Night : PaperChoice
    data class Page(val page: ColouringPage) : PaperChoice
    data class Photo(val photo: PhotoEntity) : PaperChoice
}

/** Draw mode: picking a paper, drawing, and the finished picture. Used on the main thread. */
class DrawViewModel(
    private val context: Context,
    private val photos: PhotoRepository,
    private val drawings: DrawingRepository,
    settings: SettingsRepository,
    private val handle: SavedStateHandle,
    openId: String?,
) : ViewModel() {
    var stage by mutableStateOf(DrawStage.PAPERS)
        private set
    var session by mutableStateOf<DrawingSession?>(null)
        private set

    /** Something slow is going on (a paper being laid out, a drawing being opened): taps wait. */
    var busy by mutableStateOf(false)
        private set
    var canUndo by mutableStateOf(false)
        private set

    /** Grows when the painting changed other than by the fingers on it, so the screen shows it. */
    var repaint by mutableIntStateOf(0)
        private set

    var tool by mutableStateOf(DrawTool.CRAYON)
        private set
    var ink by mutableStateOf(Ink.SKY)
        private set
    var stamp by mutableStateOf(StampShape.CAT)
        private set
    val sizes = mutableStateMapOf<DrawTool, Int>()
    private var lastInkTool = DrawTool.CRAYON

    /** Photos to draw on: hers, without the drawings themselves. */
    val paperPhotos: StateFlow<List<PhotoEntity>> = photos.observeKidPhotos().map { all -> all.filterNot { isDrawing(it.id) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val sounds = SoundFx(context)
    private var ref = DrawingRef(openId ?: "")
    private var paperPhoto: Bitmap? = null
    private var stored = false
    private var savedVersion = 0
    private var autosave: Job? = null

    init {
        viewModelScope.launch { settings.soundsOn.collect { sounds.enabled = it } }
        val id = handle.get<String>(KEY_ID) ?: openId
        if (id != null) open(id)
    }

    fun thumbFile(photo: PhotoEntity) = photos.thumbFile(photo)
    fun photoFile(photo: PhotoEntity) = photos.photoFile(photo)

    fun size(tool: DrawTool): Int = sizes[tool] ?: 1

    // --- Papers ---

    private fun open(id: String) {
        busy = true
        stage = DrawStage.DRAW
        viewModelScope.launch {
            val saved = drawings.load(id)
            if (saved == null) {
                stage = DrawStage.PAPERS
            } else {
                begin(id, saved.drawing, saved.paperPhoto)
                stored = true
            }
            busy = false
        }
    }

    /** Lays out [choice]; [upright]: plain paper stands upright, like the screen. */
    fun pickPaper(choice: PaperChoice, upright: Boolean) {
        if (busy) return
        busy = true
        sounds.pick()
        viewModelScope.launch {
            try {
                val w = if (upright) PAPER_SHORT_SIDE else PAPER_LONG_SIDE
                val h = if (upright) PAPER_LONG_SIDE else PAPER_SHORT_SIDE
                var photo: Bitmap? = null
                val paper = when (choice) {
                    PaperChoice.White -> Paper(PaperKind.WHITE, width = w, height = h)
                    PaperChoice.Night -> Paper(PaperKind.NIGHT, width = w, height = h)
                    is PaperChoice.Page -> Paper(PaperKind.PAGE, choice.page)
                    is PaperChoice.Photo -> photoPaper(choice.photo).also { photo = photoOn(it, choice.photo) }
                }
                begin(drawings.newId(), Drawing(paper), photo)
                tool = when {
                    choice is PaperChoice.Page -> DrawTool.FILL
                    tool == DrawTool.FILL || tool == DrawTool.ERASER -> DrawTool.CRAYON
                    else -> tool
                }
                stage = DrawStage.DRAW
            } catch (e: IOException) {
                Log.e(TAG, "opening a photo to draw on failed", e)
            }
            busy = false
        }
    }

    private suspend fun begin(id: String, drawing: Drawing, photo: Bitmap?) {
        val opened = withContext(Dispatchers.Default) {
            DrawingSession.open(Painting(context, drawing.paper, paperArt(context, drawing.paper, photo)), drawing)
        }
        ref = DrawingRef(id)
        paperPhoto = photo
        stored = false
        savedVersion = opened.version
        session = opened
        changed()
    }

    // --- Tools ---

    fun pickTool(picked: DrawTool) {
        if (picked == tool && picked.hasSizes) sizes[picked] = (size(picked) + 1) % 3
        tool = picked
        if (picked.hasInk) lastInkTool = picked
        sounds.pick()
    }

    /** A colour also puts down the eraser or the rainbow, which have none. */
    fun pickInk(picked: Ink) {
        ink = picked
        if (!tool.hasInk) tool = lastInkTool
        sounds.pick()
    }

    fun pickStamp(picked: StampShape) {
        stamp = picked
        sounds.pick()
    }

    /** A finger or pen landed on the paper. True if it now draws a line. */
    fun down(pointer: Int, x: Float, y: Float, touch: Boolean): Boolean {
        val s = session ?: return false
        if (busy) return false
        val brush = tool.brush
        if (brush != null) {
            s.down(pointer, x, y, brush, ink, size(tool), Random.nextInt(), touch)
            canUndo = true
            return true
        }
        if (tool == DrawTool.STAMPS) {
            s.put(StampOp(stamp, x, y, size(tool), (Random.nextFloat() - 0.5f) * 0.45f), pop = true)
            sounds.stamp(stamp.ordinal)
        } else {
            s.put(FillOp(x, y, ink))
            sounds.splash()
        }
        changed()
        return false
    }

    /** Lines ended, or something else on the paper changed: saved after a quiet moment. */
    fun changed() {
        canUndo = session?.isEmpty == false
        autosave?.cancel()
        autosave = viewModelScope.launch {
            do delay(AUTOSAVE_MS) while (session?.isDrawing == true)
            save()
        }
    }

    fun undo() {
        val s = session ?: return
        if (busy || s.isDrawing || s.isEmpty) return
        sounds.tray()
        if (!s.undo()) {
            // Too long ago for its pixels to be at hand: paint it all again without that step.
            busy = true
            viewModelScope.launch {
                session = withContext(Dispatchers.Default) {
                    DrawingSession.open(Painting(context, s.painting.paper, s.painting.art), s.withoutLastStep(), s.version + 1)
                }
                busy = false
                changed()
            }
            return
        }
        repaint++
        changed()
    }

    // --- Stages ---

    fun newPaper() {
        if (busy) return
        save()
        session = null // it is stored; its pictures and undo steps needn't wait for the next paper
        sounds.pick()
        stage = DrawStage.PAPERS
        handle[KEY_ID] = null
    }

    fun finish() {
        val s = session ?: return
        if (busy) return
        s.upAll()
        if (s.isEmpty) return sounds.land()
        save()
        sounds.finish()
        stage = DrawStage.FINISHED
    }

    fun keepDrawing() {
        sounds.pick()
        stage = DrawStage.DRAW
    }

    /** Stores the drawing if there is anything new. Also called when the screen is left, covered or turned off. */
    fun save(): Job? {
        autosave?.cancel()
        val s = session ?: return null
        if (s.isDrawing) s.upAll()
        if (s.version == savedVersion) return lastSave
        savedVersion = s.version
        val mine = ref
        if (s.isEmpty) {
            if (stored) lastSave = drawings.discard(mine)
            stored = false
            return lastSave
        }
        stored = true
        handle[KEY_ID] = mine.id // now: when the app goes to the background, its state is kept before the save is done
        val saving = drawings.save(mine, s.drawing(), s.picture(), paperPhoto)
        lastSave = saving
        viewModelScope.launch {
            if (!saving.await()) savedVersion = -1 else if (mine === ref && stage != DrawStage.PAPERS) handle[KEY_ID] = mine.id
        }
        return saving
    }

    private var lastSave: Job? = null

    /** The finished drawing as a photo, while she picks a size for its puzzle. */
    var puzzlePhoto by mutableStateOf<PhotoEntity?>(null)
        private set

    fun makePuzzle() {
        if (busy) return
        busy = true
        sounds.pick()
        viewModelScope.launch {
            save()?.join()
            puzzlePhoto = photos.get(ref.id)
            busy = false
        }
    }

    fun backFromSizes() {
        puzzlePhoto = null
    }

    override fun onCleared() {
        save()
        sounds.release()
    }

    /** Paper in the shape of the photo, so that nothing but the ends of a very long one is cut off. */
    private fun photoPaper(photo: PhotoEntity): Paper {
        val short = (PAPER_LONG_SIDE * minOf(photo.width, photo.height) / maxOf(photo.width, photo.height)).coerceAtLeast(SHORTEST_SIDE)
        return if (photo.width >= photo.height) Paper(PaperKind.PHOTO, width = PAPER_LONG_SIDE, height = short)
        else Paper(PaperKind.PHOTO, width = short, height = PAPER_LONG_SIDE)
    }

    private suspend fun photoOn(paper: Paper, photo: PhotoEntity): Bitmap {
        val full = decodeSampled(photos.photoFile(photo), 2048)
        return withContext(Dispatchers.Default) {
            val out = Bitmap.createBitmap(paper.pixelWidth, paper.pixelHeight, Bitmap.Config.ARGB_8888)
            val k = minOf(full.width / out.width.toFloat(), full.height / out.height.toFloat())
            val w = (out.width * k).roundToInt()
            val h = (out.height * k).roundToInt()
            val l = (full.width - w) / 2
            val t = (full.height - h) / 2
            Canvas(out).drawBitmap(full, Rect(l, t, l + w, t + h), Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
            full.recycle()
            out
        }
    }

    companion object {
        private const val TAG = "PuzzlePopDraw"
        private const val KEY_ID = "drawing"
        private const val AUTOSAVE_MS = 4000L
        private const val SHORTEST_SIDE = 560

        fun factory(container: AppContainer, context: Context, openId: String?): ViewModelProvider.Factory = viewModelFactory {
            val app = context.applicationContext
            initializer { DrawViewModel(app, container.photoRepository, container.drawingRepository, container.settings, createSavedStateHandle(), openId) }
        }
    }
}
