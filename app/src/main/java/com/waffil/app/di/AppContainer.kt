package com.waffil.app.di

import android.content.Context
import androidx.room.Room
import com.waffil.app.core.security.ApiKeyRotationManager
import com.waffil.app.core.security.ProviderCredentialVault
import com.waffil.app.core.security.SecureApiKeyStore
import com.waffil.app.core.security.SharedPreferencesProviderCredentialIndex
import com.waffil.app.data.local.WaffilDatabase
import com.waffil.app.data.provider.ChatProvider
import com.waffil.app.data.provider.ImageGenerationProvider
import com.waffil.app.data.provider.ProviderRegistry
import com.waffil.app.data.provider.RoutingChatProvider
import com.waffil.app.data.provider.RoutingImageGenerationProvider
import com.waffil.app.data.remote.CivitaiChatProvider
import com.waffil.app.data.remote.CivitaiImageProvider
import com.waffil.app.data.remote.ComfyUiImageProvider
import com.waffil.app.data.remote.GeminiRemoteDataSource
import com.waffil.app.data.remote.OpenRouterChatProvider
import com.waffil.app.data.repository.ChatRepository
import com.waffil.app.data.repository.ConversationRepository
import com.waffil.app.data.repository.GeminiChatRepository
import com.waffil.app.data.repository.GeminiImageGenerationRepository
import com.waffil.app.data.repository.ImageGenerationRepository
import com.waffil.app.data.repository.RoomConversationRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.settings.SettingsRepositoryImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: WaffilDatabase = Room.databaseBuilder(
        appContext,
        WaffilDatabase::class.java,
        WaffilDatabase.DATABASE_NAME
    ).build()

    private val secureApiKeyStore = SecureApiKeyStore(appContext)
    private val credentialIndex = SharedPreferencesProviderCredentialIndex(appContext)
    val providerCredentialVault = ProviderCredentialVault(secureApiKeyStore, credentialIndex)
    val apiKeyRotationManager = ApiKeyRotationManager(credentialIndex)

    val settingsRepository: SettingsRepository =
        SettingsRepositoryImpl(appContext, secureApiKeyStore)

    private val geminiProvider = GeminiRemoteDataSource(
        settingsRepository = settingsRepository,
        credentialVault = providerCredentialVault,
        keyRotationManager = apiKeyRotationManager
    )
    private val openRouterProvider = OpenRouterChatProvider(
        settings = settingsRepository,
        vault = providerCredentialVault,
        rotation = apiKeyRotationManager
    )
    private val civitaiChatProvider = CivitaiChatProvider(
        settings = settingsRepository,
        vault = providerCredentialVault,
        rotation = apiKeyRotationManager
    )
    private val civitaiProvider = CivitaiImageProvider(
        settings = settingsRepository,
        vault = providerCredentialVault,
        rotation = apiKeyRotationManager
    )
    private val comfyUiProvider = ComfyUiImageProvider(settingsRepository, providerCredentialVault)

    val providerRegistry = ProviderRegistry(
        chatProviders = listOf<ChatProvider>(geminiProvider, openRouterProvider, civitaiChatProvider),
        imageProviders = listOf<ImageGenerationProvider>(
            geminiProvider,
            civitaiProvider,
            comfyUiProvider
        )
    )

    private val activeChatProvider = RoutingChatProvider(providerRegistry, settingsRepository)
    private val activeImageProvider = RoutingImageGenerationProvider(providerRegistry, settingsRepository)

    val conversationRepository: ConversationRepository = RoomConversationRepository(
        database.conversationDao(),
        database.messageDao()
    )
    val chatRepository: ChatRepository = GeminiChatRepository(
        database.conversationDao(),
        database.messageDao(),
        activeChatProvider,
        settingsRepository
    )
    val imageGenerationRepository: ImageGenerationRepository =
        GeminiImageGenerationRepository(activeImageProvider)
}
