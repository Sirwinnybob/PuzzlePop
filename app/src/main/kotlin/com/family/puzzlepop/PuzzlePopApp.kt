package com.family.puzzlepop

import android.app.Application
import com.family.puzzlepop.library.dropThumbs

class PuzzlePopApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    /** In the background, a smaller app is less likely to be closed by the system. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) dropThumbs()
    }
}
