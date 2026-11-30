package com.waffil.app.ui.extensions

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.data.extensions.ExtensionIndexParser
import com.waffil.app.data.extensions.ExtensionInfo
import com.waffil.app.data.extensions.ExtensionInstaller
import com.waffil.app.data.extensions.ExtensionRegistry
import com.waffil.app.data.extensions.ExtensionRepository
import com.waffil.app.data.extensions.FetchResult
import com.waffil.app.data.extensions.InstalledExtension
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExtensionsState(
    val repoInput: String = "",
    val indexUrl: String = "",
    val extensions: List<ExtensionInfo> = emptyList(),
    val installed: Map<String, InstalledExtension> = emptyMap(),
    val loadErrors: Map<String, String> = emptyMap(),
    val busy: Set<String> = emptySet(),
    val query: String = "",
    val showNsfw: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

sealed interface ExtensionsAction {
    data class RepoChanged(val value: String) : ExtensionsAction
    data object Load : ExtensionsAction
    data class QueryChanged(val value: String) : ExtensionsAction
    data class ShowNsfw(val value: Boolean) : ExtensionsAction
    data class Install(val extension: ExtensionInfo) : ExtensionsAction
    data class Uninstall(val pkg: String) : ExtensionsAction
    data object RefreshInstalled : ExtensionsAction
    data object DismissMessage : ExtensionsAction
}

sealed interface ExtensionsEvent {
    data class Launch(val intent: Intent) : ExtensionsEvent
}

class ExtensionsViewModel(
    private val repository: ExtensionRepository,
    private val installer: ExtensionInstaller,
    private val registry: ExtensionRegistry,
) : ViewModel() {

    private var loadJob: Job? = null

    private val _state = MutableStateFlow(ExtensionsState())
    val state: StateFlow<ExtensionsState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ExtensionsEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ExtensionsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            registry.errors.collect { errors -> _state.update { it.copy(loadErrors = errors) } }
        }
        refreshInstalled()
        viewModelScope.launch {
            val saved = repository.repoUrl.first()
            if (saved.isNotBlank()) {
                _state.update { it.copy(repoInput = saved) }
                load()
            }
        }
    }

    fun onAction(action: ExtensionsAction) {
        when (action) {
            is ExtensionsAction.RepoChanged -> _state.update { it.copy(repoInput = action.value) }
            ExtensionsAction.Load -> load()
            is ExtensionsAction.QueryChanged -> _state.update { it.copy(query = action.value) }
            is ExtensionsAction.ShowNsfw -> _state.update { it.copy(showNsfw = action.value) }
            is ExtensionsAction.Install -> install(action.extension)
            is ExtensionsAction.Uninstall -> _events.tryEmit(ExtensionsEvent.Launch(installer.uninstallIntent(action.pkg)))
            ExtensionsAction.RefreshInstalled -> refreshInstalled()
            ExtensionsAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun refreshInstalled() {
        viewModelScope.launch {
            val map = installer.installed()
            _state.update { it.copy(installed = map) }
            registry.reload()
        }
    }

    private fun install(ext: ExtensionInfo) {
        if (ext.pkg in _state.value.busy) return
        if (!installer.canInstall()) {
            _state.update { it.copy(message = "Allow Waffil to install apps, then tap Install again.") }
            _events.tryEmit(ExtensionsEvent.Launch(installer.permissionIntent()))
            return
        }
        _state.update { it.copy(busy = it.busy + ext.pkg) }
        viewModelScope.launch {
            val file = repository.download(ext, _state.value.indexUrl)
            _state.update {
                it.copy(
                    busy = it.busy - ext.pkg,
                    message = if (file == null) "Download failed. Check your connection." else null,
                )
            }
            if (file != null) _events.emit(ExtensionsEvent.Launch(installer.installIntent(file)))
        }
    }

    private fun load() {
        val input = _state.value.repoInput
        val indexUrl = ExtensionIndexParser.indexUrl(input)
        if (indexUrl.isEmpty()) {
            _state.update { it.copy(error = "Enter a repository address first.") }
            return
        }
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            repository.saveRepoUrl(input.trim())
            when (val result = repository.fetch(indexUrl)) {
                is FetchResult.Success ->
                    _state.update {
                        it.copy(isLoading = false, indexUrl = indexUrl, extensions = result.extensions, error = null)
                    }
                is FetchResult.Failure ->
                    _state.update { it.copy(isLoading = false, extensions = emptyList(), error = result.message) }
            }
        }
    }
}
