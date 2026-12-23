package com.family.puzzlepop

import android.content.Context
import com.family.puzzlepop.data.AppDatabase
import com.family.puzzlepop.draw.DrawingFiles
import com.family.puzzlepop.draw.DrawingRepository
import com.family.puzzlepop.data.PhotoRepository
import com.family.puzzlepop.data.PuzzleRepository
import com.family.puzzlepop.library.PhotoImporter
import com.family.puzzlepop.play.PlayArea
import com.family.puzzlepop.play.playArea
import com.family.puzzlepop.settings.BestsStore
import com.family.puzzlepop.settings.SettingsRepository
import kotlinx.coroutines.flow.first

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.create(appContext)

    val puzzleRepository = PuzzleRepository(appContext, db)
    private val drawingFiles = DrawingFiles(appContext)
    val photoRepository = PhotoRepository(appContext, db, puzzleRepository, onDeleted = drawingFiles::delete)
    val drawingRepository = DrawingRepository(drawingFiles, photoRepository, puzzleRepository)
    val photoImporter = PhotoImporter(photoRepository)
    val settings = SettingsRepository(appContext)
    val bests = BestsStore(appContext)

    /** The free table on this screen now, for a new puzzle ([tray]: its pieces start in the tray). */
    suspend fun playArea(kid: Boolean, tray: Boolean = false): PlayArea = playArea(appContext, kid, tray, settings.boxScale.first())
}
