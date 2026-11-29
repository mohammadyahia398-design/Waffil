package com.waffil.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waffil.app.core.security.SecureApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.waffilSettingsDataStore by preferencesDataStore(name = "waffil_settings")

data class WaffilSettings(
    val chatModel: String,
    val imageModel: String,
    val chatProviderId: String = "gemini",
    val imageProviderId: String = "gemini",
    val openRouterModel: String = "meta-llama/llama-3.3-70b-instruct",
    val civitaiChatModel: String = "openai/gpt-oss-120b",
    val civitaiModelAir: String = "urn:air:sdxl:checkpoint:civitai:101055@128078",
    val comfyUiBaseUrl: String = "",
    val comfyUiWorkflowJson: String = "{}",
    val comfyUiPositivePromptNode: String = "6",
    val adultModeEnabled: Boolean = false,
    val characterName: String = "",
    val characterAge: Int = 21,
    val characterDescription: String = "",
    val characterInstructions: String = "",
    val characterMemory: String = ""
)

interface SettingsRepository {
    val settings: Flow<WaffilSettings>
    suspend fun getSettings(): WaffilSettings
    suspend fun saveApiKey(apiKey: String)
    suspend fun getApiKey(): String?
    suspend fun clearApiKey()
    suspend fun updateChatModel(model: String)
    suspend fun updateImageModel(model: String)
    suspend fun updateChatProvider(providerId: String)
    suspend fun updateImageProvider(providerId: String)
    suspend fun updateOpenRouterModel(model: String)
    suspend fun updateCivitaiChatModel(model: String)
    suspend fun updateCivitaiModelAir(modelAir: String)
    suspend fun updateComfyUiBaseUrl(url: String)
    suspend fun updateComfyUiWorkflow(json: String, positivePromptNode: String)
    suspend fun setAdultModeEnabled(enabled: Boolean)
    suspend fun updateRoleplayCharacter(name: String, age: Int, description: String, instructions: String, memory: String)
}

class SettingsRepositoryImpl(
    context: Context,
    private val secureApiKeyStore: SecureApiKeyStore
) : SettingsRepository {
    private val dataStore = context.applicationContext.waffilSettingsDataStore

    override val settings: Flow<WaffilSettings> = dataStore.data.map { preferences ->
        WaffilSettings(
            chatModel = preferences[CHAT_MODEL] ?: DEFAULT_CHAT_MODEL,
            imageModel = preferences[IMAGE_MODEL] ?: DEFAULT_IMAGE_MODEL,
            chatProviderId = preferences[CHAT_PROVIDER] ?: "gemini",
            imageProviderId = preferences[IMAGE_PROVIDER] ?: "gemini",
            openRouterModel = preferences[OPENROUTER_MODEL] ?: DEFAULT_OPENROUTER_MODEL,
            civitaiChatModel = preferences[CIVITAI_CHAT_MODEL] ?: DEFAULT_CIVITAI_CHAT_MODEL,
            civitaiModelAir = preferences[CIVITAI_MODEL] ?: DEFAULT_CIVITAI_MODEL,
            comfyUiBaseUrl = preferences[COMFY_URL] ?: "",
            comfyUiWorkflowJson = preferences[COMFY_WORKFLOW] ?: "{}",
            comfyUiPositivePromptNode = preferences[COMFY_POSITIVE_NODE] ?: "6",
            adultModeEnabled = preferences[ADULT_MODE] ?: false,
            characterName = preferences[CHARACTER_NAME] ?: "",
            characterAge = preferences[CHARACTER_AGE]?.toIntOrNull() ?: 21,
            characterDescription = preferences[CHARACTER_DESCRIPTION] ?: "",
            characterInstructions = preferences[CHARACTER_INSTRUCTIONS] ?: "",
            characterMemory = preferences[CHARACTER_MEMORY] ?: ""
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

    override suspend fun updateChatProvider(providerId: String) {
        require(providerId in CHAT_PROVIDERS) { "Unsupported chat provider." }
        dataStore.edit { it[CHAT_PROVIDER] = providerId }
    }

    override suspend fun updateImageProvider(providerId: String) {
        require(providerId in IMAGE_PROVIDERS) { "Unsupported image provider." }
        dataStore.edit { it[IMAGE_PROVIDER] = providerId }
    }

    override suspend fun updateOpenRouterModel(model: String) {
        require(model.matches(OPENROUTER_MODEL_PATTERN)) { "Invalid OpenRouter model slug." }
        dataStore.edit { it[OPENROUTER_MODEL] = model }
    }

    override suspend fun updateCivitaiChatModel(model: String) {
        require(model.matches(OPENROUTER_MODEL_PATTERN)) { "Invalid Civitai chat model identifier." }
        dataStore.edit { it[CIVITAI_CHAT_MODEL] = model }
    }

    override suspend fun updateCivitaiModelAir(modelAir: String) {
        require(modelAir.startsWith("urn:air:") && modelAir.length <= 240) { "Invalid Civitai AIR model identifier." }
        dataStore.edit { it[CIVITAI_MODEL] = modelAir }
    }

    override suspend fun updateComfyUiBaseUrl(url: String) {
        val value = url.trim().trimEnd('/')
        require(value.isEmpty() || value.startsWith("https://")) {
            "ComfyUI must use HTTPS. Plain HTTP endpoints are disabled for security."
        }
        require(value.length <= 500) { "ComfyUI URL is too long." }
        dataStore.edit { it[COMFY_URL] = value }
    }

    override suspend fun setAdultModeEnabled(enabled: Boolean) {
        dataStore.edit { it[ADULT_MODE] = enabled }
    }

    override suspend fun updateRoleplayCharacter(name: String, age: Int, description: String, instructions: String, memory: String) {
        require(age in 18..100) { "Roleplay character must be an adult aged 18 or older." }
        require(name.length <= 100 && description.length <= 4000 && instructions.length <= 4000 && memory.length <= 6000) {
            "Character profile or memory is too long."
        }
        dataStore.edit {
            it[CHARACTER_NAME] = name.trim()
            it[CHARACTER_AGE] = age.toString()
            it[CHARACTER_DESCRIPTION] = description.trim()
            it[CHARACTER_INSTRUCTIONS] = instructions.trim()
            it[CHARACTER_MEMORY] = memory.trim()
        }
    }

    override suspend fun updateComfyUiWorkflow(json: String, positivePromptNode: String) {
        require(json.length <= 1_000_000) { "ComfyUI workflow is too large." }
        require(positivePromptNode.matches(Regex("[A-Za-z0-9_-]{1,40}"))) { "Invalid prompt node ID." }
        // Validate JSON before persisting user-provided workflow data.
        org.json.JSONObject(json)
        dataStore.edit {
            it[COMFY_WORKFLOW] = json
            it[COMFY_POSITIVE_NODE] = positivePromptNode
        }
    }

    private companion object {
        val CHAT_MODEL = stringPreferencesKey("chat_model")
        val IMAGE_MODEL = stringPreferencesKey("image_model")
        val CHAT_PROVIDER = stringPreferencesKey("chat_provider")
        val IMAGE_PROVIDER = stringPreferencesKey("image_provider")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val CIVITAI_MODEL = stringPreferencesKey("civitai_model_air")
        val CIVITAI_CHAT_MODEL = stringPreferencesKey("civitai_chat_model")
        val COMFY_URL = stringPreferencesKey("comfyui_base_url")
        val COMFY_WORKFLOW = stringPreferencesKey("comfyui_workflow_json")
        val COMFY_POSITIVE_NODE = stringPreferencesKey("comfyui_positive_prompt_node")
        val ADULT_MODE = booleanPreferencesKey("adult_mode_enabled")
        val CHARACTER_NAME = stringPreferencesKey("roleplay_character_name")
        val CHARACTER_AGE = stringPreferencesKey("roleplay_character_age")
        val CHARACTER_DESCRIPTION = stringPreferencesKey("roleplay_character_description")
        val CHARACTER_INSTRUCTIONS = stringPreferencesKey("roleplay_character_instructions")
        val CHARACTER_MEMORY = stringPreferencesKey("roleplay_character_memory")
        val MODEL_PATTERN = Regex("[A-Za-z0-9._-]{1,100}")
        val OPENROUTER_MODEL_PATTERN = Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._:-]+")
        val CHAT_PROVIDERS = setOf("gemini", "openrouter", "civitai")
        val IMAGE_PROVIDERS = setOf("gemini", "civitai", "comfyui")
        const val DEFAULT_CHAT_MODEL = "gemini-2.5-flash"
        const val DEFAULT_IMAGE_MODEL = "gemini-3.1-flash-image"
        const val DEFAULT_OPENROUTER_MODEL = "meta-llama/llama-3.3-70b-instruct"
        const val DEFAULT_CIVITAI_CHAT_MODEL = "openai/gpt-oss-120b"
        const val DEFAULT_CIVITAI_MODEL = "urn:air:sdxl:checkpoint:civitai:101055@128078"
    }
}
