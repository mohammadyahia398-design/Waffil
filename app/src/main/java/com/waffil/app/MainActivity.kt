package com.waffil.app

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.settings.ThemeMode
import com.waffil.app.ui.browse.BrowseScreen
import com.waffil.app.ui.downloads.DownloadsScreen
import com.waffil.app.ui.extensions.ExtensionsScreen
import com.waffil.app.ui.history.HistoryScreen
import com.waffil.app.ui.library.LibraryScreen
import com.waffil.app.ui.lock.LockScreen
import com.waffil.app.ui.lock.shouldRelock
import com.waffil.app.ui.manga.MangaScreen
import com.waffil.app.ui.reader.ReaderScreen
import com.waffil.app.ui.settings.SettingsScreen
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.WaffilTheme
import org.koin.android.ext.android.inject

/** FragmentActivity (a ComponentActivity) is required by the biometric prompt. */
class MainActivity : FragmentActivity() {
    private val settingsRepository: SettingsRepository by inject()

    // Starts locked; cleared at once when App lock is off.
    private var locked by mutableStateOf(true)
    private var backgroundedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            locked = it.getBoolean(KEY_LOCKED, true)
            backgroundedAt = it.getLong(KEY_BACKGROUNDED_AT, 0L)
        }
        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = null)
            val current = settings
            WaffilTheme(mode = current?.theme ?: ThemeMode.SYSTEM) {
                if (current == null) {
                    // Settings not loaded yet: show nothing rather than flash the library before the lock.
                    Box(Modifier.fillMaxSize().background(Canvas))
                } else {
                    LaunchedEffect(current.appLock) { if (!current.appLock) locked = false }
                    Box(Modifier.fillMaxSize()) {
                        WaffilRoot()
                        if (current.appLock && locked) LockScreen(this@MainActivity, onUnlocked = { locked = false })
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (shouldRelock(backgroundedAt, System.currentTimeMillis())) locked = true
        backgroundedAt = 0L
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) backgroundedAt = System.currentTimeMillis()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_LOCKED, locked)
        outState.putLong(KEY_BACKGROUNDED_AT, backgroundedAt)
    }

    private companion object {
        const val KEY_LOCKED = "locked"
        const val KEY_BACKGROUNDED_AT = "backgrounded_at"
    }
}

/** Screens stack as: library -> (browse -> extensions | history | settings) -> manga -> reader. */
@Composable
private fun WaffilRoot() {
    var chapterId by rememberSaveable { mutableLongStateOf(NONE) }
    var mangaId by rememberSaveable { mutableLongStateOf(NONE) }
    var showBrowse by rememberSaveable { mutableStateOf(false) }
    var showExtensions by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showDownloads by rememberSaveable { mutableStateOf(false) }

    fun back() {
        when {
            showDownloads -> showDownloads = false
            chapterId != NONE -> chapterId = NONE
            mangaId != NONE -> mangaId = NONE
            showExtensions -> showExtensions = false
            showBrowse -> showBrowse = false
            showHistory -> showHistory = false
            showSettings -> showSettings = false
        }
    }
    BackHandler(enabled = showDownloads || chapterId != NONE || mangaId != NONE || showExtensions || showBrowse || showHistory || showSettings) { back() }

    when {
        showDownloads -> DownloadsScreen(onBack = { back() })
        chapterId != NONE -> ReaderScreen(chapterId = chapterId, onBack = { back() })
        mangaId != NONE -> MangaScreen(
            mangaId = mangaId,
            onOpenChapter = { chapterId = it },
            onBack = { back() },
            onOpenDownloads = { showDownloads = true },
        )
        showExtensions -> ExtensionsScreen(onBack = { back() })
        showBrowse -> BrowseScreen(
            onOpenManga = { mangaId = it },
            onOpenExtensions = { showExtensions = true },
            onBack = { back() },
        )
        showHistory -> HistoryScreen(onOpenChapter = { chapterId = it }, onBack = { back() })
        showSettings -> SettingsScreen(onBack = { back() }, onOpenDownloads = { showDownloads = true })
        else -> LibraryScreen(
            onOpenManga = { mangaId = it },
            onOpenBrowse = { showBrowse = true },
            onOpenHistory = { showHistory = true },
            onOpenSettings = { showSettings = true },
        )
    }
}

private const val NONE = -1L
