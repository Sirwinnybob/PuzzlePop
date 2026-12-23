package com.family.puzzlepop.kid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.family.puzzlepop.R
import com.family.puzzlepop.data.PhotoEntity
import com.family.puzzlepop.data.decodeSampled
import com.family.puzzlepop.engine.PuzzleGenerator
import com.family.puzzlepop.engine.PuzzleLayout
import com.family.puzzlepop.engine.PuzzleSpec
import com.family.puzzlepop.library.ThumbImage
import com.family.puzzlepop.render.toAndroidPath
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.isShortLandscape
import com.family.puzzlepop.ui.popIn
import com.family.puzzlepop.ui.rememberPopIns
import com.family.puzzlepop.ui.squish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.random.Random

/** One puzzle size on offer: [pieces] pieces, shown as [level] filled squares. */
private class SizeChoice(val level: Int, val pieces: Int, val label: Int, val fill: Color, val edge: Color)

/**
 * "How many pieces?" without words or numbers: her picture once per size, cut as that puzzle would be, with one
 * to three squares. A tap starts the puzzle at once; "My pictures" or system Back returns to the tiles.
 */
@Composable
internal fun SizePicker(
    photo: PhotoEntity,
    ui: KidHomeUi,
    thumb: File,
    file: File,
    onPick: (Int) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val short = isShortLandscape()
    val popIns = rememberPopIns()
    val sharp = rememberSharp(file) // one decode for all three cards
    val sizes = listOf(
        SizeChoice(1, ui.small, R.string.kid_size_small, colorResource(R.color.icon_coral_light), colorResource(R.color.icon_coral)),
        // Sun and leaf edges are deeper than the palette's, to stand out from the pale background.
        SizeChoice(2, ui.medium, R.string.kid_size_medium, colorResource(R.color.icon_sun_light), Color(0xFFE9B400)),
        SizeChoice(3, ui.big, R.string.kid_size_big, colorResource(R.color.icon_leaf_light), Color(0xFF3FB651)),
    )
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(
            Modifier.fillMaxWidth().height(if (short) 72.dp else 100.dp).padding(horizontal = if (short) 20.dp else 32.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BackPill(if (short) 56.dp else 72.dp, onBack)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val landscape = maxWidth > maxHeight
            val pad = if (short || maxWidth < 600.dp) 16.dp else 30.dp
            val gap = if (short || !landscape) 12.dp else 28.dp
            val room = maxHeight - if (ui.failed) 48.dp else 8.dp
            val areaWidth = maxWidth

            @Composable
            fun card(choice: SizeChoice, modifier: Modifier, content: @Composable () -> Unit) {
                val shape = RoundedCornerShape(if (short) 28.dp else 40.dp)
                val interaction = remember { MutableInteractionSource() }
                val label = stringResource(choice.label)
                Box(
                    modifier
                        .popIn(popIns, "size${choice.level}", choice.level * 2)
                        .squish(interaction)
                        .clip(shape)
                        .background(choice.fill)
                        .border(BorderStroke(8.dp, choice.edge), shape)
                        .clickable(interaction, LocalIndication.current, enabled = !ui.creating) { onPick(choice.pieces) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { content() }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (landscape) {
                    val width = min(428.dp, (areaWidth - pad * 2 - gap * 2) / 3)
                    val height = min(420.dp, room)
                    val spacing = if (short) 12.dp else 36.dp
                    val square = if (short) 24.dp else 34.dp
                    val pictureWidth = width - if (short) 32.dp else 56.dp
                    val pictureHeight = min(pictureWidth * (2f / 3f), height - square - spacing - 40.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (choice in sizes) {
                            card(choice, Modifier.size(width, height)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(spacing)) {
                                    CutPicture(photo, thumb, sharp, choice.pieces, ui.shape, Modifier.size(pictureWidth, pictureHeight))
                                    Squares(choice, square)
                                }
                            }
                        }
                    }
                } else {
                    val height = min(320.dp, (room - gap * 2) / 3)
                    val square = if (areaWidth < 600.dp) 24.dp else 34.dp
                    for (choice in sizes) {
                        card(choice, Modifier.padding(horizontal = pad).fillMaxWidth().height(height)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(20.dp),
                            ) {
                                CutPicture(photo, thumb, sharp, choice.pieces, ui.shape, Modifier.weight(1f).fillMaxHeight())
                                Squares(choice, square)
                            }
                        }
                    }
                }
                if (ui.failed) {
                    Text(stringResource(R.string.kid_start_failed), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colorResource(R.color.icon_coral_dark))
                }
            }
            if (ui.creating) CircularProgressIndicator(Modifier.size(72.dp), color = colorResource(R.color.icon_grape), strokeWidth = 8.dp)
        }
    }
}

/** "My pictures", at the top left of the kid screens that lead back to them. */
@Composable
internal fun BackPill(height: Dp, onBack: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .squish(interaction)
            .height(height)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(interaction, LocalIndication.current, onClick = onBack)
            .padding(horizontal = 28.dp),
    ) {
        Icon(iconPainter(R.drawable.ic_gallery), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(40.dp))
        // Always on white, so the light theme's ink whatever the system theme.
        Text(stringResource(R.string.kid_my_pictures), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D1B20))
    }
}

/** Three squares, [SizeChoice.level] of them filled. */
@Composable
private fun Squares(choice: SizeChoice, size: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(size * 0.4f)) {
        for (i in 1..3) {
            val color = if (i <= choice.level) choice.edge else Color.White.copy(alpha = 0.8f)
            Box(Modifier.size(size).background(color, RoundedCornerShape(size * 0.3f)))
        }
    }
}

/**
 * The photo with the cut lines of a [pieces]-piece puzzle in [shape], fitted into [modifier]'s space. The knobs
 * of the puzzle she gets may differ (its seed is new), but the size and style of the pieces are these.
 */
@Composable
private fun CutPicture(photo: PhotoEntity, thumb: File, sharp: State<ImageBitmap?>, pieces: Int, shape: KidShape, modifier: Modifier) {
    val layout by produceState<PuzzleLayout?>(null, photo.id, pieces, shape) {
        value = withContext(Dispatchers.Default) {
            // A surprise shape is only drawn when the puzzle is made, so any one of them stands in here.
            val style = (if (shape == KidShape.SURPRISE) KidShape.CHUNKY else shape).resolve(Random.Default)
            PuzzleGenerator.generate(PuzzleSpec(photo.width, photo.height, pieces, style, seed = 1L))
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        SharpPhoto(
            thumb,
            sharp,
            Modifier
                .aspectRatio(photo.width / photo.height.toFloat())
                .clip(RoundedCornerShape(20.dp))
                .cutLines(layout),
            ContentScale.Fit,
        )
    }
}

/** The pieces' real outlines: a dark line under a white one, so they show on light and dark pictures. */
private fun Modifier.cutLines(layout: PuzzleLayout?) = if (layout == null) this else drawWithCache {
    val path = Path()
    val scale = size.width / layout.spec.imageWidth
    for (piece in layout.pieces) path.addPath(piece.outline.toAndroidPath(scale, 0f, 0f).asComposePath())
    val under = Stroke(3.5.dp.toPx())
    val over = Stroke(1.6.dp.toPx())
    onDrawWithContent {
        drawContent()
        drawPath(path, Color.Black.copy(alpha = 0.35f), style = under)
        drawPath(path, Color.White.copy(alpha = 0.9f), style = over)
    }
}

/** A sharper decode of the real photo [file], for pictures shown bigger than a thumbnail; null until it is there. */
@Composable
internal fun rememberSharp(file: File): State<ImageBitmap?> = produceState<ImageBitmap?>(null, file) {
    value = try {
        decodeSampled(file, SHARP_PX).asImageBitmap()
    } catch (e: IOException) {
        null // the thumbnail stays
    }
}

/** The thumbnail at once, then the [sharp] picture (see [rememberSharp]). */
@Composable
internal fun SharpPhoto(thumb: File, sharp: State<ImageBitmap?>, modifier: Modifier, contentScale: ContentScale) {
    val bitmap = sharp.value
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        ThumbImage(thumb, modifier, contentScale = contentScale)
    }
}

private const val SHARP_PX = 1200
