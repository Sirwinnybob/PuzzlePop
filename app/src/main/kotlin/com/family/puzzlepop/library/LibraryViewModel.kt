package com.family.puzzlepop.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.family.puzzlepop.AppContainer
import com.family.puzzlepop.data.PhotoEntity
import com.family.puzzlepop.data.PhotoRepository
import com.family.puzzlepop.data.PuzzleEntity
import com.family.puzzlepop.data.PuzzleRepository
import com.family.puzzlepop.settings.BestsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.family.puzzlepop.draw.isDrawing
import java.io.File

/** An unfinished puzzle together with the photo it is made from. */
data class ContinueItem(val puzzle: PuzzleEntity, val photo: PhotoEntity)

data class LibraryUi(
    /** False until the first database read, so the empty state doesn't flash up while loading. */
    val loaded: Boolean = false,
    /** Favorites first, then newest first; the drawings made in kid mode come after all others. */
    val photos: List<PhotoEntity> = emptyList(),
    /** Newest played first. */
    val inProgress: List<ContinueItem> = emptyList(),
    val importing: Boolean = false,
    /** photoId -> best time (ms) for the preset puzzle finished most recently on that photo. */
    val bestByPhoto: Map<String, Long> = emptyMap(),
)

class LibraryViewModel(
    private val photos: PhotoRepository,
    private val puzzles: PuzzleRepository,
    private val importer: PhotoImporter,
    bests: BestsStore,
) : ViewModel() {

    val ui: StateFlow<LibraryUi> = combine(
        photos.observePhotos(),
        puzzles.observeInProgress(),
        importer.importing,
        combine(bests.observeAll(), bests.observeLatest()) { all, latest ->
            latest.mapNotNull { (photoId, key) -> all[key]?.let { photoId to it } }.toMap()
        },
    ) { photoList, puzzleList, importing, bestMap ->
        val byId = photoList.associateBy { it.id }
        LibraryUi(
            loaded = true,
            // Stable sorts: they keep newest-first inside each group.
            photos = photoList.sortedByDescending { it.favorite }.sortedBy { isDrawing(it.id) },
            inProgress = puzzleList.mapNotNull { p -> byId[p.photoId]?.let { ContinueItem(p, it) } },
            importing = importing,
            bestByPhoto = bestMap,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUi())

    /** One-off friendly messages (string resource ids) for the snackbar. */
    val messages = importer.messages

    fun thumbFile(photo: PhotoEntity): File = photos.thumbFile(photo)

    fun import(uri: Uri, deleteAfter: File? = null) = importer.import(listOf(uri), deleteAfter)

    fun importAll(uris: List<Uri>) = importer.import(uris)

    fun toggleFavorite(photo: PhotoEntity) {
        viewModelScope.launch { photos.setFavorite(photo.id, !photo.favorite) }
    }

    fun toggleKidApproved(photo: PhotoEntity) {
        viewModelScope.launch { photos.setKidApproved(photo.id, !photo.kidApproved) }
    }

    fun removePuzzle(id: String) {
        viewModelScope.launch { puzzles.delete(id) }
    }

    fun delete(photo: PhotoEntity) {
        viewModelScope.launch { photos.delete(photo.id) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(container.photoRepository, container.puzzleRepository, container.photoImporter, container.bests) }
        }
    }
}
