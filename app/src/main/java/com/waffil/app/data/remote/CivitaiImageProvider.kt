package com.waffil.app.data.remote

import com.waffil.app.core.security.ApiKeyRotationManager
import com.waffil.app.core.security.ProviderCredentialVault
import com.waffil.app.core.security.ProviderFailure
import com.waffil.app.data.provider.ImageGenerationProvider
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Civitai's official orchestration API. Mature generation is explicitly requested;
 * the service requires eligible account access and Yellow Buzz for mature workflows.
 */
class CivitaiImageProvider(
    private val settings: SettingsRepository,
    private val vault: ProviderCredentialVault,
    private val rotation: ApiKeyRotationManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(110, TimeUnit.SECONDS)
        .build()
) : ImageGenerationProvider {
    override val providerId: String = "civitai"

    override suspend fun generateImage(prompt: String): GeneratedImage = withContext(Dispatchers.IO) {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        val model = settings.getSettings().civitaiModelAir
        require(model.startsWith("urn:air:") && model.length <= 240) {
            "Set a valid Civitai AIR model identifier in Settings."
        }
        val selected = rotation.acquire(providerId)
            ?: throw IllegalStateException("Add an active Civitai API token in Settings.")
        val token = vault.read(providerId, selected.credentialId)
            ?: throw IOException("The selected Civitai token is missing from secure storage.")

        val step = JSONObject()
            .put("\$type", "imageGen")
            .put("input", JSONObject()
                .put("engine", "sdcpp")
                .put("ecosystem", "sdxl")
                .put("operation", "createImage")
                .put("model", model)
                .put("prompt", prompt.take(10000))
                .put("negativePrompt", "worst quality, low quality, blurry, malformed anatomy")
                .put("width", 1024)
                .put("height", 1024)
                .put("cfgScale", 7)
                .put("steps", 25))
        val body = JSONObject()
            .put("steps", JSONArray().put(step))
            .put("allowMatureContent", true)
            .put("currencies", JSONArray().put("yellow"))
            .put("ephemeral", false)

        // Generation is a paid/non-idempotent action. Submit once only; never retry POST on timeout.
        val request = Request.Builder()
            .url("https://orchestration.civitai.com/v2/consumer/workflows?wait=75&allowMatureContent=true")
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (error: IOException) {
            throw IOException("Civitai submission outcome is unknown. Check your Civitai account before retrying to avoid duplicate charges.", error)
        }
        var workflow = response.use {
            if (!it.isSuccessful && it.code != 202) {
                when (it.code) {
                    401 -> rotation.reportFailure(selected, ProviderFailure.INVALID_CREDENTIAL)
                    403 -> rotation.reportFailure(selected, ProviderFailure.CONTENT_POLICY_OR_ACCOUNT_RESTRICTION)
                    402 -> rotation.reportFailure(selected, ProviderFailure.QUOTA_OR_BILLING)
                    429 -> rotation.reportFailure(
                        selected,
                        ProviderFailure.RATE_LIMITED,
                        it.header("Retry-After")?.toLongOrNull()?.times(1000L)
                    )
                }
                throw IOException("Civitai generation failed with HTTP ${it.code}. Check account access, mature-content eligibility and Yellow Buzz balance.")
            }
            JSONObject(it.body?.string() ?: throw IOException("Civitai returned an empty workflow."))
        }

        val workflowId = workflow.optString("id")
        if (workflowId.isBlank()) throw IOException("Civitai did not return a workflow ID.")
        var status = workflow.optString("status")
        val pollIntervals = longArrayOf(2_000L, 5_000L, 10_000L, 15_000L, 30_000L, 30_000L)
        var poll = 0
        while (status !in TERMINAL_STATUSES && poll < pollIntervals.size) {
            delay(pollIntervals[poll++])
            val pollRequest = Request.Builder()
                .url("https://orchestration.civitai.com/v2/consumer/workflows/$workflowId")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            workflow = client.newCall(pollRequest).execute().use {
                if (!it.isSuccessful) throw IOException("Civitai workflow status check failed with HTTP ${it.code}.")
                JSONObject(it.body?.string() ?: throw IOException("Civitai returned an empty workflow status."))
            }
            status = workflow.optString("status")
        }
        if (status != "succeeded") {
            throw IOException("Civitai workflow status is $status. Workflow ID: $workflowId. Check the Civitai job before retrying.")
        }
        val steps = workflow.optJSONArray("steps") ?: throw IOException("Civitai workflow has no steps.")
        val output = steps.optJSONObject(0)?.optJSONObject("output")
            ?: throw IOException("Civitai image output is missing.")
        val blobs = output.optJSONArray("images") ?: output.optJSONArray("blobs")
            ?: throw IOException("Civitai workflow completed without an image blob.")
        val imageUrl = blobs.optJSONObject(0)?.optString("url").orEmpty()
        if (!imageUrl.startsWith("https://")) throw IOException("Civitai returned an invalid image URL.")
        val download = Request.Builder().url(imageUrl).get().build()
        client.newCall(download).execute().use { imageResponse ->
            if (!imageResponse.isSuccessful) throw IOException("Unable to download the generated Civitai image.")
            val bytes = imageResponse.body?.bytes() ?: throw IOException("Civitai image body is empty.")
            if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) throw IOException("Civitai image size is invalid.")
            rotation.reportSuccess(selected)
            GeneratedImage(
                mimeType = imageResponse.header("Content-Type")?.substringBefore(";") ?: "image/png",
                bytes = bytes,
                accompanyingText = "Generated with Civitai."
            )
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val MAX_IMAGE_BYTES = 25 * 1024 * 1024
        val TERMINAL_STATUSES = setOf("succeeded", "failed", "expired", "canceled")
    }
}
