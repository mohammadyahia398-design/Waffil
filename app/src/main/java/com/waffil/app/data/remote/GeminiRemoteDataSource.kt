package com.waffil.app.data.remote

import com.waffil.app.core.security.ApiKeyRotationManager
import com.waffil.app.core.security.ProviderCredentialVault
import com.waffil.app.core.security.ProviderFailure
import com.waffil.app.data.provider.AiProvider
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GeminiMessage(val role: String, val text: String)
data class GeneratedImage(val mimeType: String, val bytes: ByteArray, val accompanyingText: String?)

class GeminiRemoteDataSource(
    private val settingsRepository: SettingsRepository,
    private val credentialVault: ProviderCredentialVault,
    private val keyRotationManager: ApiKeyRotationManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()
) : AiProvider {
    override val providerId: String = "gemini"

    override suspend fun generateText(history: List<GeminiMessage>): String = withContext(Dispatchers.IO) {
        require(history.isNotEmpty() && history.all { it.text.isNotBlank() }) {
            "Conversation history must contain non-empty messages."
        }
        val model = settingsRepository.getSettings().chatModel
        request(model, history, includeImage = false).text
            ?: throw IOException("The AI provider returned no text.")
    }

    override suspend fun generateImage(prompt: String): GeneratedImage = withContext(Dispatchers.IO) {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        val model = settingsRepository.getSettings().imageModel
        request(model, listOf(GeminiMessage("user", prompt)), includeImage = true).image
            ?: throw IOException("The AI provider returned no image.")
    }

    private suspend fun request(
        model: String,
        messages: List<GeminiMessage>,
        includeImage: Boolean
    ): ParsedResponse {
        require(model.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Invalid model identifier." }

        val registeredCredentials = credentialVault.list(providerId)
        val selectedCredential = if (registeredCredentials.isEmpty()) {
            null // Backward compatibility with the original single Gemini key.
        } else {
            keyRotationManager.acquire(providerId)
                ?: throw IOException("Gemini credentials are cooling down or unavailable.")
        }
        val apiKey = selectedCredential?.let { credential ->
            credentialVault.read(providerId, credential.credentialId)
                ?: run {
                    keyRotationManager.reportFailure(credential, ProviderFailure.INVALID_CREDENTIAL)
                    throw IOException("A registered Gemini credential is missing from secure storage.")
                }
        } ?: settingsRepository.getApiKey()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Add an authorized Gemini API key in Settings first.")

        val contents = JSONArray()
        messages.filter { it.role != "system" }.forEach { message ->
            val role = if (message.role == "assistant" || message.role == "model") "model" else "user"
            contents.put(
                JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", message.text)))
            )
        }

        val generationConfig = JSONObject()
        if (includeImage) {
            generationConfig.put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
        }
        val bodyJson = JSONObject()
            .put("contents", contents)
            .put("generationConfig", generationConfig)
        val systemText = messages.filter { it.role == "system" }.joinToString("\\n") { it.text }
        if (systemText.isNotBlank()) {
            bodyJson.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (error: IOException) {
            selectedCredential?.let {
                keyRotationManager.reportFailure(it, ProviderFailure.NETWORK_ERROR)
            }
            throw error
        }
        response.use {
            if (!it.isSuccessful) {
                when {
                    it.code == 401 -> selectedCredential?.let { credential ->
                        keyRotationManager.reportFailure(credential, ProviderFailure.INVALID_CREDENTIAL)
                    }
                    it.code == 429 -> selectedCredential?.let { credential ->
                        val retryAfter = it.header("Retry-After")?.toLongOrNull()?.times(1_000L)
                        keyRotationManager.reportFailure(
                            credential,
                            ProviderFailure.RATE_LIMITED,
                            retryAfter
                        )
                    }
                    it.code in 500..599 -> selectedCredential?.let { credential ->
                        keyRotationManager.reportFailure(credential, ProviderFailure.TRANSIENT_SERVER_ERROR)
                    }
                }
                throw IOException("Gemini request failed with HTTP ${it.code}.")
            }
            val responseBody = it.body?.string()
                ?: throw IOException("Gemini returned an empty response.")
            selectedCredential?.let { credential -> keyRotationManager.reportSuccess(credential) }
            return parseResponse(JSONObject(responseBody))
        }
    }

    private fun parseResponse(root: JSONObject): ParsedResponse {
        val candidates = root.optJSONArray("candidates")
            ?: throw IOException("Gemini returned no candidates.")
        val first = candidates.optJSONObject(0)
            ?: throw IOException("Gemini returned no usable candidate.")
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Gemini response parts are missing.")

        var text: String? = null
        var image: GeneratedImage? = null
        for (index in 0 until parts.length()) {
            val part = parts.optJSONObject(index) ?: continue
            part.optString("text").takeIf { it.isNotBlank() }?.let { text = it }
            val inlineData = part.optJSONObject("inlineData") ?: continue
            val encoded = inlineData.optString("data")
            if (encoded.isNotBlank()) {
                val bytes = try {
                    android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                } catch (error: IllegalArgumentException) {
                    throw IOException("Gemini returned invalid image data.", error)
                }
                image = GeneratedImage(
                    mimeType = inlineData.optString("mimeType", "image/png"),
                    bytes = bytes,
                    accompanyingText = text
                )
            }
        }
        return ParsedResponse(text, image)
    }

    private data class ParsedResponse(val text: String?, val image: GeneratedImage?)

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
