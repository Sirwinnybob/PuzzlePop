package com.family.puzzlepop.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.family.puzzlepop.R

/** Which drawings the app uses: the cartoony ones, or the flat set for grown-ups. Kid mode is always playful. */
enum class IconStyle { PLAYFUL, GROWN_UP }

val LocalIconStyle = compositionLocalOf { IconStyle.PLAYFUL }

/**
 * The grown-up counterpart of an ic_ drawable, or [id] itself when there is none. Spelled out rather than looked
 * up by name, so release builds see the references and don't shrink the set away.
 */
@DrawableRes
fun grownUpIcon(@DrawableRes id: Int): Int = when (id) {
    R.drawable.ic_add_photo -> R.drawable.icg_add_photo
    R.drawable.ic_add_time -> R.drawable.icg_add_time
    R.drawable.ic_backspace -> R.drawable.icg_backspace
    R.drawable.ic_box_closed -> R.drawable.icg_box_closed
    R.drawable.ic_box_open -> R.drawable.icg_box_open
    R.drawable.ic_camera -> R.drawable.icg_camera
    R.drawable.ic_celebrate -> R.drawable.icg_celebrate
    R.drawable.ic_colors -> R.drawable.icg_colors
    R.drawable.ic_delete -> R.drawable.icg_delete
    R.drawable.ic_edges -> R.drawable.icg_edges
    R.drawable.ic_empty_library -> R.drawable.icg_empty_library
    R.drawable.ic_favorite -> R.drawable.icg_favorite
    R.drawable.ic_favorite_off -> R.drawable.icg_favorite_off
    R.drawable.ic_filter -> R.drawable.icg_filter
    R.drawable.ic_gallery -> R.drawable.icg_gallery
    R.drawable.ic_grownup -> R.drawable.icg_grownup
    R.drawable.ic_hint -> R.drawable.icg_hint
    R.drawable.ic_home -> R.drawable.icg_home
    R.drawable.ic_inside -> R.drawable.icg_inside
    R.drawable.ic_kid_mode -> R.drawable.icg_kid_mode
    R.drawable.ic_new_photo -> R.drawable.icg_new_photo
    R.drawable.ic_peek -> R.drawable.icg_peek
    R.drawable.ic_peek_hidden -> R.drawable.icg_peek_hidden
    R.drawable.ic_pieces -> R.drawable.icg_pieces
    R.drawable.ic_play -> R.drawable.icg_play
    R.drawable.ic_play_again -> R.drawable.icg_play_again
    R.drawable.ic_puzzle_piece -> R.drawable.icg_puzzle_piece
    R.drawable.ic_puzzle_piece_body -> R.drawable.icg_puzzle_piece_body
    R.drawable.ic_settings -> R.drawable.icg_settings
    R.drawable.ic_size_big -> R.drawable.icg_size_big
    R.drawable.ic_size_small -> R.drawable.icg_size_small
    R.drawable.ic_sort_color -> R.drawable.icg_sort_color
    R.drawable.ic_style_chunky -> R.drawable.icg_style_chunky
    R.drawable.ic_style_classic -> R.drawable.icg_style_classic
    R.drawable.ic_style_freeform -> R.drawable.icg_style_freeform
    R.drawable.ic_style_hearts -> R.drawable.icg_style_hearts
    R.drawable.ic_style_party -> R.drawable.icg_style_party
    R.drawable.ic_style_ribbon -> R.drawable.icg_style_ribbon
    R.drawable.ic_style_surprise -> R.drawable.icg_style_surprise
    R.drawable.ic_style_wavy_ribbon -> R.drawable.icg_style_wavy_ribbon
    R.drawable.ic_style_wobbly -> R.drawable.icg_style_wobbly
    R.drawable.ic_timer -> R.drawable.icg_timer
    R.drawable.ic_tray -> R.drawable.icg_tray
    R.drawable.ic_tray_collapse -> R.drawable.icg_tray_collapse
    R.drawable.ic_trophy -> R.drawable.icg_trophy
    R.drawable.ic_turn -> R.drawable.icg_turn
    else -> id
}

@DrawableRes
fun styledIcon(@DrawableRes id: Int, style: IconStyle): Int = if (style == IconStyle.GROWN_UP) grownUpIcon(id) else id

/** [painterResource] for an ic_ drawable, in the current [LocalIconStyle]. Use it for every icon. */
@Composable
fun iconPainter(@DrawableRes id: Int): Painter = painterResource(styledIcon(id, LocalIconStyle.current))
