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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One repository in the user's list, with what the last load found. */
data class RepoEntry(
    val input: String,
    val indexUrl: String,
    val label: String,
    val error: String? = null,
    val count: Int = 0,
)

data class ExtensionsState(
    val repos: List<RepoEntry> = emptyList(),
    val selectedRepo: String? = null,
    val showAddDialog: Boolean = false,
    val repoInput: String = "",
    val extensions: List<ExtensionInfo> = emptyList(),
    val installed: Map<String, InstalledExtension> = emptyMap(),
    val loadErrors: Map<String, String> = emptyMap(),
    val busy: Set<String> = emptySet(),
    val query: String = "",
    val showNsfw: Boolean = false,
    val isLoading: Boolean = false,
    val message: String? = null,
)

sealed interface ExtensionsAction {
    data object OpenAddDialog : ExtensionsAction
    data object CloseAddDialog : ExtensionsAction
    data class RepoChanged(val value: String) : ExtensionsAction
    data object ConfirmAdd : ExtensionsAction
    data class RemoveRepo(val input: String) : ExtensionsAction
    data class SelectRepo(val indexUrl: String?) : ExtensionsAction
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
            val saved = repository.currentRepos()
            if (saved.isNotEmpty()) {
                _state.update { it.copy(repos = saved.map { entryFor(it) }) }
                load()
            }
        }
    }

    fun onAction(action: ExtensionsAction) {
        when (action) {
            ExtensionsAction.OpenAddDialog -> _state.update { it.copy(showAddDialog = true, repoInput = "") }
            ExtensionsAction.CloseAddDialog -> _state.update { it.copy(showAddDialog = false) }
            is ExtensionsAction.RepoChanged -> _state.update { it.copy(repoInput = action.value) }
            ExtensionsAction.ConfirmAdd -> addRepo()
            is ExtensionsAction.RemoveRepo -> removeRepo(action.input)
            is ExtensionsAction.SelectRepo -> _state.update { it.copy(selectedRepo = action.indexUrl) }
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
            val file = repository.download(ext)
            _state.update {
                it.copy(
                    busy = it.busy - ext.pkg,
                    message = if (file == null) "Download failed. Check your connection." else null,
                )
            }
            if (file != null) _events.emit(ExtensionsEvent.Launch(installer.installIntent(file)))
        }
    }

    private fun entryFor(input: String): RepoEntry {
        val indexUrl = ExtensionIndexParser.indexUrl(input)
        val label = if (indexUrl.isEmpty()) input else ExtensionIndexParser.repoLabel(indexUrl)
        return RepoEntry(input = input, indexUrl = indexUrl, label = label)
    }

    private fun addRepo() {
        val input = _state.value.repoInput.trim()
        val indexUrl = ExtensionIndexParser.indexUrl(input)
        when {
            indexUrl.isEmpty() ->
                _state.update { it.copy(message = "Enter a repository address first.") }
            _state.value.repos.any { it.indexUrl == indexUrl } ->
                _state.update { it.copy(showAddDialog = false, message = "This repository is already added.") }
            else -> {
                _state.update { it.copy(showAddDialog = false, repos = it.repos + entryFor(input)) }
                viewModelScope.launch {
                    repository.addRepo(input)
                    load()
                }
            }
        }
    }

    private fun removeRepo(input: String) {
        val removed = _state.value.repos.firstOrNull { it.input == input } ?: return
        loadJob?.cancel()
        _state.update {
            it.copy(
                repos = it.repos - removed,
                extensions = it.extensions.filter { ext -> ext.repoUrl != removed.indexUrl },
                selectedRepo = it.selectedRepo?.takeIf { sel -> sel != removed.indexUrl },
                isLoading = false,
            )
        }
        viewModelScope.launch { repository.removeRepo(input) }
    }

    /** Loads all repositories together and merges their extensions into one list. */
    private fun load() {
        val inputs = _state.value.repos.map { it.input }
        loadJob?.cancel()
        if (inputs.isEmpty()) {
            _state.update { it.copy(isLoading = false, extensions = emptyList()) }
            return
        }
        _state.update { it.copy(isLoading = true) }
        loadJob = viewModelScope.launch {
            val results = repository.fetchAll(inputs)
            val entries = results.map { r ->
                val ok = r.result as? FetchResult.Success
                RepoEntry(
                    input = r.input,
                    indexUrl = r.indexUrl,
                    label = r.label,
                    error = (r.result as? FetchResult.Failure)?.message,
                    count = ok?.extensions?.size ?: 0,
                )
            }
            val merged = results
                .flatMap { (it.result as? FetchResult.Success)?.extensions.orEmpty() }
                .sortedBy { it.displayName.lowercase() }
            _state.update { s ->
                s.copy(
                    isLoading = false,
                    repos = entries,
                    extensions = merged,
                    selectedRepo = s.selectedRepo?.takeIf { sel -> entries.any { it.indexUrl == sel } },
                )
            }
        }
    }
}
