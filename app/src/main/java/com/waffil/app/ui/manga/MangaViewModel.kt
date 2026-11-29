package com.waffil.app.ui.manga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class MangaState(
    val manga: MangaEntity? = null,
    val chapters: List<ChapterEntity> = emptyList(),
    val isLoading: Boolean = true,
    val message: String? = null,
) {
    val visibleChapters: List<ChapterEntity> get() = displayChapters(chapters, manga?.chapterSortDesc == true)
    val continueChapter: ChapterEntity? get() = nextChapterToRead(chapters)
    val unreadCount: Int get() = chapters.count { !it.read }
}

sealed interface MangaAction {
    data class OpenChapter(val chapter: ChapterEntity) : MangaAction
    data object Continue : MangaAction
    data class ToggleRead(val chapter: ChapterEntity) : MangaAction
    data class ToggleBookmark(val chapter: ChapterEntity) : MangaAction
    data class MarkPreviousRead(val chapter: ChapterEntity) : MangaAction
    data class MarkAll(val read: Boolean) : MangaAction
    data object ToggleSort : MangaAction
    data object ToggleFavorite : MangaAction
    data object DismissMessage : MangaAction
}

sealed interface MangaEvent {
    data class OpenReader(val chapterId: Long) : MangaEvent
    data object Gone : MangaEvent
}

class MangaViewModel(
    private val mangaId: Long,
    private val repository: LibraryRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(MangaState())
    val state: StateFlow<MangaState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MangaEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<MangaEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            combine(repository.observeManga(mangaId), repository.observeChapters(mangaId)) { manga, chapters -> manga to chapters }
                .catch { error ->
                    Timber.e(error, "MangaViewModel: observe failed")
                    _state.update { it.copy(isLoading = false, message = error.message) }
                }
                .collect { (manga, chapters) ->
                    if (manga == null) _events.tryEmit(MangaEvent.Gone)
                    _state.update { it.copy(manga = manga, chapters = chapters, isLoading = false) }
                }
        }
    }

    fun onAction(action: MangaAction) {
        val s = _state.value
        when (action) {
            is MangaAction.OpenChapter -> _events.tryEmit(MangaEvent.OpenReader(action.chapter.id))
            MangaAction.Continue -> s.continueChapter?.let { _events.tryEmit(MangaEvent.OpenReader(it.id)) }
            is MangaAction.ToggleRead -> launchIo { repository.setRead(listOf(action.chapter.id), !action.chapter.read) }
            is MangaAction.ToggleBookmark -> launchIo { repository.setBookmark(action.chapter.id, !action.chapter.bookmark) }
            is MangaAction.MarkPreviousRead -> launchIo { repository.markPreviousRead(action.chapter) }
            is MangaAction.MarkAll -> launchIo { repository.setRead(s.chapters.map { it.id }, action.read) }
            MangaAction.ToggleSort -> s.manga?.let { m -> launchIo { repository.setChapterSortDesc(m.id, !m.chapterSortDesc) } }
            MangaAction.ToggleFavorite -> s.manga?.let { m -> launchIo { repository.setFavorite(m.id, !m.favorite) } }
            MangaAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            runCatching { block() }.onFailure { error ->
                Timber.e(error, "MangaViewModel: operation failed")
                _state.update { it.copy(message = error.message) }
            }
        }
    }
}
