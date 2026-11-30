package com.waffil.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.DownloadRow
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.downloads.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class DownloadsState(
    /** Everything not saved yet: waiting, running, paused and failed chapters. */
    val rows: List<DownloadRow> = emptyList(),
    val downloaded: Int = 0,
    val bytes: Long = 0L,
    val message: String? = null,
) {
    val hasActive: Boolean
        get() = rows.any { it.download.state == DownloadStatus.QUEUED || it.download.state == DownloadStatus.DOWNLOADING }
    val hasPaused: Boolean get() = rows.any { it.download.state == DownloadStatus.PAUSED }
    val hasFailed: Boolean get() = rows.any { it.download.state == DownloadStatus.FAILED }
}

sealed interface DownloadsAction {
    data object PauseAll : DownloadsAction
    data object ResumeAll : DownloadsAction
    data object RetryFailed : DownloadsAction
    data object ClearAll : DownloadsAction
    data class Cancel(val chapterId: Long) : DownloadsAction
    data class Retry(val chapterId: Long) : DownloadsAction
    data object DismissMessage : DownloadsAction
}

class DownloadsViewModel(
    private val downloads: DownloadRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(DownloadsState())
    val state: StateFlow<DownloadsState> = _state.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            downloads.observeQueue()
                .catch { error ->
                    Timber.e(error, "DownloadsViewModel: queue failed")
                    _state.update { it.copy(message = error.message) }
                }
                .collect { rows -> _state.update { it.copy(rows = rows) } }
        }
        viewModelScope.launch(ioDispatcher) {
            downloads.observeDownloadedCount()
                .catch { Timber.e(it, "DownloadsViewModel: count failed") }
                .collect { count ->
                    val bytes = downloads.totalBytes()
                    _state.update { it.copy(downloaded = count, bytes = bytes) }
                }
        }
    }

    fun onAction(action: DownloadsAction) {
        when (action) {
            DownloadsAction.PauseAll -> launchIo { downloads.pauseAll() }
            DownloadsAction.ResumeAll -> launchIo { downloads.resumeAll() }
            DownloadsAction.RetryFailed -> launchIo { downloads.retryAllFailed() }
            DownloadsAction.ClearAll -> launchIo {
                downloads.clearAll()
                _state.update { it.copy(message = "All downloads deleted") }
            }
            is DownloadsAction.Cancel -> launchIo { downloads.delete(listOf(action.chapterId)) }
            is DownloadsAction.Retry -> launchIo { downloads.retry(action.chapterId) }
            DownloadsAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            runCatching { block() }.onFailure { error ->
                Timber.e(error, "DownloadsViewModel: operation failed")
                _state.update { it.copy(message = error.message) }
            }
        }
    }
}
