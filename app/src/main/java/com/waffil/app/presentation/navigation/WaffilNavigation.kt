package com.waffil.app.presentation.navigation

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.waffil.app.data.local.entity.MessageEntity
import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.settings.WaffilSettings
import com.waffil.app.di.AppContainer
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

object WaffilRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val IMAGE_GENERATION = "image-generation"
    const val SETTINGS = "settings"
}

@Composable
fun WaffilNavigation(
    container: AppContainer,
    navController: NavHostController = rememberNavController()
) {
    val settings by container.settingsRepository.settings.collectAsState(
        initial = WaffilSettings("gemini-2.5-flash", "gemini-3.1-flash-image")
    )
    if (!settings.adultModeEnabled) {
        AdultConsentScreen(
            onAccept = { scope ->
                scope.launch { container.settingsRepository.setAdultModeEnabled(true) }
            }
        )
        return
    }

    NavHost(navController = navController, startDestination = WaffilRoutes.HOME) {
        composable(WaffilRoutes.HOME) {
            HomeScreen(
                settings = settings,
                onChat = { navController.navigate(WaffilRoutes.CHAT) },
                onImages = { navController.navigate(WaffilRoutes.IMAGE_GENERATION) },
                onSettings = { navController.navigate(WaffilRoutes.SETTINGS) }
            )
        }
        composable(WaffilRoutes.CHAT) {
            ChatScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(WaffilRoutes.IMAGE_GENERATION) {
            ImageScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(WaffilRoutes.SETTINGS) {
            SettingsScreen(container = container, settings = settings, onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun AdultConsentScreen(onAccept: (kotlinx.coroutines.CoroutineScope) -> Unit) {
    val scope = rememberCoroutineScope()
    var confirmed by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text("Waffil — Adult access", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text("This app can connect to image and chat services that may support mature fictional content. You must be 18 or older. Provider rules, local laws and model licenses still apply.")
        Spacer(Modifier.height(8.dp))
        Text("Only fictional adult characters or consenting adults are allowed. Content involving minors or sexual imagery of real people without consent is prohibited.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
            Text("I confirm that I am 18 or older.")
        }
        Button(
            onClick = { onAccept(scope) },
            enabled = confirmed,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Continue") }
    }
}

@Composable
private fun HomeScreen(
    settings: WaffilSettings,
    onChat: () -> Unit,
    onImages: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Waffil", style = MaterialTheme.typography.headlineLarge)
        Text("Private AI chat and image studio", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onChat, modifier = Modifier.fillMaxWidth()) { Text("Start a conversation") }
        Button(onClick = onImages, modifier = Modifier.fillMaxWidth()) { Text("Generate an image") }
        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Providers and settings") }
        Spacer(Modifier.height(16.dp))
        Text("Chat: ${settings.chatProviderId} • Images: ${settings.imageProviderId}")
    }
}

@Composable
private fun ChatScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var conversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (conversationId == null) conversationId = container.conversationRepository.createConversation()
    }
    val messageFlow = remember(conversationId) {
        conversationId?.let { container.conversationRepository.observeMessages(it) } ?: flowOf<List<MessageEntity>>(emptyList())
    }
    val messages by messageFlow.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("  AI conversation", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { message -> MessageBubble(message) }
        }
        if (busy) Text("Generating response…")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Write your message") },
            minLines = 2,
            maxLines = 5
        )
        Button(
            enabled = !busy && prompt.isNotBlank() && conversationId != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val id = conversationId ?: return@Button
                val text = prompt.trim()
                prompt = ""
                busy = true
                error = null
                scope.launch {
                    try {
                        container.chatRepository.sendMessage(id, text)
                    } catch (e: Exception) {
                        error = e.message ?: "Unable to send message."
                    } finally {
                        busy = false
                    }
                }
            }
        ) { Text("Send") }
    }
}

@Composable
private fun MessageBubble(message: MessageEntity) {
    Surface(
        color = if (message.role == "assistant") MaterialTheme.colorScheme.surfaceVariant
        else MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(if (message.role == "assistant") "Waffil" else "You", style = MaterialTheme.typography.labelMedium)
            Text(message.content)
        }
    }
}

@Composable
private fun ImageScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val appSettings by container.settingsRepository.settings.collectAsState(
        initial = WaffilSettings("gemini-2.5-flash", "gemini-3.1-flash-image")
    )
    var prompt by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var confirmCivitai by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var generated by remember { mutableStateOf<GeneratedImage?>(null) }
    val bitmap = remember(generated) {
        generated?.bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val launchGeneration: () -> Unit = {
        val text = prompt.trim()
        busy = true
        error = null
        generated = null
        scope.launch {
            try {
                val profile = container.settingsRepository.getSettings()
                val fullPrompt = if (profile.characterName.isNotBlank()) {
                    "Fictional adult character ${profile.characterName}, age ${profile.characterAge}. ${profile.characterDescription}. Scene: $text"
                } else text
                generated = container.imageGenerationRepository.generate(fullPrompt)
            } catch (e: Exception) {
                error = e.message ?: "Image generation failed."
            } finally {
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("  Image generation", style = MaterialTheme.typography.titleLarge)
        }
        Text("Provider: ${appSettings.imageProviderId}", style = MaterialTheme.typography.labelMedium)
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Describe the image") },
            minLines = 3,
            maxLines = 7
        )
        Button(
            enabled = !busy && prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (appSettings.imageProviderId == "civitai") confirmCivitai = true
                else launchGeneration()
            }
        ) { Text(if (busy) "Generating…" else "Generate image") }
        if (busy) Text("The selected image provider is processing your request.")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        bitmap?.let {
            Image(bitmap = it, contentDescription = "Generated image", modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
    if (confirmCivitai) {
        AlertDialog(
            onDismissRequest = { confirmCivitai = false },
            title = { Text("Confirm Civitai generation") },
            text = { Text("This sends your prompt to Civitai and requests mature-content processing. It may spend Yellow Buzz from your account. Continue only if you accept the charge and Civitai account rules.") },
            confirmButton = {
                Button(onClick = {
                    confirmCivitai = false
                    launchGeneration()
                }) { Text("Continue and generate") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCivitai = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsScreen(container: AppContainer, settings: WaffilSettings, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var geminiKey by rememberSaveable { mutableStateOf("") }
    var openRouterKey by rememberSaveable { mutableStateOf("") }
    var civitaiKey by rememberSaveable { mutableStateOf("") }
    var comfyToken by rememberSaveable { mutableStateOf("") }
    var openRouterModel by rememberSaveable(settings.openRouterModel) { mutableStateOf(settings.openRouterModel) }
    var civitaiChatModel by rememberSaveable(settings.civitaiChatModel) { mutableStateOf(settings.civitaiChatModel) }
    var civitaiModel by rememberSaveable(settings.civitaiModelAir) { mutableStateOf(settings.civitaiModelAir) }
    var comfyUrl by rememberSaveable(settings.comfyUiBaseUrl) { mutableStateOf(settings.comfyUiBaseUrl) }
    var comfyWorkflow by rememberSaveable(settings.comfyUiWorkflowJson) { mutableStateOf(settings.comfyUiWorkflowJson) }
    var comfyNode by rememberSaveable(settings.comfyUiPositivePromptNode) { mutableStateOf(settings.comfyUiPositivePromptNode) }
    var status by remember { mutableStateOf<String?>(null) }
    var characterName by rememberSaveable(settings.characterName) { mutableStateOf(settings.characterName) }
    var characterAge by rememberSaveable(settings.characterAge) { mutableStateOf(settings.characterAge.toString()) }
    var characterDescription by rememberSaveable(settings.characterDescription) { mutableStateOf(settings.characterDescription) }
    var characterInstructions by rememberSaveable(settings.characterInstructions) { mutableStateOf(settings.characterInstructions) }
    var characterMemory by rememberSaveable(settings.characterMemory) { mutableStateOf(settings.characterMemory) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("  Provider settings", style = MaterialTheme.typography.titleLarge)
        }
        Text("Chat provider", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProviderChoice("Gemini", settings.chatProviderId == "gemini") {
                scope.launch { container.settingsRepository.updateChatProvider("gemini") }
            }
            ProviderChoice("OpenRouter", settings.chatProviderId == "openrouter") {
                scope.launch { container.settingsRepository.updateChatProvider("openrouter") }
            }
            ProviderChoice("Civitai", settings.chatProviderId == "civitai") {
                scope.launch { container.settingsRepository.updateChatProvider("civitai") }
            }
        }
        OutlinedTextField(geminiKey, { geminiKey = it }, Modifier.fillMaxWidth(), label = { Text("Gemini API key") }, visualTransformation = PasswordVisualTransformation())
        Button(onClick = { scope.launch { runCatching { container.settingsRepository.saveApiKey(geminiKey.trim()) }.onSuccess { geminiKey = ""; status = "Gemini key saved securely." }.onFailure { status = it.message } } }, enabled = geminiKey.isNotBlank()) { Text("Save Gemini key") }

        OutlinedTextField(openRouterKey, { openRouterKey = it }, Modifier.fillMaxWidth(), label = { Text("OpenRouter API key") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(openRouterModel, { openRouterModel = it }, Modifier.fillMaxWidth(), label = { Text("OpenRouter model (provider/model)") })
        Button(onClick = {
            scope.launch {
                runCatching {
                    container.providerCredentialVault.add("openrouter", "primary", openRouterKey.trim())
                    container.settingsRepository.updateOpenRouterModel(openRouterModel.trim())
                }.onSuccess { openRouterKey = ""; status = "OpenRouter credentials and model saved." }.onFailure { status = it.message }
            }
        }, enabled = openRouterKey.isNotBlank()) { Text("Save OpenRouter settings") }
        OutlinedTextField(civitaiChatModel, { civitaiChatModel = it }, Modifier.fillMaxWidth(), label = { Text("Civitai chat model") })
        Button(onClick = {
            scope.launch {
                runCatching { container.settingsRepository.updateCivitaiChatModel(civitaiChatModel.trim()) }
                    .onSuccess { status = "Civitai chat model saved." }.onFailure { status = it.message }
            }
        }) { Text("Save Civitai chat model") }

        Divider()
        Text("Image provider", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProviderChoice("Gemini", settings.imageProviderId == "gemini") {
                scope.launch { container.settingsRepository.updateImageProvider("gemini") }
            }
            ProviderChoice("Civitai", settings.imageProviderId == "civitai") {
                scope.launch { container.settingsRepository.updateImageProvider("civitai") }
            }
            ProviderChoice("ComfyUI", settings.imageProviderId == "comfyui") {
                scope.launch { container.settingsRepository.updateImageProvider("comfyui") }
            }
        }
        OutlinedTextField(civitaiKey, { civitaiKey = it }, Modifier.fillMaxWidth(), label = { Text("Civitai API token (shared by chat and images)") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(civitaiModel, { civitaiModel = it }, Modifier.fillMaxWidth(), label = { Text("Civitai model AIR URN") })
        Button(onClick = {
            scope.launch {
                runCatching {
                    container.providerCredentialVault.add("civitai", "primary", civitaiKey.trim())
                    container.settingsRepository.updateCivitaiModelAir(civitaiModel.trim())
                    container.settingsRepository.updateCivitaiChatModel(civitaiChatModel.trim())
                }.onSuccess { civitaiKey = ""; status = "Civitai token and model saved securely." }.onFailure { status = it.message }
            }
        }, enabled = civitaiKey.isNotBlank()) { Text("Save Civitai settings") }
        Text("Mature generation requires eligible Civitai access and Yellow Buzz. Waffil cannot grant provider-side permissions.", style = MaterialTheme.typography.bodySmall)

        Divider()
        Text("ComfyUI HTTPS server", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(comfyUrl, { comfyUrl = it }, Modifier.fillMaxWidth(), label = { Text("https://your-comfyui-host") })
        OutlinedTextField(comfyToken, { comfyToken = it }, Modifier.fillMaxWidth(), label = { Text("Optional ComfyUI proxy bearer token") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(comfyNode, { comfyNode = it }, Modifier.fillMaxWidth(), label = { Text("Positive prompt node ID") })
        OutlinedTextField(
            comfyWorkflow, { comfyWorkflow = it },
            Modifier.fillMaxWidth(),
            label = { Text("ComfyUI API workflow JSON") },
            minLines = 6,
            maxLines = 14
        )
        Button(onClick = {
            scope.launch {
                runCatching {
                    container.settingsRepository.updateComfyUiBaseUrl(comfyUrl)
                    container.settingsRepository.updateComfyUiWorkflow(comfyWorkflow, comfyNode)
                    if (comfyToken.isNotBlank()) container.providerCredentialVault.add("comfyui", "primary", comfyToken.trim())
                }.onSuccess { comfyToken = ""; status = "ComfyUI settings saved." }.onFailure { status = it.message }
            }
        }) { Text("Save ComfyUI settings") }

        Divider()
        Text("Roleplay character profile", style = MaterialTheme.typography.titleMedium)
        Text("This profile is added to chat context and can be included in image prompts. The age must be 18 or older.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(characterName, { characterName = it }, Modifier.fillMaxWidth(), label = { Text("Character name") })
        OutlinedTextField(characterAge, { characterAge = it }, Modifier.fillMaxWidth(), label = { Text("Character age (18+)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(characterDescription, { characterDescription = it }, Modifier.fillMaxWidth(), label = { Text("Appearance and background") }, minLines = 3, maxLines = 5)
        OutlinedTextField(characterInstructions, { characterInstructions = it }, Modifier.fillMaxWidth(), label = { Text("Personality and roleplay instructions") }, minLines = 3, maxLines = 5)
        OutlinedTextField(characterMemory, { characterMemory = it }, Modifier.fillMaxWidth(), label = { Text("Continuity memory / facts to remember") }, minLines = 3, maxLines = 5)
        Button(onClick = {
            scope.launch {
                runCatching {
                    container.settingsRepository.updateRoleplayCharacter(
                        characterName,
                        characterAge.toInt(),
                        characterDescription,
                        characterInstructions,
                        characterMemory
                    )
                }.onSuccess { status = "Character profile and continuity notes saved." }
                    .onFailure { status = it.message }
            }
        }) { Text("Save character profile") }

        Divider()
        OutlinedButton(onClick = {
            scope.launch { container.settingsRepository.setAdultModeEnabled(false) }
        }) { Text("Disable adult access and return to age gate") }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private fun ProviderChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) }
    else OutlinedButton(onClick = onClick) { Text(label) }
}
