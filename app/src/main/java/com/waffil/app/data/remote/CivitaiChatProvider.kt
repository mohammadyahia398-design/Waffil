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

/** Civitai's OpenAI-compatible chat-completion recipe with mature-content opt-in. */
class CivitaiChatProvider(
    private val settings: SettingsRepository,
    private val vault: ProviderCredentialVault,
    private val rotation: ApiKeyRotationManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(105, TimeUnit.SECONDS)
        .build()
) : ChatProvider {
    override val providerId: String = "civitai"

    override suspend fun generateText(history: List<GeminiMessage>): String = withContext(Dispatchers.IO) {
        require(history.isNotEmpty() && history.all { it.text.isNotBlank() }) {
            "Conversation history must contain non-empty messages."
        }
        val model = settings.getSettings().civitaiChatModel
        require(model.matches(MODEL_PATTERN)) { "Invalid Civitai chat model identifier." }
        val selected = rotation.acquire(providerId)
            ?: throw IllegalStateException("Add an active Civitai API token in Settings.")
        val token = vault.read(providerId, selected.credentialId)
            ?: throw IOException("The selected Civitai token is missing from secure storage.")

        val messages = JSONArray()
        history.forEach { item ->
            val role = when (item.role) {
                "assistant", "model" -> "assistant"
                "system" -> "system"
                else -> "user"
            }
            messages.put(JSONObject().put("role", role).put("content", item.text))
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.85)
            .put("max_tokens", 2048)

        // The request is submitted once. A network timeout has an uncertain billing outcome.
        val request = Request.Builder()
            .url("https://orchestration.civitai.com/v2/consumer/recipes/chatCompletion?allowMatureContent=true")
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (error: IOException) {
            throw IOException("Civitai chat outcome is unknown. Check your account before retrying.", error)
        }
        response.use {
            if (!it.isSuccessful) {
                when (it.code) {
                    401 -> rotation.reportFailure(selected, ProviderFailure.INVALID_CREDENTIAL)
                    403 -> rotation.reportFailure(selected, ProviderFailure.CONTENT_POLICY_OR_ACCOUNT_RESTRICTION)
                    429 -> rotation.reportFailure(
                        selected,
                        ProviderFailure.RATE_LIMITED,
                        it.header("Retry-After")?.toLongOrNull()?.times(1000L)
                    )
                    402 -> rotation.reportFailure(selected, ProviderFailure.QUOTA_OR_BILLING)
                    in 500..599 -> rotation.reportFailure(selected, ProviderFailure.TRANSIENT_SERVER_ERROR)
                }
                throw IOException("Civitai chat failed with HTTP ${it.code}. Check model access, mature-content eligibility and Buzz balance.")
            }
            val payload = JSONObject(it.body?.string() ?: throw IOException("Civitai returned an empty chat response."))
            val choices = payload.optJSONArray("choices")
                ?: throw IOException("Civitai chat response has no choices.")
            val message = choices.optJSONObject(0)?.optJSONObject("message")
                ?: throw IOException("Civitai chat message is missing.")
            val content = message.opt("content")
            val answer = when (content) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) append(content.optJSONObject(i)?.optString("text").orEmpty())
                }
                else -> ""
            }.trim()
            if (answer.isBlank()) throw IOException("Civitai returned no text content.")
            rotation.reportSuccess(selected)
            answer
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val MODEL_PATTERN = Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._:-]+")
    }
}
