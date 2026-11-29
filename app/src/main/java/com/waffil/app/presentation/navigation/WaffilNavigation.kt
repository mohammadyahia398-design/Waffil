package com.waffil.app.presentation.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

object WaffilRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val IMAGE_GENERATION = "image-generation"
    const val SETTINGS = "settings"
}

@Composable
fun WaffilNavigation(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = WaffilRoutes.HOME) {
        composable(WaffilRoutes.HOME) {
            PlaceholderScreen(
                title = "Waffil",
                description = "Core services are connected. The visual interface will be designed later.",
                actions = listOf(
                    "Chat" to WaffilRoutes.CHAT,
                    "Image generation" to WaffilRoutes.IMAGE_GENERATION,
                    "Settings" to WaffilRoutes.SETTINGS
                ),
                onNavigate = { route -> navController.navigate(route) }
            )
        }
        composable(WaffilRoutes.CHAT) {
            PlaceholderScreen(
                title = "Chat service",
                description = "Gemini chat repository is ready for the chat interface.",
                onNavigate = { navController.navigate(WaffilRoutes.HOME) }
            )
        }
        composable(WaffilRoutes.IMAGE_GENERATION) {
            PlaceholderScreen(
                title = "Image generation",
                description = "Gemini image generation repository is ready for the image interface.",
                onNavigate = { navController.navigate(WaffilRoutes.HOME) }
            )
        }
        composable(WaffilRoutes.SETTINGS) {
            PlaceholderScreen(
                title = "Settings",
                description = "Settings and encrypted API-key storage are connected.",
                onNavigate = { navController.navigate(WaffilRoutes.HOME) }
            )
        }
    }
}

@Composable
private fun PlaceholderScreen(
    title: String,
    description: String,
    actions: List<Pair<String, String>> = emptyList(),
    onNavigate: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(description, style = MaterialTheme.typography.bodyMedium)
        actions.forEach { (label, route) ->
            Button(onClick = { onNavigate(route) }) { Text(label) }
        }
        if (actions.isEmpty()) {
            Button(onClick = { onNavigate(WaffilRoutes.HOME) }) { Text("Back") }
        }
    }
}
