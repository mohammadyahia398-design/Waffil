package com.waffil.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.waffil.app.data.BookEntity
import com.waffil.app.data.BookRepository
import com.waffil.app.data.WaffilDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    private val repository = BookRepository(WaffilDatabase.get(appContext).bookDao())
    private val legacyPrefs = appContext.getSharedPreferences("waffil_library", Context.MODE_PRIVATE)

    private val _availability = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** null while the database is still loading. */
    val books: StateFlow<List<BookEntity>?> =
        repository.books.stateIn<List<BookEntity>?>(viewModelScope, SharingStarted.Eagerly, null)

    /** uri -> true when the file can still be read; a missing key means "not checked yet". */
    val availability: StateFlow<Map<String, Boolean>> = _availability.asStateFlow()

    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.migrateFromPreferences(legacyPrefs) { value ->
                    val uri = Uri.parse(value)
                    BookNames.resolve(BookAccess.displayName(appContext, uri), uri.lastPathSegment)
                }
            }
        }
        viewModelScope.launch {
            books.collect { list ->
                if (list == null) return@collect
                val results = withContext(Dispatchers.IO) {
                    list.associate { it.uri to BookAccess.isReadable(appContext, Uri.parse(it.uri)) }
                }
                _availability.value = results
            }
        }
    }

    fun addPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val known = books.value.orEmpty().map { it.uri }.toSet()
            var added = 0
            var skipped = 0
            var persistFailed = false
            for (uri in uris) {
                val name = BookAccess.displayName(appContext, uri)
                if (!FileTypes.isSupported(name)) {
                    skipped++
                    continue
                }
                if (uri.toString() in known) continue
                try {
                    appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    persistFailed = true
                }
                repository.add(uri.toString(), BookNames.resolve(name, uri.lastPathSegment))
                added++
            }
            AddSummary.message(added, skipped, persistFailed)?.let { _messages.tryEmit(it) }
        }
    }

    fun remove(book: BookEntity) {
        viewModelScope.launch {
            repository.remove(book.uri)
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(book.uri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun onOpened(uri: String) {
        viewModelScope.launch { repository.markOpened(uri) }
    }

    fun onUnreadable(uri: String) {
        _availability.update { it + (uri to false) }
        _messages.tryEmit("This file is no longer accessible. Remove it and add it again.")
    }

    fun postMessage(text: String) {
        _messages.tryEmit(text)
    }
}
