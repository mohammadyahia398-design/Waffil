package com.waffil.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.MangaWithStats
import com.waffil.app.data.repository.LibraryRepository
import com.waffil.app.data.repository.ScanSummary
import com.waffil.app.data.settings.LibraryDisplay
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class LibraryState(
    val items: List<MangaWithStats> = emptyList(),
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val query: String = "",
    val category: CategoryFilter = CategoryFilter.All,
    val sort: SortOrder = SortOrder.RECENT,
    val tab: ComicType = ComicType.MANGA,
    val display: LibraryDisplay = LibraryDisplay.GRID,
    val message: String? = null,
) {
    private val tabItems: List<MangaWithStats> get() = items.filter { ComicType.of(it.manga.type) == tab }
    val visibleItems: List<MangaWithStats> get() = applyLibraryFilters(tabItems, query, category, sort)
    val categories: List<String> get() = tabItems.mapNotNull { it.manga.category }.distinct().sorted()
    val tabCounts: Map<ComicType, Int> get() = countByType(items)
}

sealed interface LibraryAction {
    data class AddFiles(val uris: List<Uri>, val type: ComicType) : LibraryAction
    data class AddFolder(val treeUri: Uri, val type: ComicType) : LibraryAction
    data class SetTab(val tab: ComicType) : LibraryAction
    data class SetDisplay(val display: LibraryDisplay) : LibraryAction
    data class SetType(val mangaId: Long, val type: ComicType) : LibraryAction
    data object Refresh : LibraryAction
    data class Remove(val mangaId: Long) : LibraryAction
    data class ToggleFavorite(val item: MangaWithStats) : LibraryAction
    data class SetCategory(val mangaId: Long, val name: String?) : LibraryAction
    data class SetQuery(val query: String) : LibraryAction
    data class SetCategoryFilter(val filter: CategoryFilter) : LibraryAction
    data class SetSort(val sort: SortOrder) : LibraryAction
    data object DismissMessage : LibraryAction
}

class LibraryViewModel(
    private val repository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val ioDispatcher = dispatcherProvider.io()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) { repository.migrateLegacyPreferences() }
        observeLibrary()
        viewModelScope.launch(ioDispatcher) {
            settingsRepository.settings
                .catch { Timber.e(it, "LibraryViewModel: settings failed") }
                .collect { s -> _state.update { it.copy(display = s.libraryDisplay) } }
        }
    }

    private fun observeLibrary() {
        viewModelScope.launch(ioDispatcher) {
            repository.observeLibrary()
                .catch { error ->
                    Timber.e(error, "LibraryViewModel: observeLibrary failed")
                    _state.update { it.copy(isLoading = false, message = error.message) }
                }
                .collect { items -> _state.update { it.copy(items = items, isLoading = false) } }
        }
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.AddFiles -> {
                _state.update { it.copy(tab = action.type) }
                scan { repository.addFiles(action.uris, action.type) }
            }
            is LibraryAction.AddFolder -> {
                _state.update { it.copy(tab = action.type) }
                scan { repository.addFolder(action.treeUri, action.type) }
            }
            is LibraryAction.SetTab -> _state.update { it.copy(tab = action.tab, category = CategoryFilter.All) }
            is LibraryAction.SetType -> launchIo { repository.setType(action.mangaId, action.type) }
            is LibraryAction.SetDisplay -> {
                _state.update { it.copy(display = action.display) }
                launchIo { settingsRepository.setLibraryDisplay(action.display) }
            }
            LibraryAction.Refresh -> scan { repository.refresh() }
            is LibraryAction.Remove -> launchIo { repository.remove(action.mangaId) }
            is LibraryAction.ToggleFavorite -> launchIo { repository.setFavorite(action.item.manga.id, !action.item.manga.favorite) }
            is LibraryAction.SetCategory -> launchIo { repository.setCategory(action.mangaId, action.name) }
            is LibraryAction.SetQuery -> _state.update { it.copy(query = action.query) }
            is LibraryAction.SetCategoryFilter -> _state.update { it.copy(category = action.filter) }
            is LibraryAction.SetSort -> _state.update { it.copy(sort = action.sort) }
            LibraryAction.DismissMessage -> _state.update { it.copy(message = null) }
        }
    }

    private fun scan(block: suspend () -> Result<ScanSummary>) {
        if (_state.value.isScanning) return
        viewModelScope.launch(ioDispatcher) {
            _state.update { it.copy(isScanning = true) }
            block()
                .onSuccess { s -> _state.update { it.copy(message = summaryText(s)) } }
                .onFailure { error ->
                    Timber.e(error, "LibraryViewModel: scan failed")
                    _state.update { it.copy(message = error.message ?: "Could not read the selection") }
                }
            _state.update { it.copy(isScanning = false) }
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

internal fun summaryText(s: ScanSummary): String {
    val parts = buildList {
        if (s.newTitles > 0) add("${s.newTitles} new ${if (s.newTitles == 1) "title" else "titles"}")
        if (s.newChapters > 0) add("${s.newChapters} new ${if (s.newChapters == 1) "chapter" else "chapters"}")
    }
    val base = if (parts.isEmpty()) "Library is up to date" else parts.joinToString(", ")
    return if (s.failedFolders > 0) "$base · ${s.failedFolders} folder(s) could not be read" else base
}
