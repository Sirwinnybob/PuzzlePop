package com.family.puzzlepop.draw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.family.puzzlepop.data.PhotoRepository
import com.family.puzzlepop.data.PuzzleRepository
import com.family.puzzlepop.engine.draw.Drawing
import com.family.puzzlepop.engine.draw.DrawingStore
import com.family.puzzlepop.engine.draw.PaperKind
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ID_PREFIX = "drawing-"
private const val JPEG_QUALITY = 92

/** The files behind the drawings: the steps, and the photo that was drawn on if there was one. */
class DrawingFiles(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "drawings")
    internal val store = DrawingStore(dir)

    internal fun paperFile(id: String) = File(dir, "$id-paper.jpg")

    fun delete(id: String) {
        if (!isDrawing(id)) return
        store.delete(id)
        paperFile(id).delete()
    }
}

/** True for the picture of a drawing (also one that can no longer be drawn on, see [DrawingRepository.save]). */
fun isDrawing(photoId: String): Boolean = photoId.startsWith(ID_PREFIX)

/** Which stored drawing is being worked on. Saving may move it to a new [id]; the next save then finds it there. */
class DrawingRef(@Volatile var id: String)

/** A stored drawing, with the photo it is on if any. */
class SavedDrawing(val drawing: Drawing, val paperPhoto: Bitmap?)

/**
 * Her drawings. Each is a photo like any other (so it shows in the library and can become a puzzle), with the steps
 * it was made of kept beside it.
 */
class DrawingRepository(
    private val files: DrawingFiles,
    private val photos: PhotoRepository,
    private val puzzles: PuzzleRepository,
) {
    /** Saving goes on when the draw screen is left. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun newId(): String = ID_PREFIX + UUID.randomUUID()

    /** The drawings that can be carried on with. */
    fun openable(): Set<String> = files.store.ids()

    suspend fun load(id: String): SavedDrawing? = withContext(Dispatchers.IO) {
        lock.withLock {
            val drawing = files.store.read(id) ?: return@withLock null
            val photo = if (drawing.paper.kind == PaperKind.PHOTO) BitmapFactory.decodeFile(files.paperFile(id).path) ?: return@withLock null else null
            SavedDrawing(drawing, photo)
        }
    }

    /**
     * Stores [drawing] and its [picture] (made here, off the main thread) as [ref]; false if that failed. The ref gets a new id
     * when a puzzle of the old picture is still being made: the puzzle keeps the old picture, and the drawing
     * carries on beside it.
     */
    fun save(ref: DrawingRef, drawing: Drawing, picture: () -> Bitmap, paperPhoto: Bitmap?): Deferred<Boolean> = scope.async {
        lock.withLock {
            val id = ref.id
            try {
                val target = if (puzzles.hasUnfinished(id)) newId() else id
                val paper = files.paperFile(target)
                if (paperPhoto != null && !paper.isFile) {
                    paper.parentFile?.mkdirs()
                    paper.outputStream().use { paperPhoto.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                }
                files.store.write(target, drawing)
                val image = picture()
                try {
                    photos.putPicture(target, image)
                } finally {
                    image.recycle()
                }
                if (target != id) files.delete(id)
                ref.id = target
                true
            } catch (e: IOException) {
                Log.e("PuzzlePopDraw", "saving a drawing failed", e)
                false
            }
        }
    }

    /** Throws a drawing away (she undid everything on it). */
    fun discard(ref: DrawingRef): Deferred<Unit> = scope.async {
        lock.withLock { if (puzzles.hasUnfinished(ref.id)) files.delete(ref.id) else photos.delete(ref.id) }
    }
}
