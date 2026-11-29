package com.waffil.app.data.remote

import com.waffil.app.core.security.ApiKeyRotationManager
import com.waffil.app.core.security.ProviderCredentialVault
import com.waffil.app.core.security.ProviderFailure
import com.waffil.app.data.provider.ChatProvider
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

class OpenRouterChatProvider(
    private val settings: SettingsRepository,
    private val vault: ProviderCredentialVault,
    private val rotation: ApiKeyRotationManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()
) : ChatProvider {
    override val providerId: String = "openrouter"

    override suspend fun generateText(history: List<GeminiMessage>): String = withContext(Dispatchers.IO) {
        require(history.isNotEmpty() && history.all { it.text.isNotBlank() }) {
            "Conversation history must contain non-empty messages."
        }
        val model = settings.getSettings().openRouterModel
        require(model.matches(MODEL_PATTERN)) { "Invalid OpenRouter model slug." }

        val credentials = vault.list(providerId)
        val selected = if (credentials.isEmpty()) null else rotation.acquire(providerId)
            ?: throw IOException("OpenRouter credentials are cooling down or unavailable.")
        val apiKey = selected?.let { vault.read(providerId, it.credentialId) }
            ?: if (selected == null) null else throw IOException("The selected OpenRouter key is missing.")
        val key = apiKey ?: throw IllegalStateException("Add your OpenRouter API key in Settings.")

        val messages = JSONArray()
        history.forEach { item ->
            val role = when (item.role) {
                "assistant", "model" -> "assistant"
                "system" -> "system"
                else -> "user"
            }
            messages.put(JSONObject().put("role", role).put("content", item.text))
        }
        val body = JSONObject().put("model", model).put("messages", messages)
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (error: IOException) {
            selected?.let { rotation.reportFailure(it, ProviderFailure.NETWORK_ERROR) }
            throw error
        }
        response.use {
            if (!it.isSuccessful) {
                when (it.code) {
                    401, 403 -> selected?.let { c -> rotation.reportFailure(c, ProviderFailure.INVALID_CREDENTIAL) }
                    429 -> selected?.let { c ->
                        val retry = it.header("Retry-After")?.toLongOrNull()?.times(1000L)
                        rotation.reportFailure(c, ProviderFailure.RATE_LIMITED, retry)
                    }
                    in 500..599 -> selected?.let { c -> rotation.reportFailure(c, ProviderFailure.TRANSIENT_SERVER_ERROR) }
                }
                throw IOException("OpenRouter request failed with HTTP ${it.code}.")
            }
            val payload = JSONObject(it.body?.string() ?: throw IOException("OpenRouter returned an empty response."))
            val choices = payload.optJSONArray("choices")
                ?: throw IOException("OpenRouter response has no choices.")
            val message = choices.optJSONObject(0)?.optJSONObject("message")
                ?: throw IOException("OpenRouter response message is missing.")
            val content = message.opt("content")
            val answer = when (content) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        val part = content.optJSONObject(i)
                        append(part?.optString("text").orEmpty())
                    }
                }
                else -> ""
            }.trim()
            if (answer.isBlank()) throw IOException("OpenRouter returned no text content.")
            selected?.let { c -> rotation.reportSuccess(c) }
            answer
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val MODEL_PATTERN = Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._:-]+")
    }
}
