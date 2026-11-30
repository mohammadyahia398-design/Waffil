package com.waffil.app.ui.extensions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.data.extensions.ExtensionIndexParser
import com.waffil.app.data.extensions.ExtensionInfo
import com.waffil.app.data.extensions.ExtensionRepository
import com.waffil.app.data.extensions.FetchResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExtensionsState(
    val repoInput: String = "",
    val extensions: List<ExtensionInfo> = emptyList(),
    val query: String = "",
    val showNsfw: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
)

sealed interface ExtensionsAction {
    data class RepoChanged(val value: String) : ExtensionsAction
    data object Load : ExtensionsAction
    data class QueryChanged(val value: String) : ExtensionsAction
    data class ShowNsfw(val value: Boolean) : ExtensionsAction
}

class ExtensionsViewModel(private val repository: ExtensionRepository) : ViewModel() {

    private var loadJob: Job? = null

    private val _state = MutableStateFlow(ExtensionsState())
    val state: StateFlow<ExtensionsState> = _state.asStateFlow()

    init {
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
                    _state.update { it.copy(isLoading = false, extensions = result.extensions, error = null) }
                is FetchResult.Failure ->
                    _state.update { it.copy(isLoading = false, extensions = emptyList(), error = result.message) }
            }
        }
    }
}
