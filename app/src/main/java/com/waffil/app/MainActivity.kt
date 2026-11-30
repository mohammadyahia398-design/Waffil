package com.waffil.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.waffil.app.ui.more.MoreScreen
import com.waffil.app.ui.theme.DuoIcon
import com.waffil.app.ui.theme.DuoKind
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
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
import com.waffil.app.ui.updates.UpdatesScreen
import com.waffil.app.data.updates.EXTRA_OPEN_UPDATES
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.WaffilTheme
import org.koin.android.ext.android.inject

/** FragmentActivity (a ComponentActivity) is required by the biometric prompt. */
class MainActivity : FragmentActivity() {
    private val settingsRepository: SettingsRepository by inject()

    // Starts locked; cleared at once when App lock is off.
    private var locked by mutableStateOf(true)
    private var backgroundedAt = 0L
    // Set by the new-chapters notification; WaffilRoot switches to Updates and clears it.
    private var openUpdates by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            locked = it.getBoolean(KEY_LOCKED, true)
            backgroundedAt = it.getLong(KEY_BACKGROUNDED_AT, 0L)
        }
        if (savedInstanceState == null) openUpdates = intent.wantsUpdates()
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
                        WaffilRoot(openUpdates = openUpdates, onUpdatesOpened = { openUpdates = false })
                        if (current.appLock && locked) LockScreen(this@MainActivity, onUnlocked = { locked = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.wantsUpdates()) openUpdates = true
    }

    private fun Intent?.wantsUpdates(): Boolean = this?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true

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

/** Bottom-bar destinations. */
private enum class Tab(val label: String, val icon: DuoKind) {
    LIBRARY("Library", DuoKind.BOOK),
    UPDATES("Updates", DuoKind.UPDATES),
    HISTORY("History", DuoKind.HISTORY),
    BROWSE("Browse", DuoKind.BROWSE),
    MORE("More", DuoKind.MORE),
}

/**
 * A tab sits at the bottom; full screens stack on top of it and hide the bar:
 * tab -> (extensions | settings | downloads) -> manga -> reader.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaffilRoot(openUpdates: Boolean = false, onUpdatesOpened: () -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(Tab.LIBRARY) }
    var chapterId by rememberSaveable { mutableLongStateOf(NONE) }
    var mangaId by rememberSaveable { mutableLongStateOf(NONE) }
    var showExtensions by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showDownloads by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(openUpdates) {
        if (openUpdates) {
            showDownloads = false
            chapterId = NONE
            mangaId = NONE
            showExtensions = false
            showSettings = false
            tab = Tab.UPDATES
            onUpdatesOpened()
        }
    }

    val onTabRoot = !showDownloads && chapterId == NONE && mangaId == NONE && !showExtensions && !showSettings

    fun back() {
        when {
            showDownloads -> showDownloads = false
            chapterId != NONE -> chapterId = NONE
            mangaId != NONE -> mangaId = NONE
            showExtensions -> showExtensions = false
            showSettings -> showSettings = false
            tab != Tab.LIBRARY -> tab = Tab.LIBRARY
        }
    }
    // On a tab other than Library, Back returns to Library; on Library it leaves the app.
    BackHandler(enabled = !onTabRoot || tab != Tab.LIBRARY) { back() }

    Scaffold(
        containerColor = Canvas,
        // Each screen keeps handling its own insets; this Scaffold only reserves room for the bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (onTabRoot) WaffilBottomBar(selected = tab, onSelect = { tab = it }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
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
                showSettings -> SettingsScreen(onBack = { back() }, onOpenDownloads = { showDownloads = true })
                else -> when (tab) {
                    Tab.LIBRARY -> LibraryScreen(onOpenManga = { mangaId = it })
                    Tab.UPDATES -> UpdatesScreen(onOpenChapter = { chapterId = it })
                    Tab.HISTORY -> HistoryScreen(onOpenChapter = { chapterId = it })
                    Tab.BROWSE -> BrowseScreen(
                        onOpenManga = { mangaId = it },
                        onOpenExtensions = { showExtensions = true },
                    )
                    Tab.MORE -> MoreScreen(
                        onOpenDownloads = { showDownloads = true },
                        onOpenExtensions = { showExtensions = true },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun WaffilBottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Tab.entries.forEach { item ->
            val isSelected = item == selected
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(item) },
                icon = { DuoIcon(item.icon, tint = if (isSelected) Green else Muted) },
                label = {
                    Text(
                        item.label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) Ink else Muted,
                    )
                },
                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint),
            )
        }
    }
}

private const val NONE = -1L
