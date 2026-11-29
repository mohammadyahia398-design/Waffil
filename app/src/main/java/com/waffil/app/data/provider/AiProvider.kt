package com.waffil.app.data.provider

import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage

/**
 * Vendor-neutral capabilities exposed to repositories.
 * Provider implementations own HTTP details; repositories never depend on a vendor SDK.
 */
interface ChatProvider {
    val providerId: String
    suspend fun generateText(history: List<GeminiMessage>): String
}

interface ImageGenerationProvider {
    val providerId: String
    suspend fun generateImage(prompt: String): GeneratedImage
}

interface AiProvider : ChatProvider, ImageGenerationProvider

/**
 * Immutable registry. Duplicate IDs fail fast instead of silently shadowing a provider.
 */
class ProviderRegistry(providers: Collection<AiProvider>) {
    private val providersById: Map<String, AiProvider> = providers
        .onEach { require(it.providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id: ${it.providerId}" } }
        .associateBy { it.providerId }
        .also { indexed ->
            require(indexed.size == providers.size) { "Provider IDs must be unique." }
        }

    fun require(providerId: String): AiProvider =
        providersById[providerId] ?: throw IllegalArgumentException("Provider is not registered: $providerId")

    fun all(): List<AiProvider> = providersById.values.toList()

    private companion object {
        val PROVIDER_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
    }
}
