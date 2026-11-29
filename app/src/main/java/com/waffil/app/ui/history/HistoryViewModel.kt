package com.waffil.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.HistoryRow
import com.waffil.app.data.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class HistoryState(
    val rows: List<HistoryRow> = emptyList(),
    val isLoading: Boolean = true,
    val message: String? = null,
)

sealed interface HistoryAction {
    data class Remove(val mangaId: Long) : HistoryAction
    data object DismissMessage : HistoryAction
}

class HistoryViewModel(
    private val repository: LibraryRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(HistoryState())
    val state: StateFlow<HistoryState> = _state.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            repository.observeHistory()
                .catch { error ->
                    Timber.e(error, "HistoryViewModel: observe failed")
                    _state.update { it.copy(isLoading = false, message = error.message) }
                }
                .collect { rows -> _state.update { it.copy(rows = rows, isLoading = false) } }
        }
    }

    fun onAction(action: HistoryAction) {
        when (action) {
            is HistoryAction.Remove -> viewModelScope.launch(ioDispatcher) {
                runCatching { repository.removeFromHistory(action.mangaId) }
                    .onFailure { error ->
                        Timber.e(error, "HistoryViewModel: remove failed")
                        _state.update { it.copy(message = error.message) }
                    }
            }
            HistoryAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }
}
