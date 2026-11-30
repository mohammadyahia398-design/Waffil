package com.waffil.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.backup.BackupRepository
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.downloads.DownloadRepository
import com.waffil.app.data.repository.LibraryRepository
import com.waffil.app.data.settings.Settings
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.settings.ThemeMode
import com.waffil.app.data.settings.UpdateInterval
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class SettingsState(
    val settings: Settings = Settings(),
    val isBusy: Boolean = false,
    val message: String? = null,
    val downloadedChapters: Int = 0,
    val downloadBytes: Long = 0L,
)

sealed interface SettingsAction {
    data class SetDefaultMode(val mode: ReaderMode) : SettingsAction
    data class SetKeepScreenOn(val enabled: Boolean) : SettingsAction
    data class SetTheme(val theme: ThemeMode) : SettingsAction
    data class SetAppLock(val enabled: Boolean) : SettingsAction
    data class ExportBackup(val target: Uri) : SettingsAction
    data class RestoreBackup(val source: Uri) : SettingsAction
    data object ClearCache : SettingsAction
    data class SetDeleteReadDownloads(val enabled: Boolean) : SettingsAction
    data object DeleteAllDownloads : SettingsAction
    data class SetUpdateInterval(val interval: UpdateInterval) : SettingsAction
    data class SetUpdateWifiOnly(val enabled: Boolean) : SettingsAction
    data class SetUpdateCharging(val enabled: Boolean) : SettingsAction
    data object DismissMessage : SettingsAction
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository,
    private val bookRepository: LibraryRepository,
    private val downloads: DownloadRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            settingsRepository.settings
                .catch { error ->
                    Timber.e(error, "SettingsViewModel: observe failed")
                    _state.update { it.copy(message = error.message) }
                }
                .collect { settings -> _state.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch(ioDispatcher) {
            downloads.observeDownloadedCount()
                .catch { Timber.e(it, "SettingsViewModel: downloads count failed") }
                .collect { count ->
                    val bytes = downloads.totalBytes()
                    _state.update { it.copy(downloadedChapters = count, downloadBytes = bytes) }
                }
        }
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetDefaultMode -> launchIo { settingsRepository.setDefaultReaderMode(action.mode) }
            is SettingsAction.SetKeepScreenOn -> launchIo { settingsRepository.setKeepScreenOn(action.enabled) }
            is SettingsAction.SetTheme -> launchIo { settingsRepository.setTheme(action.theme) }
            is SettingsAction.SetAppLock -> launchIo { settingsRepository.setAppLock(action.enabled) }
            is SettingsAction.ExportBackup -> runBusy("Backup failed") {
                backupRepository.export(action.target).onSuccess { n -> report("Backed up $n titles") }
            }
            is SettingsAction.RestoreBackup -> runBusy("Restore failed") {
                backupRepository.restore(action.source).onSuccess { s ->
                    report("Restored ${s.matched} titles" + if (s.skipped > 0) ", ${s.skipped} not in your library yet" else "")
                }
            }
            SettingsAction.ClearCache -> runBusy("Could not clear cache") {
                runCatching { bookRepository.clearCaches() }.onSuccess { report("Cache cleared") }
            }
            is SettingsAction.SetDeleteReadDownloads -> launchIo { settingsRepository.setDeleteReadDownloads(action.enabled) }
            SettingsAction.DeleteAllDownloads -> runBusy("Could not delete downloads") {
                runCatching { downloads.clearAll() }.onSuccess { report("All downloads deleted") }
            }
            is SettingsAction.SetUpdateInterval -> launchIo { settingsRepository.setUpdateInterval(action.interval) }
            is SettingsAction.SetUpdateWifiOnly -> launchIo { settingsRepository.setUpdateWifiOnly(action.enabled) }
            is SettingsAction.SetUpdateCharging -> launchIo { settingsRepository.setUpdateCharging(action.enabled) }
            SettingsAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun report(message: String) = _state.update { it.copy(message = message) }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            runCatching { block() }.onFailure { error ->
                Timber.e(error, "SettingsViewModel: save failed")
                report(error.message ?: "Could not save")
            }
        }
    }

    private fun runBusy(failureMessage: String, block: suspend () -> Result<*>) {
        viewModelScope.launch(ioDispatcher) {
            _state.update { it.copy(isBusy = true) }
            block().onFailure { error ->
                Timber.e(error, "SettingsViewModel: $failureMessage")
                report("$failureMessage: ${error.message}")
            }
            _state.update { it.copy(isBusy = false) }
        }
    }
}
