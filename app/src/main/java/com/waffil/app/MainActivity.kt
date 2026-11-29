package com.waffil.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.waffil.app.ui.history.HistoryScreen
import com.waffil.app.ui.library.LibraryScreen
import com.waffil.app.ui.manga.MangaScreen
import com.waffil.app.ui.reader.ReaderScreen
import com.waffil.app.ui.settings.SettingsScreen
import com.waffil.app.ui.theme.WaffilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WaffilTheme { WaffilRoot() } }
    }
}

/** Screens stack as: library -> (history | settings) -> manga -> reader. */
@Composable
private fun WaffilRoot() {
    var chapterId by rememberSaveable { mutableLongStateOf(NONE) }
    var mangaId by rememberSaveable { mutableLongStateOf(NONE) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    fun back() {
        when {
            chapterId != NONE -> chapterId = NONE
            mangaId != NONE -> mangaId = NONE
            showHistory -> showHistory = false
            showSettings -> showSettings = false
        }
    }
    BackHandler(enabled = chapterId != NONE || mangaId != NONE || showHistory || showSettings) { back() }

    when {
        chapterId != NONE -> ReaderScreen(chapterId = chapterId, onBack = { back() })
        mangaId != NONE -> MangaScreen(mangaId = mangaId, onOpenChapter = { chapterId = it }, onBack = { back() })
        showHistory -> HistoryScreen(onOpenChapter = { chapterId = it }, onBack = { back() })
        showSettings -> SettingsScreen(onBack = { back() })
        else -> LibraryScreen(
            onOpenManga = { mangaId = it },
            onOpenHistory = { showHistory = true },
            onOpenSettings = { showSettings = true },
        )
    }
}

private const val NONE = -1L
