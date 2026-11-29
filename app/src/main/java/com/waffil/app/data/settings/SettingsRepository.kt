package com.waffil.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waffil.app.data.db.ReaderMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), AMOLED("AMOLED") }

data class Settings(
    val defaultReaderMode: ReaderMode = ReaderMode.PAGED_RTL,
    val keepScreenOn: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

private val Context.settingsStore by preferencesDataStore(name = "waffil_settings")

class SettingsRepository(private val context: Context) {
    private val modeKey = stringPreferencesKey("default_reader_mode")
    private val keepOnKey = booleanPreferencesKey("keep_screen_on")
    private val themeKey = stringPreferencesKey("theme")

    val settings: Flow<Settings> = context.settingsStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun setDefaultReaderMode(mode: ReaderMode) {
        context.settingsStore.edit { it[modeKey] = mode.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.settingsStore.edit { it[keepOnKey] = enabled }
    }

    suspend fun setTheme(theme: ThemeMode) {
        context.settingsStore.edit { it[themeKey] = theme.name }
    }

    private fun Preferences.toSettings() = Settings(
        defaultReaderMode = ReaderMode.entries.firstOrNull { it.name == this[modeKey] } ?: ReaderMode.PAGED_RTL,
        keepScreenOn = this[keepOnKey] ?: true,
        theme = ThemeMode.entries.firstOrNull { it.name == this[themeKey] } ?: ThemeMode.SYSTEM,
    )
}
