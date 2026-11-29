package com.waffil.app.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.repository.LibraryRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.PageSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class ReaderState(
    val manga: MangaEntity? = null,
    val chapter: ChapterEntity? = null,
    val source: PageSource? = null,
    val pageCount: Int = 0,
    /** 0 until pageCount - 1 for pages; pageCount is the end-of-chapter page. */
    val currentPage: Int = 0,
    val previousId: Long? = null,
    val nextId: Long? = null,
    val nextName: String? = null,
    val mode: ReaderMode = ReaderMode.PAGED_RTL,
    val isLoading: Boolean = true,
    val chromeVisible: Boolean = true,
    val keepScreenOn: Boolean = true,
    val error: String? = null,
)

sealed interface ReaderAction {
    data class PageChanged(val page: Int) : ReaderAction
    data class SetMode(val mode: ReaderMode) : ReaderAction
    data object ToggleChrome : ReaderAction
    data object NextChapter : ReaderAction
    data object PreviousChapter : ReaderAction
    data object Retry : ReaderAction
}

/** Where a chapter opens: the saved page, or the start when it was already finished. */
fun startPage(chapter: ChapterEntity, pageCount: Int): Int {
    if (pageCount <= 0) return 0
    val last = pageCount - 1
    return if (chapter.read && chapter.lastPage >= last) 0 else chapter.lastPage.coerceIn(0, last)
}

class ReaderViewModel(
    initialChapterId: Long,
    private val repository: LibraryRepository,
    private val settings: SettingsRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()
    private var chapterId = initialChapterId

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch(ioDispatcher) {
            settings.settings
                .catch { Timber.e(it, "ReaderViewModel: settings failed") }
                .collect { s -> _state.update { it.copy(keepScreenOn = s.keepScreenOn) } }
        }
    }

    private fun load() {
        viewModelScope.launch(ioDispatcher) {
            _state.value.source?.close()
            _state.update { it.copy(isLoading = true, error = null, source = null) }
            repository.openChapter(chapterId)
                .onSuccess { opened ->
                    val count = opened.source.pageCount
                    _state.update {
                        it.copy(
                            isLoading = false,
                            manga = opened.manga,
                            chapter = opened.chapter,
                            source = opened.source,
                            pageCount = count,
                            currentPage = startPage(opened.chapter, count),
                            previousId = opened.previousId,
                            nextId = opened.nextId,
                            nextName = opened.nextName,
                            mode = ReaderMode.entries.firstOrNull { m -> m.name == opened.manga.readerMode } ?: ReaderMode.PAGED_RTL,
                            error = if (count == 0) "No readable pages were found in this chapter" else null,
                        )
                    }
                }
                .onFailure { error ->
                    Timber.e(error, "ReaderViewModel: open failed")
                    _state.update { it.copy(isLoading = false, error = error.message ?: "Could not open this chapter") }
                }
        }
    }

    private fun switchTo(id: Long?) {
        if (id == null) return
        chapterId = id
        load()
    }

    fun onAction(action: ReaderAction) {
        val s = _state.value
        when (action) {
            is ReaderAction.PageChanged -> {
                val chapter = s.chapter ?: return
                val page = action.page.coerceIn(0, s.pageCount)
                if (page == s.currentPage) return
                _state.update { it.copy(currentPage = page) }
                viewModelScope.launch(ioDispatcher) {
                    runCatching { repository.saveProgress(chapter, page.coerceAtMost(s.pageCount - 1), s.pageCount) }
                        .onFailure { Timber.e(it, "ReaderViewModel: save progress failed") }
                }
            }
            is ReaderAction.SetMode -> {
                val manga = s.manga ?: return
                _state.update { it.copy(mode = action.mode) }
                viewModelScope.launch(ioDispatcher) { repository.setReaderMode(manga.id, action.mode) }
            }
            ReaderAction.ToggleChrome -> _state.update { it.copy(chromeVisible = !it.chromeVisible) }
            ReaderAction.NextChapter -> switchTo(s.nextId)
            ReaderAction.PreviousChapter -> switchTo(s.previousId)
            ReaderAction.Retry -> load()
        }
    }

    override fun onCleared() {
        _state.value.source?.close()
        super.onCleared()
    }
}
