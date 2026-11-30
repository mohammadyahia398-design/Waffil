package com.waffil.app.ui.manga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.downloads.DownloadRepository
import com.waffil.app.data.remote.OnlineRepository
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
    val downloads: Map<Long, DownloadEntity> = emptyMap(),
    val isLoading: Boolean = true,
    val isOnline: Boolean = false,
    val isRefreshing: Boolean = false,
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
    data object Refresh : MangaAction
    data class Download(val scope: DownloadScope) : MangaAction
    data class DeleteDownload(val chapter: ChapterEntity) : MangaAction
    data class CancelDownload(val chapterId: Long) : MangaAction
    data class RetryDownload(val chapterId: Long) : MangaAction
    data object DeleteAllDownloads : MangaAction
    data object DismissMessage : MangaAction
}

sealed interface MangaEvent {
    data class OpenReader(val chapterId: Long) : MangaEvent
    data object Gone : MangaEvent
}

class MangaViewModel(
    private val mangaId: Long,
    private val repository: LibraryRepository,
    private val online: OnlineRepository,
    private val downloads: DownloadRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(MangaState())
    val state: StateFlow<MangaState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MangaEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<MangaEvent> = _events.asSharedFlow()
    private var refreshedOnOpen = false

    init {
        viewModelScope.launch(ioDispatcher) {
            combine(
                repository.observeManga(mangaId),
                repository.observeChapters(mangaId),
                downloads.observeForManga(mangaId),
            ) { manga, chapters, queue -> Triple(manga, chapters, queue) }
                .catch { error ->
                    Timber.e(error, "MangaViewModel: observe failed")
                    _state.update { it.copy(isLoading = false, message = error.message) }
                }
                .collect { (manga, chapters, queue) ->
                    if (manga == null) _events.tryEmit(MangaEvent.Gone)
                    val isOnline = manga != null && online.isOnline(manga)
                    _state.update {
                        it.copy(
                            manga = manga, chapters = chapters, downloads = queue.associateBy { d -> d.chapterId },
                            isLoading = false, isOnline = isOnline,
                        )
                    }
                    // Online titles check for new chapters once each time the page opens.
                    if (isOnline && !refreshedOnOpen) {
                        refreshedOnOpen = true
                        refresh(quiet = true)
                    }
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
            MangaAction.Refresh -> refresh(quiet = false)
            is MangaAction.Download -> launchIo {
                val wanted = chaptersToDownload(s.chapters, action.scope, s.downloads)
                val queued = if (wanted.isEmpty()) 0 else downloads.enqueue(wanted)
                val text = if (queued == 0) "Nothing new to download" else "Downloading $queued chapter${if (queued == 1) "" else "s"}"
                _state.update { it.copy(message = text) }
            }
            is MangaAction.DeleteDownload -> launchIo { downloads.delete(listOf(action.chapter.id)) }
            is MangaAction.CancelDownload -> launchIo { downloads.delete(listOf(action.chapterId)) }
            is MangaAction.RetryDownload -> launchIo { downloads.retry(action.chapterId) }
            MangaAction.DeleteAllDownloads -> launchIo {
                val saved = s.downloads.values.filter { it.state == DownloadStatus.DONE }.map { it.chapterId }
                if (saved.isNotEmpty()) downloads.delete(saved)
                _state.update { it.copy(message = if (saved.isEmpty()) "No downloaded chapters" else "Deleted ${saved.size} downloaded chapter${if (saved.size == 1) "" else "s"}") }
            }
            MangaAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun refresh(quiet: Boolean) {
        if (_state.value.isRefreshing) return
        _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch(ioDispatcher) {
            online.refresh(mangaId)
                .onSuccess { added ->
                    val text = when {
                        added > 0 -> "$added new chapter${if (added == 1) "" else "s"}"
                        quiet -> null
                        else -> "No new chapters"
                    }
                    _state.update { it.copy(isRefreshing = false, message = text ?: it.message) }
                }
                .onFailure { error ->
                    Timber.w(error, "MangaViewModel: refresh failed")
                    // Opening a title offline is normal now that chapters can be downloaded: stay quiet unless asked.
                    _state.update { it.copy(isRefreshing = false, message = if (quiet) it.message else "Could not reach the source. Check your connection.") }
                }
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
