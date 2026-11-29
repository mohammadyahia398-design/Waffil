package com.waffil.app.data.provider

import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage

/**
 * Vendor-neutral capabilities exposed to repositories.
 * A provider may implement chat, image generation, or both.
 */
interface ChatProvider {
    val providerId: String
    suspend fun generateText(history: List<GeminiMessage>): String
}

interface ImageGenerationProvider {
    val providerId: String
    suspend fun generateImage(prompt: String): GeneratedImage
}

/** Convenience contract for providers that implement both capabilities. */
interface AiProvider : ChatProvider, ImageGenerationProvider

/**
 * Independent capability registries.
 *
 * Image-only engines (such as a ComfyUI server) do not need to pretend to
 * implement chat, and chat-only services do not need image-generation APIs.
 */
class ProviderRegistry(
    chatProviders: Collection<ChatProvider>,
    imageProviders: Collection<ImageGenerationProvider>
) {
    private val chatProvidersById = indexProviders(chatProviders) { it.providerId }
    private val imageProvidersById = indexProviders(imageProviders) { it.providerId }

    fun requireChat(providerId: String): ChatProvider =
        chatProvidersById[providerId]
            ?: throw IllegalArgumentException("Chat provider is not registered: $providerId")

    fun requireImage(providerId: String): ImageGenerationProvider =
        imageProvidersById[providerId]
            ?: throw IllegalArgumentException("Image provider is not registered: $providerId")

    fun allChat(): List<ChatProvider> = chatProvidersById.values.toList()

    fun allImage(): List<ImageGenerationProvider> = imageProvidersById.values.toList()

    private companion object {
        val PROVIDER_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")

        fun <T> indexProviders(
            providers: Collection<T>,
            idOf: (T) -> String
        ): Map<String, T> {
            val indexed = LinkedHashMap<String, T>()
            providers.forEach { provider ->
                val id = idOf(provider)
                require(id.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id: $id" }
                require(indexed.put(id, provider) == null) {
                    "Provider IDs must be unique within each capability: $id"
                }
            }
            return indexed
        }
    }
}
