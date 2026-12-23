package com.family.puzzlepop.ui

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.family.puzzlepop.BuildConfig

/** Debug builds: `adb shell settings put global puzzlepop_desktop 1` shows the laptop layout on any (emulated) device. */
private const val DEBUG_DESKTOP = "puzzlepop_desktop"

/** A laptop or desktop running Android apps: a Chromebook (the two arc features) or a computer with Android itself. */
fun isDesktop(context: Context): Boolean {
    val pm = context.packageManager
    return pm.hasSystemFeature(PackageManager.FEATURE_PC) ||
        pm.hasSystemFeature("org.chromium.arc") ||
        pm.hasSystemFeature("org.chromium.arc.device_management") ||
        (BuildConfig.DEBUG && Settings.Global.getInt(context.contentResolver, DEBUG_DESKTOP, 0) == 1)
}
