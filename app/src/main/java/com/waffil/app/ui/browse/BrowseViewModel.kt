package com.waffil.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.remote.BrowseFilters
import com.waffil.app.data.remote.OnlineRepository
import com.waffil.app.data.remote.RemoteManga
import com.waffil.app.data.remote.SourceTag
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/** Pseudo source id that searches every source at once. */
const val ALL_SOURCES = "all"

data class SourceItem(val id: String, val name: String)

/** One source's answer in a search across all sources. */
data class SourceResults(
    val sourceId: String,
    val sourceName: String,
    val items: List<RemoteManga> = emptyList(),
    val isLoading: Boolean = true,
    val failed: Boolean = false,
)

/** The title opened in the preview sheet. */
data class Preview(
    val manga: RemoteManga,
    val sourceId: String,
    val libraryId: Long? = null,
    val isLoadingDetails: Boolean = true,
    val isAdding: Boolean = false,
)

data class BrowseState(
    val sources: List<SourceItem> = emptyList(),
    val sourceId: String = "",
    val query: String = "",
    val items: List<RemoteManga> = emptyList(),
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val filters: BrowseFilters = BrowseFilters(),
    val supportsFilters: Boolean = false,
    val tags: List<SourceTag> = emptyList(),
    val isLoadingTags: Boolean = false,
    val globalResults: List<SourceResults> = emptyList(),
    val preview: Preview? = null,
    val message: String? = null,
)

sealed interface BrowseAction {
    data class SelectSource(val id: String) : BrowseAction
    data class QueryChanged(val query: String) : BrowseAction
    data object Search : BrowseAction
    data object LoadMore : BrowseAction
    data object Retry : BrowseAction
    data class SetFilters(val filters: BrowseFilters) : BrowseAction
    data object LoadTags : BrowseAction
    data class OpenPreview(val manga: RemoteManga, val sourceId: String) : BrowseAction
    data object ClosePreview : BrowseAction
    data object AddToLibrary : BrowseAction
    data object OpenInLibrary : BrowseAction
    data object DismissMessage : BrowseAction
}

sealed interface BrowseEvent {
    data class OpenManga(val mangaId: Long) : BrowseEvent
}

class BrowseViewModel(
    private val repository: OnlineRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()
    private var loadJob: Job? = null

    private val _state = MutableStateFlow(
        repository.sources.firstOrNull().let { first ->
            BrowseState(
                sources = repository.sources.map { SourceItem(it.id, it.name) },
                sourceId = first?.id.orEmpty(),
                supportsFilters = first?.supportsFilters == true,
            )
        }
    )
    val state: StateFlow<BrowseState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<BrowseEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<BrowseEvent> = _events.asSharedFlow()

    init {
        load(reset = true)
        // Sources of installed extensions appear after they finish loading.
        viewModelScope.launch {
            repository.sourcesFlow.collect { list ->
                val current = _state.value.sourceId
                val keep = list.any { it.id == current }
                _state.update {
                    it.copy(
                        sources = list.map { s -> SourceItem(s.id, s.name) },
                        sourceId = if (keep) current else list.firstOrNull()?.id.orEmpty(),
                    )
                }
                if (!keep) load(reset = true)
            }
        }
    }

    fun onAction(action: BrowseAction) {
        when (action) {
            is BrowseAction.SelectSource -> selectSource(action.id)
            is BrowseAction.QueryChanged -> _state.update { it.copy(query = action.query) }
            BrowseAction.Search -> load(reset = true)
            BrowseAction.LoadMore -> {
                val s = _state.value
                if (s.sourceId != ALL_SOURCES && !s.isLoading && s.hasNextPage && s.error == null) load(reset = false)
            }
            BrowseAction.Retry -> load(reset = _state.value.items.isEmpty())
            is BrowseAction.SetFilters -> {
                if (action.filters == _state.value.filters) return
                _state.update { it.copy(filters = action.filters) }
                load(reset = true)
            }
            BrowseAction.LoadTags -> loadTags()
            is BrowseAction.OpenPreview -> openPreview(action.manga, action.sourceId)
            BrowseAction.ClosePreview -> _state.update { it.copy(preview = null) }
            BrowseAction.AddToLibrary -> addToLibrary()
            BrowseAction.OpenInLibrary -> _state.value.preview?.libraryId?.let { id ->
                _state.update { it.copy(preview = null) }
                _events.tryEmit(BrowseEvent.OpenManga(id))
            }
            BrowseAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun selectSource(id: String) {
        if (id == _state.value.sourceId) return
        val supports = id != ALL_SOURCES && repository.supportsFilters(id)
        _state.update {
            it.copy(
                sourceId = id,
                supportsFilters = supports,
                // A source that cannot filter would silently ignore these, so do not carry them over.
                filters = if (supports) it.filters else BrowseFilters(),
                tags = emptyList(),
                globalResults = emptyList(),
            )
        }
        load(reset = true)
    }

    private fun load(reset: Boolean) {
        loadJob?.cancel()
        val s = _state.value
        if (s.sourceId == ALL_SOURCES) {
            searchAll(s.query)
            return
        }
        val page = if (reset) 1 else s.page + 1
        _state.update {
            it.copy(isLoading = true, error = null, items = if (reset) emptyList() else it.items, page = if (reset) 0 else it.page)
        }
        loadJob = viewModelScope.launch(ioDispatcher) {
            repository.browse(s.sourceId, s.query, page, s.filters)
                .onSuccess { result ->
                    _state.update { cur ->
                        val known = cur.items.map { it.url }.toHashSet()
                        cur.copy(
                            isLoading = false,
                            items = cur.items + result.items.filter { it.url !in known },
                            page = page,
                            hasNextPage = result.hasNextPage,
                        )
                    }
                }
                .onFailure { error ->
                    Timber.w(error, "BrowseViewModel: load failed")
                    _state.update { it.copy(isLoading = false, error = "Could not load titles. Check your connection.") }
                }
        }
    }

    /** Searches every source in parallel; each row fills in as its source answers. */
    private fun searchAll(query: String) {
        val sources = repository.sources
        if (query.isBlank()) {
            _state.update { it.copy(globalResults = emptyList(), items = emptyList(), isLoading = false, error = null) }
            return
        }
        _state.update {
            it.copy(
                items = emptyList(),
                isLoading = false,
                error = null,
                globalResults = sources.map { source -> SourceResults(source.id, source.name) },
            )
        }
        loadJob = viewModelScope.launch(ioDispatcher) {
            sources.forEach { source ->
                launch {
                    val result = repository.browse(source.id, query, 1)
                    result.exceptionOrNull()?.let { Timber.w(it, "BrowseViewModel: search failed in ${source.id}") }
                    _state.update { cur ->
                        cur.copy(
                            globalResults = cur.globalResults.map { row ->
                                if (row.sourceId != source.id) {
                                    row
                                } else {
                                    row.copy(
                                        items = result.getOrNull()?.items.orEmpty(),
                                        isLoading = false,
                                        failed = result.isFailure,
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun loadTags() {
        val s = _state.value
        if (!s.supportsFilters || s.tags.isNotEmpty() || s.isLoadingTags) return
        _state.update { it.copy(isLoadingTags = true) }
        viewModelScope.launch(ioDispatcher) {
            repository.tags(s.sourceId)
                .onSuccess { tags -> _state.update { it.copy(tags = tags, isLoadingTags = false) } }
                .onFailure { error ->
                    Timber.w(error, "BrowseViewModel: tags failed")
                    _state.update { it.copy(isLoadingTags = false, message = "Could not load genres. Check your connection.") }
                }
        }
    }

    private fun openPreview(manga: RemoteManga, sourceId: String) {
        _state.update { it.copy(preview = Preview(manga, sourceId)) }
        viewModelScope.launch(ioDispatcher) {
            val libraryId = repository.libraryId(sourceId, manga)
            val detailed = repository.details(sourceId, manga).getOrNull()
            _state.update { s ->
                val p = s.preview
                if (p == null || p.manga.url != manga.url || p.sourceId != sourceId) s
                else s.copy(preview = p.copy(manga = detailed ?: p.manga, libraryId = libraryId, isLoadingDetails = false))
            }
        }
    }

    private fun addToLibrary() {
        val preview = _state.value.preview ?: return
        if (preview.isAdding) return
        _state.update { it.copy(preview = preview.copy(isAdding = true)) }
        viewModelScope.launch(ioDispatcher) {
            repository.addToLibrary(preview.sourceId, preview.manga)
                .onSuccess { id ->
                    _state.update { it.copy(preview = null, message = "Added to library") }
                    _events.tryEmit(BrowseEvent.OpenManga(id))
                }
                .onFailure { error ->
                    Timber.w(error, "BrowseViewModel: add failed")
                    _state.update { s ->
                        s.copy(
                            preview = s.preview?.copy(isAdding = false),
                            message = "Could not add this title. Check your connection.",
                        )
                    }
                }
        }
    }
}
