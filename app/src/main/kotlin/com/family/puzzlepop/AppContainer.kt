package com.family.puzzlepop

import android.content.Context
import com.family.puzzlepop.data.AppDatabase
import com.family.puzzlepop.data.PhotoRepository
import com.family.puzzlepop.data.PuzzleRepository
import com.family.puzzlepop.library.PhotoImporter
import com.family.puzzlepop.play.playAspect
import com.family.puzzlepop.settings.BestsStore
import com.family.puzzlepop.settings.SettingsRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.create(appContext)

    val puzzleRepository = PuzzleRepository(appContext, db)
    val photoRepository = PhotoRepository(appContext, db, puzzleRepository)
    val photoImporter = PhotoImporter(photoRepository)
    val settings = SettingsRepository(appContext)
    val bests = BestsStore(appContext)

    /** The shape of the free table on this screen now, for a new puzzle ([tray]: its pieces start in the tray). */
    fun playAspect(kid: Boolean, tray: Boolean = false): Float = playAspect(appContext, kid, tray)
}
