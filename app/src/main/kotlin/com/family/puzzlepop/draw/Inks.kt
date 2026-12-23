package com.family.puzzlepop.draw

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.draw.ColouringPage
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.StampShape

/** What an [Ink] looks like. Plain numbers, not resources: a saved drawing looks the same in the dark theme. */
class InkLook(val base: Int, val dark: Int, val light: Int, @StringRes val label: Int)

val Ink.look: InkLook
    get() = LOOKS.getValue(this)

private fun rgb(v: Int) = 0xFF000000.toInt() or v

private val LOOKS = mapOf(
    Ink.CORAL to InkLook(rgb(0xFF6F61), rgb(0xD2403A), rgb(0xFFC4BA), R.string.ink_red),
    Ink.ORANGE to InkLook(rgb(0xFF9A3D), rgb(0xD46A10), rgb(0xFFDDB8), R.string.ink_orange),
    Ink.SUN to InkLook(rgb(0xFFD23F), rgb(0xE38F00), rgb(0xFFF1A8), R.string.ink_yellow),
    Ink.LEAF to InkLook(rgb(0x5BD16A), rgb(0x2C9544), rgb(0xC6F3C6), R.string.ink_green),
    Ink.TEAL to InkLook(rgb(0x2EC4B6), rgb(0x168A80), rgb(0xBFEFEA), R.string.ink_teal),
    Ink.SKY to InkLook(rgb(0x4DB8FF), rgb(0x1B7DD1), rgb(0xCBEAFF), R.string.ink_blue),
    Ink.INDIGO to InkLook(rgb(0x6C7BF5), rgb(0x3F4DC4), rgb(0xD3D8FF), R.string.ink_dark_blue),
    Ink.GRAPE to InkLook(rgb(0xA472F2), rgb(0x6B3FC2), rgb(0xDECDFB), R.string.ink_purple),
    Ink.PINK to InkLook(rgb(0xFF5FA2), rgb(0xC93273), rgb(0xFFC9DF), R.string.ink_pink),
    Ink.BROWN to InkLook(rgb(0xA9704A), rgb(0x75452A), rgb(0xE3C8B4), R.string.ink_brown),
    Ink.BLACK to InkLook(rgb(0x3A3344), rgb(0x17121F), rgb(0x8D859B), R.string.ink_black),
    Ink.WHITE to InkLook(rgb(0xFFFFFF), rgb(0xB9B0C9), rgb(0xFFFFFF), R.string.ink_white),
)

/** The rainbow brush runs through these, over and over. */
internal val RAINBOW = listOf(Ink.CORAL, Ink.ORANGE, Ink.SUN, Ink.LEAF, Ink.SKY, Ink.INDIGO, Ink.GRAPE, Ink.PINK).map { it.look.base }.toIntArray()

@get:DrawableRes
val StampShape.drawable: Int
    get() = when (this) {
        StampShape.STAR -> R.drawable.ic_kid_mode
        StampShape.HEART -> R.drawable.ic_favorite
        StampShape.SUN -> R.drawable.ic_sun
        StampShape.MOON -> R.drawable.ic_moon
        StampShape.FLOWER -> R.drawable.ic_flower
        StampShape.BUTTERFLY -> R.drawable.ic_butterfly
        StampShape.CAT -> R.drawable.ic_cat
        StampShape.FISH -> R.drawable.ic_fish
        StampShape.CAR -> R.drawable.ic_car
        StampShape.ROCKET -> R.drawable.ic_rocket
        StampShape.HOUSE -> R.drawable.ic_home
        StampShape.PUZZLE -> R.drawable.ic_puzzle_piece
    }

@get:StringRes
val StampShape.label: Int
    get() = when (this) {
        StampShape.STAR -> R.string.stamp_star
        StampShape.HEART -> R.string.stamp_heart
        StampShape.SUN -> R.string.stamp_sun
        StampShape.MOON -> R.string.stamp_moon
        StampShape.FLOWER -> R.string.stamp_flower
        StampShape.BUTTERFLY -> R.string.stamp_butterfly
        StampShape.CAT -> R.string.stamp_cat
        StampShape.FISH -> R.string.stamp_fish
        StampShape.CAR -> R.string.stamp_car
        StampShape.ROCKET -> R.string.stamp_rocket
        StampShape.HOUSE -> R.string.stamp_house
        StampShape.PUZZLE -> R.string.stamp_puzzle
    }

@get:DrawableRes
val ColouringPage.drawable: Int
    get() = when (this) {
        ColouringPage.GARDEN -> R.drawable.page_garden
        ColouringPage.SEA -> R.drawable.page_sea
        ColouringPage.STREET -> R.drawable.page_street
        ColouringPage.SPACE -> R.drawable.page_space
    }

@get:StringRes
val ColouringPage.label: Int
    get() = when (this) {
        ColouringPage.GARDEN -> R.string.page_garden
        ColouringPage.SEA -> R.string.page_sea
        ColouringPage.STREET -> R.string.page_street
        ColouringPage.SPACE -> R.string.page_space
    }
