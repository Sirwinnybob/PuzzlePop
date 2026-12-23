package com.family.puzzlepop.draw

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.content.ContextCompat
import com.family.puzzlepop.engine.draw.Paper
import com.family.puzzlepop.engine.draw.PaperKind
import kotlin.math.roundToInt
import kotlin.random.Random

/** Pixels of a drawing's bitmaps per paper unit. */
const val PAINT_SCALE = 1.5f

val Paper.pixelWidth: Int get() = (width * PAINT_SCALE).roundToInt()
val Paper.pixelHeight: Int get() = (height * PAINT_SCALE).roundToInt()

private const val NIGHT = 0xFF1A1433.toInt()
private const val NIGHT_STARS = 60

/** Brightness of the colouring pages' lines (#4A3366). */
private const val LINE_COLOUR = 0x4A3366
private const val LINE_LUMA = 63

/** Drawings use the light theme's icon colours whatever the system theme: they are pictures, not controls. */
internal fun Context.inLightTheme(): Context = createConfigurationContext(
    Configuration(resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO },
)

/** What lies under the paint ([base], opaque) and over it ([lines], a colouring page's outlines on transparent). */
class PaperArt(val base: Bitmap, val lines: Bitmap?)

/** Makes the pictures of [paper]; [photo] is the picture of a [PaperKind.PHOTO]. Slow: call off the main thread. */
fun paperArt(context: Context, paper: Paper, photo: Bitmap? = null): PaperArt {
    val w = paper.pixelWidth
    val h = paper.pixelHeight
    val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(base)
    canvas.drawColor(if (paper.kind == PaperKind.NIGHT) NIGHT else Color.WHITE)
    if (paper.kind == PaperKind.NIGHT) {
        val rng = Random(3)
        val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x50FFFFFF }
        repeat(NIGHT_STARS) { canvas.drawCircle(rng.nextFloat() * w, rng.nextFloat() * h, (0.8f + rng.nextFloat() * 1.6f) * PAINT_SCALE, star) }
    }
    if (photo != null) canvas.drawBitmap(photo, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
    return PaperArt(base, paper.page?.let { lineArt(context, it.drawable, w, h) })
}

/**
 * A colouring page's outlines alone. The drawable's shapes are filled white, so that nearer ones hide the lines of
 * those behind; here everything white turns transparent, for the paint to show through.
 */
private fun lineArt(context: Context, drawable: Int, w: Int, h: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    ContextCompat.getDrawable(context.inLightTheme(), drawable)!!.mutate().apply { setBounds(0, 0, w, h) }.draw(canvas)
    val row = IntArray(w)
    for (y in 0 until h) {
        bitmap.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            val p = row[x]
            val luma = (299 * Color.red(p) + 587 * Color.green(p) + 114 * Color.blue(p)) / 1000
            row[x] = (((255 - luma) * 255 / (255 - LINE_LUMA)).coerceIn(0, 255) shl 24) or LINE_COLOUR
        }
        bitmap.setPixels(row, 0, w, 0, y, w, 1)
    }
    return bitmap
}
