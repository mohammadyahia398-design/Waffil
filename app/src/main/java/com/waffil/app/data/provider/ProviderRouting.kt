package com.waffil.app.data.provider

import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage
import com.waffil.app.data.settings.SettingsRepository

/** Resolves the selected provider at request time, so changing Settings takes effect immediately. */
class RoutingChatProvider(
    private val registry: ProviderRegistry,
    private val settings: SettingsRepository
) : ChatProvider {
    override val providerId: String = "active-chat"

    override suspend fun generateText(history: List<GeminiMessage>): String {
        val selected = settings.getSettings().chatProviderId
        return registry.requireChat(selected).generateText(history)
    }
}

class RoutingImageGenerationProvider(
    private val registry: ProviderRegistry,
    private val settings: SettingsRepository
) : ImageGenerationProvider {
    override val providerId: String = "active-image"

    override suspend fun generateImage(prompt: String): GeneratedImage {
        val selected = settings.getSettings().imageProviderId
        return registry.requireImage(selected).generateImage(prompt)
    }
}
