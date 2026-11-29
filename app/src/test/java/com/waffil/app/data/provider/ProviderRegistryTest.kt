package com.waffil.app.data.provider

import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderRegistryTest {
    @Test
    fun chatOnlyAndImageOnlyProvidersCanBeRegisteredIndependently() {
        val chat = ChatOnlyProvider("chat-cloud")
        val image = ImageOnlyProvider("comfyui")

        val registry = ProviderRegistry(
            chatProviders = listOf(chat),
            imageProviders = listOf(image)
        )

        assertEquals("chat-cloud", registry.requireChat("chat-cloud").providerId)
        assertEquals("comfyui", registry.requireImage("comfyui").providerId)
        assertEquals(listOf("chat-cloud"), registry.allChat().map { it.providerId })
        assertEquals(listOf("comfyui"), registry.allImage().map { it.providerId })
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsWithinOneCapabilityAreRejected() {
        ProviderRegistry(
            chatProviders = listOf(ChatOnlyProvider("same"), ChatOnlyProvider("same")),
            imageProviders = emptyList()
        )
    }

    @Test
    fun sameProviderIdMayExistAcrossDifferentCapabilities() {
        val registry = ProviderRegistry(
            chatProviders = listOf(ChatOnlyProvider("hybrid")),
            imageProviders = listOf(ImageOnlyProvider("hybrid"))
        )

        assertTrue(registry.requireChat("hybrid") is ChatOnlyProvider)
        assertTrue(registry.requireImage("hybrid") is ImageOnlyProvider)
    }

    private class ChatOnlyProvider(override val providerId: String) : ChatProvider {
        override suspend fun generateText(history: List<GeminiMessage>): String = "test"
    }

    private class ImageOnlyProvider(override val providerId: String) : ImageGenerationProvider {
        override suspend fun generateImage(prompt: String): GeneratedImage =
            error("This test must not perform image generation.")
    }
}
