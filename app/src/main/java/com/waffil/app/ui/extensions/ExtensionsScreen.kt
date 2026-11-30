package com.waffil.app.ui.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waffil.app.data.extensions.ExtensionInfo
import com.waffil.app.data.extensions.filterExtensions
import com.waffil.app.ui.theme.Brand
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    onBack: () -> Unit,
    viewModel: ExtensionsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val visible = remember(state.extensions, state.query, state.showNsfw) {
        filterExtensions(state.extensions, state.query, state.showNsfw)
    }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = { Text("Extensions", color = Ink, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Green)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.repoInput,
                    onValueChange = { viewModel.onAction(ExtensionsAction.RepoChanged(it)) },
                    label = { Text("Repository address") },
                    placeholder = { Text("https://.../index.min.json") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        focus.clearFocus()
                        viewModel.onAction(ExtensionsAction.Load)
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = {
                        focus.clearFocus()
                        viewModel.onAction(ExtensionsAction.Load)
                    },
                    enabled = !state.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Load extensions") }
            }
            state.error?.let { message ->
                item { Text(message, color = Muted, fontSize = 13.sp) }
            }
            if (state.isLoading) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = Green, strokeWidth = 2.dp)
                    }
                }
            }
            if (state.extensions.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { viewModel.onAction(ExtensionsAction.QueryChanged(it)) },
                        placeholder = { Text("Search extensions") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Muted) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    FilterChip(
                        selected = state.showNsfw,
                        onClick = { viewModel.onAction(ExtensionsAction.ShowNsfw(!state.showNsfw)) },
                        label = { Text("Show 18+") },
                    )
                }
                item {
                    Text("${visible.size} extensions", color = Muted, fontSize = 12.sp)
                }
                items(visible, key = { it.pkg }) { ext -> ExtensionRow(ext) }
            } else if (!state.isLoading && state.error == null) {
                item {
                    Text(
                        "Add the address of an extension repository to see what is available.",
                        color = Muted,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionRow(ext: ExtensionInfo) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Mint)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                ext.displayName,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (ext.nsfw) Text("18+", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        val language = if (ext.lang == "all") "All languages" else ext.lang.uppercase()
        Text(
            "$language · v${ext.versionName} · ${ext.sources.size} sources",
            color = Muted,
            fontSize = 12.sp,
        )
    }
}
