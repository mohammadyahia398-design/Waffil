package com.waffil.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waffil.app.core.security.SecureApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.waffilSettingsDataStore by preferencesDataStore(name = "waffil_settings")

data class WaffilSettings(val chatModel: String, val imageModel: String)

interface SettingsRepository {
    val settings: Flow<WaffilSettings>
    suspend fun getSettings(): WaffilSettings
    suspend fun saveApiKey(apiKey: String)
    suspend fun getApiKey(): String?
    suspend fun clearApiKey()
    suspend fun updateChatModel(model: String)
    suspend fun updateImageModel(model: String)
}

class SettingsRepositoryImpl(
    context: Context,
    private val secureApiKeyStore: SecureApiKeyStore
) : SettingsRepository {
    private val dataStore = context.applicationContext.waffilSettingsDataStore

    override val settings: Flow<WaffilSettings> = dataStore.data.map { preferences ->
        WaffilSettings(
            chatModel = preferences[CHAT_MODEL] ?: DEFAULT_CHAT_MODEL,
            imageModel = preferences[IMAGE_MODEL] ?: DEFAULT_IMAGE_MODEL
        )
    }

    override suspend fun getSettings(): WaffilSettings = settings.first()
    override suspend fun saveApiKey(apiKey: String) {
        withContext(Dispatchers.IO) { secureApiKeyStore.save(apiKey) }
    }
    override suspend fun getApiKey(): String? =
        withContext(Dispatchers.IO) { secureApiKeyStore.read() }
    override suspend fun clearApiKey() {
        withContext(Dispatchers.IO) { secureApiKeyStore.clear() }
    }

    override suspend fun updateChatModel(model: String) {
        require(model.matches(MODEL_PATTERN)) { "Invalid model identifier." }
        dataStore.edit { it[CHAT_MODEL] = model }
    }

    override suspend fun updateImageModel(model: String) {
        require(model.matches(MODEL_PATTERN)) { "Invalid model identifier." }
        dataStore.edit { it[IMAGE_MODEL] = model }
    }

    private companion object {
        val CHAT_MODEL = stringPreferencesKey("chat_model")
        val IMAGE_MODEL = stringPreferencesKey("image_model")
        val MODEL_PATTERN = Regex("[A-Za-z0-9._-]{1,100}")
        const val DEFAULT_CHAT_MODEL = "gemini-2.5-flash"
        const val DEFAULT_IMAGE_MODEL = "gemini-3.1-flash-image"
    }
}
