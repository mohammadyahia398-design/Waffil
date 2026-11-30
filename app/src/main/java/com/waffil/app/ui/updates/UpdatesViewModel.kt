package com.waffil.app.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.UpdateRow
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.remote.OnlineRepository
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

data class UpdatesState(
    val rows: List<UpdateRow> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
) {
    val unreadCount: Int get() = rows.count { !it.read }
}

sealed interface UpdatesAction {
    data object Refresh : UpdatesAction
    data object MarkAllRead : UpdatesAction
    data class SetRead(val chapterId: Long, val read: Boolean) : UpdatesAction
}

sealed interface UpdatesEvent {
    data class Message(val text: String) : UpdatesEvent
}

class UpdatesViewModel(
    private val db: WaffilDatabase,
    private val online: OnlineRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val io = dispatcherProvider.io()
    private val chapterDao = db.chapterDao()

    private val _state = MutableStateFlow(UpdatesState())
    val state: StateFlow<UpdatesState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<UpdatesEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UpdatesEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch(io) {
            chapterDao.observeUpdates()
                .catch { error ->
                    Timber.e(error, "UpdatesViewModel: observe failed")
                    _state.update { it.copy(isLoading = false) }
                    _events.tryEmit(UpdatesEvent.Message(error.message ?: "Could not load updates"))
                }
                .collect { rows -> _state.update { it.copy(rows = rows, isLoading = false) } }
        }
    }

    fun onAction(action: UpdatesAction) {
        when (action) {
            UpdatesAction.Refresh -> refresh()
            UpdatesAction.MarkAllRead -> launchIo { chapterDao.markAllUpdatesRead() }
            is UpdatesAction.SetRead -> launchIo { chapterDao.setRead(listOf(action.chapterId), action.read) }
        }
    }

    private fun refresh() {
        if (_state.value.isRefreshing) return
        viewModelScope.launch(io) {
            _state.update { it.copy(isRefreshing = true) }
            val text = runCatching { online.refreshAll() }.fold(
                onSuccess = { (added, failed) ->
                    val found = if (added == 0) "No new chapters" else "$added new chapter${if (added == 1) "" else "s"}"
                    found + if (failed > 0) " · $failed title${if (failed == 1) "" else "s"} failed" else ""
                },
                onFailure = { error ->
                    Timber.e(error, "UpdatesViewModel: refresh failed")
                    "Update failed: ${error.message}"
                },
            )
            _state.update { it.copy(isRefreshing = false) }
            _events.tryEmit(UpdatesEvent.Message(text))
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(io) {
            runCatching { block() }.onFailure { error ->
                Timber.e(error, "UpdatesViewModel: action failed")
                _events.tryEmit(UpdatesEvent.Message(error.message ?: "Something went wrong"))
            }
        }
    }
}
