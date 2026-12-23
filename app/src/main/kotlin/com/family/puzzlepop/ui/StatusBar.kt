package com.family.puzzlepop.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat

/**
 * Dark clock and battery icons over a pale screen. The puzzle table and the kid screens are pale in dark mode too
 * ([paleScreen]); every other screen follows the theme.
 */
@Composable
fun StatusBarIcons(paleScreen: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val dark = paleScreen || !isSystemInDarkTheme()
    LaunchedEffect(window, dark) {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}
