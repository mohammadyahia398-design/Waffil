package com.waffil.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.repository.BookRepository
import com.waffil.app.data.source.ReaderFormats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class LibraryState(
    val books: List<BookEntity> = emptyList(),
    val isLoading: Boolean = true,
    val query: String = "",
    val category: CategoryFilter = CategoryFilter.All,
    val sort: SortOrder = SortOrder.RECENT,
    val message: String? = null,
) {
    val visibleBooks: List<BookEntity> get() = applyLibraryFilters(books, query, category, sort)
    val categories: List<String> get() = books.mapNotNull { it.category }.distinct().sorted()
}

sealed interface LibraryAction {
    data class AddFiles(val uris: List<Uri>) : LibraryAction
    data class Open(val book: BookEntity) : LibraryAction
    data class Remove(val book: BookEntity) : LibraryAction
    data class ToggleFavorite(val book: BookEntity) : LibraryAction
    data class SetCategory(val book: BookEntity, val name: String?) : LibraryAction
    data class SetQuery(val query: String) : LibraryAction
    data class SetCategoryFilter(val filter: CategoryFilter) : LibraryAction
    data class SetSort(val sort: SortOrder) : LibraryAction
    data object DismissMessage : LibraryAction
}

sealed interface LibraryEvent {
    data class OpenReader(val bookId: Long) : LibraryEvent
    data class OpenExternal(val uri: Uri) : LibraryEvent
}

class LibraryViewModel(
    private val repository: BookRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch(ioDispatcher) { repository.migrateLegacyPreferences() }
        observeBooks()
    }

    private fun observeBooks() {
        viewModelScope.launch(ioDispatcher) {
            repository.observeBooks()
                .catch { error ->
                    Timber.e(error, "LibraryViewModel: observeBooks failed")
                    _state.update { it.copy(isLoading = false, message = error.message) }
                }
                .collect { books -> _state.update { it.copy(books = books, isLoading = false) } }
        }
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.AddFiles -> addFiles(action.uris)
            is LibraryAction.Open -> open(action.book)
            is LibraryAction.Remove -> launchIo { repository.remove(action.book) }
            is LibraryAction.ToggleFavorite -> launchIo { repository.setFavorite(action.book.id, !action.book.favorite) }
            is LibraryAction.SetCategory -> launchIo { repository.setCategory(action.book.id, action.name) }
            is LibraryAction.SetQuery -> _state.update { it.copy(query = action.query) }
            is LibraryAction.SetCategoryFilter -> _state.update { it.copy(category = action.filter) }
            is LibraryAction.SetSort -> _state.update { it.copy(sort = action.sort) }
            LibraryAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun open(book: BookEntity) {
        _events.tryEmit(
            if (book.format in ReaderFormats) LibraryEvent.OpenReader(book.id) else LibraryEvent.OpenExternal(Uri.parse(book.uri))
        )
    }

    private fun addFiles(uris: List<Uri>) {
        viewModelScope.launch(ioDispatcher) {
            repository.addBooks(uris)
                .onSuccess { added ->
                    if (added == 0) _state.update { it.copy(message = "No new supported files were added") }
                }
                .onFailure { error ->
                    Timber.e(error, "LibraryViewModel: addBooks failed")
                    _state.update { it.copy(message = error.message ?: "Could not add files") }
                }
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            runCatching { block() }.onFailure { error ->
                Timber.e(error, "LibraryViewModel: operation failed")
                _state.update { it.copy(message = error.message) }
            }
        }
    }
}
