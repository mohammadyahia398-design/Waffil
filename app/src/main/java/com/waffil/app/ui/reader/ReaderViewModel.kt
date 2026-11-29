package com.waffil.app.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.repository.BookRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.PageSource
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class ReaderState(
    val book: BookEntity? = null,
    val source: PageSource? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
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
    data object Retry : ReaderAction
}

class ReaderViewModel(
    private val bookId: Long,
    private val repository: BookRepository,
    private val settings: SettingsRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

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
            repository.openBook(bookId)
                .onSuccess { opened ->
                    val count = opened.source.pageCount
                    _state.update {
                        it.copy(
                            isLoading = false,
                            book = opened.book,
                            source = opened.source,
                            pageCount = count,
                            currentPage = opened.book.lastPage.coerceIn(0, (count - 1).coerceAtLeast(0)),
                            mode = ReaderMode.entries.firstOrNull { m -> m.name == opened.book.readerMode } ?: ReaderMode.PAGED_RTL,
                            error = if (count == 0) "No readable pages were found in this file" else null,
                        )
                    }
                }
                .onFailure { error ->
                    Timber.e(error, "ReaderViewModel: open failed")
                    _state.update { it.copy(isLoading = false, error = error.message ?: "Could not open this file") }
                }
        }
    }

    fun onAction(action: ReaderAction) {
        when (action) {
            is ReaderAction.PageChanged -> {
                if (action.page == _state.value.currentPage) return
                _state.update { it.copy(currentPage = action.page) }
                viewModelScope.launch(ioDispatcher) { repository.saveProgress(bookId, action.page) }
            }
            is ReaderAction.SetMode -> {
                _state.update { it.copy(mode = action.mode) }
                viewModelScope.launch(ioDispatcher) { repository.setReaderMode(bookId, action.mode) }
            }
            ReaderAction.ToggleChrome -> _state.update { it.copy(chromeVisible = !it.chromeVisible) }
            ReaderAction.Retry -> load()
        }
    }

    override fun onCleared() {
        _state.value.source?.close()
        super.onCleared()
    }
}
