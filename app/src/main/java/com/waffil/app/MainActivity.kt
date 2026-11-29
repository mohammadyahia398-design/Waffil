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
import com.waffil.app.ui.library.LibraryScreen
import com.waffil.app.ui.reader.ReaderScreen
import com.waffil.app.ui.settings.SettingsScreen
import com.waffil.app.ui.theme.WaffilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WaffilTheme { WaffilRoot() } }
    }
}

@Composable
private fun WaffilRoot() {
    var openBookId by rememberSaveable { mutableLongStateOf(NO_BOOK) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = openBookId != NO_BOOK || showSettings) {
        if (openBookId != NO_BOOK) openBookId = NO_BOOK else showSettings = false
    }
    when {
        openBookId != NO_BOOK -> ReaderScreen(bookId = openBookId, onBack = { openBookId = NO_BOOK })
        showSettings -> SettingsScreen(onBack = { showSettings = false })
        else -> LibraryScreen(onOpenReader = { openBookId = it }, onOpenSettings = { showSettings = true })
    }
}

private const val NO_BOOK = -1L
