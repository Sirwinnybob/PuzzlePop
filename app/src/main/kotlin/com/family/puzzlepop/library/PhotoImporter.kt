package com.family.puzzlepop.library

import android.net.Uri
import android.util.Log
import com.family.puzzlepop.R
import com.family.puzzlepop.data.PhotoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Adds photos to the library. Lives as long as the app, not the library screen: starting kid mode clears that
 * screen's ViewModel, which must not drop the photos still waiting to be added.
 */
class PhotoImporter(private val photos: PhotoRepository) {
    // Main thread only, so the count needs no locking; the repository does the work on the IO dispatcher.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = MutableStateFlow(0)
    private val _messages = Channel<Int>(Channel.BUFFERED)

    val importing = running.map { it > 0 }

    /** One-off friendly messages (string resource ids); one sent while no library is open waits for the next. */
    val messages = _messages.receiveAsFlow()

    /**
     * Imports [uris] one after another (parallel decodes could exhaust memory); one bad photo doesn't stop the
     * rest. [deleteAfter] is a temporary source file to remove afterwards.
     */
    fun import(uris: List<Uri>, deleteAfter: File? = null) {
        scope.launch {
            running.value += 1
            var failed = false
            for (uri in uris) {
                try {
                    photos.importFromUri(uri)
                } catch (e: Throwable) {
                    Log.e(TAG, "import failed", e)
                    failed = true
                }
            }
            deleteAfter?.delete()
            running.value -= 1
            if (failed) _messages.trySend(R.string.library_import_failed)
        }
    }

    private companion object {
        const val TAG = "PuzzlePopImport"
    }
}
