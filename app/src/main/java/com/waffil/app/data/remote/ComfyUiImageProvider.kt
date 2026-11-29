package com.waffil.app.data.remote

import com.waffil.app.data.provider.ImageGenerationProvider
import com.waffil.app.core.security.ProviderCredentialVault
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Talks to a user-owned ComfyUI server through HTTPS.
 * The workflow must be an API-format JSON graph exported by ComfyUI.
 */
class ComfyUiImageProvider(
    private val settings: SettingsRepository,
    private val vault: ProviderCredentialVault,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build(),
    private val pollDelayMillis: Long = 1_500L,
    private val maxPolls: Int = 60
) : ImageGenerationProvider {
    override val providerId: String = "comfyui"

    override suspend fun generateImage(prompt: String): GeneratedImage = withContext(Dispatchers.IO) {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        val config = settings.getSettings()
        val base = config.comfyUiBaseUrl.trimEnd('/')
        require(base.startsWith("https://")) {
            "ComfyUI must use an HTTPS endpoint. Do not expose an unauthenticated ComfyUI server to the public internet."
        }
        val baseUrl = base.toHttpUrl()
        require(baseUrl.username.isEmpty() && baseUrl.password.isEmpty() &&
            (baseUrl.encodedPath.isEmpty() || baseUrl.encodedPath == "/") &&
            baseUrl.encodedQuery == null && baseUrl.encodedFragment == null) { "ComfyUI endpoint must be a clean HTTPS origin." }
        val positiveNode = config.comfyUiPositivePromptNode
        require(positiveNode.matches(Regex("[A-Za-z0-9_-]{1,40}"))) { "Invalid positive prompt node ID." }

        val workflow = try {
            JSONObject(config.comfyUiWorkflowJson)
        } catch (error: Exception) {
            throw IllegalArgumentException("Paste a valid ComfyUI API workflow JSON in Settings.", error)
        }
        val node = workflow.optJSONObject(positiveNode)
            ?: throw IllegalArgumentException("Positive prompt node $positiveNode was not found in the workflow.")
        val inputs = node.optJSONObject("inputs")
            ?: throw IllegalArgumentException("Positive prompt node has no inputs object.")
        require(inputs.has("text")) { "The selected positive prompt node must contain an inputs.text field." }
        inputs.put("text", prompt.take(10000))

        val optionalAuth = vault.list(providerId).firstOrNull { it.enabled }
            ?.let { vault.read(providerId, it.credentialId) }
        val clientId = UUID.randomUUID().toString()
        val submitBody = JSONObject()
            .put("prompt", workflow)
            .put("client_id", clientId)
        val submit = Request.Builder()
            .url("$base/prompt")
            .apply { if (!optionalAuth.isNullOrBlank()) header("Authorization", "Bearer $optionalAuth") }
            .post(submitBody.toString().toRequestBody(JSON))
            .build()
        val promptId = client.newCall(submit).execute().use {
            if (!it.isSuccessful) throw IOException("ComfyUI rejected the workflow with HTTP ${it.code}.")
            JSONObject(it.body?.string() ?: throw IOException("ComfyUI returned an empty submission response."))
                .optString("prompt_id")
                .takeIf(String::isNotBlank)
                ?: throw IOException("ComfyUI did not return a prompt ID.")
        }

        repeat(maxPolls) {
            delay(pollDelayMillis)
            val historyRequest = Request.Builder().url("$base/history/$promptId")
                .apply { if (!optionalAuth.isNullOrBlank()) header("Authorization", "Bearer $optionalAuth") }
                .get().build()
            val history = client.newCall(historyRequest).execute().use {
                if (!it.isSuccessful) throw IOException("ComfyUI history request failed with HTTP ${it.code}.")
                JSONObject(it.body?.string() ?: "{}")
            }
            val record = history.optJSONObject(promptId)
            if (record != null) {
                val status = record.optJSONObject("status")
                if (status?.optBoolean("completed") == false && status?.optJSONArray("messages")?.toString()?.contains("error") == true) {
                    throw IOException("ComfyUI workflow failed. Check the server console for node details.")
                }
                val outputs = record.optJSONObject("outputs")
                if (outputs != null) {
                    val imageMeta = firstImage(outputs)
                    if (imageMeta != null) {
                        val filename = imageMeta.optString("filename")
                        val subfolder = imageMeta.optString("subfolder")
                        val type = imageMeta.optString("type", "output")
                        val viewUrl = baseUrl.newBuilder()
                            .addPathSegments("view")
                            .addQueryParameter("filename", filename)
                            .addQueryParameter("subfolder", subfolder)
                            .addQueryParameter("type", type)
                            .build()
                        val imageRequest = Request.Builder().url(viewUrl)
                            .apply { if (!optionalAuth.isNullOrBlank()) header("Authorization", "Bearer $optionalAuth") }
                            .get().build()
                        return@withContext client.newCall(imageRequest).execute().use { imageResponse ->
                            if (!imageResponse.isSuccessful) throw IOException("ComfyUI image download failed.")
                            val bytes = imageResponse.body?.bytes() ?: throw IOException("ComfyUI image is empty.")
                            if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) throw IOException("ComfyUI image size is invalid.")
                            GeneratedImage(
                                imageResponse.header("Content-Type")?.substringBefore(";") ?: "image/png",
                                bytes,
                                "Generated with your ComfyUI workflow."
                            )
                        }
                    }
                    if (status?.optBoolean("completed") == true) {
                        throw IOException("ComfyUI finished but produced no image. Check the workflow's SaveImage output node.")
                    }
                }
            }
        }
        throw IOException("ComfyUI is still processing after 90 seconds. Check its queue before submitting again.")
    }

    private fun firstImage(outputs: JSONObject): JSONObject? {
        val keys = outputs.keys()
        while (keys.hasNext()) {
            val output = outputs.optJSONObject(keys.next()) ?: continue
            val images = output.optJSONArray("images") ?: continue
            if (images.length() > 0) return images.optJSONObject(0)
        }
        return null
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val MAX_IMAGE_BYTES = 25 * 1024 * 1024
    }
}
