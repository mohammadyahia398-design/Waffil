package com.waffil.app.ui.extensions

import com.waffil.app.ui.theme.DuoIcon
import com.waffil.app.ui.theme.DuoKind
import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waffil.app.data.extensions.ExtensionInfo
import com.waffil.app.data.extensions.ExtensionStatus
import com.waffil.app.data.extensions.InstalledExtension
import com.waffil.app.data.extensions.filterExtensions
import com.waffil.app.data.extensions.statusOf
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
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val visible = remember(state.extensions, state.query, state.showNsfw, state.selectedRepo) {
        filterExtensions(state.extensions, state.query, state.showNsfw, state.selectedRepo)
    }

    // Installing or removing happens in the system; look again when the user comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(ExtensionsAction.RefreshInstalled) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExtensionsEvent.Launch ->
                    try {
                        context.startActivity(event.intent)
                    } catch (e: ActivityNotFoundException) {
                        snackbar.showSnackbar("This action is not available on your device.")
                    }
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(ExtensionsAction.DismissMessage)
        }
    }

    if (state.showAddDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onAction(ExtensionsAction.CloseAddDialog) },
            title = { Text("Add repository") },
            text = {
                OutlinedTextField(
                    value = state.repoInput,
                    onValueChange = { viewModel.onAction(ExtensionsAction.RepoChanged(it)) },
                    label = { Text("Repository address") },
                    placeholder = { Text("https://.../repo") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        focus.clearFocus()
                        viewModel.onAction(ExtensionsAction.ConfirmAdd)
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.onAction(ExtensionsAction.ConfirmAdd) }) {
                    Text("Add", color = Green)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onAction(ExtensionsAction.CloseAddDialog) }) {
                    Text("Cancel", color = Green)
                }
            },
        )
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Extensions", color = Ink, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        DuoIcon(DuoKind.BACK, contentDescription = "Back", tint = Green)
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
                Text("Repositories", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { viewModel.onAction(ExtensionsAction.OpenAddDialog) },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                    ) { Text("Add repository") }
                    if (state.repos.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { viewModel.onAction(ExtensionsAction.Load) },
                            enabled = !state.isLoading,
                        ) { Text("Refresh", color = Green) }
                    }
                }
            }
            items(state.repos, key = { "repo|" + it.input }) { repo ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Mint)
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            repo.label,
                            color = Ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            repo.error ?: "${repo.count} extensions",
                            color = Muted,
                            fontSize = 12.sp,
                        )
                    }
                    TextButton(onClick = { viewModel.onAction(ExtensionsAction.RemoveRepo(repo.input)) }) {
                        Text("Remove", color = Green)
                    }
                }
            }
            if (state.isLoading) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = Green, strokeWidth = 2.dp)
                    }
                }
            }
            if (state.extensions.isNotEmpty()) {
                if (state.repos.size > 1) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = state.selectedRepo == null,
                                onClick = { viewModel.onAction(ExtensionsAction.SelectRepo(null)) },
                                label = { Text("All") },
                            )
                            state.repos.forEach { repo ->
                                FilterChip(
                                    selected = state.selectedRepo == repo.indexUrl,
                                    onClick = { viewModel.onAction(ExtensionsAction.SelectRepo(repo.indexUrl)) },
                                    label = { Text(repo.label) },
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { viewModel.onAction(ExtensionsAction.QueryChanged(it)) },
                        placeholder = { Text("Search extensions") },
                        singleLine = true,
                        leadingIcon = { DuoIcon(DuoKind.SEARCH, contentDescription = null, tint = Muted) },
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
                items(visible, key = { it.repoUrl + "|" + it.pkg }) { ext ->
                    ExtensionRow(
                        ext = ext,
                        installed = state.installed[ext.pkg],
                        loadError = state.loadErrors[ext.pkg],
                        busy = ext.pkg in state.busy,
                        onAction = viewModel::onAction,
                    )
                }
            } else if (!state.isLoading && state.repos.isEmpty()) {
                item {
                    Text(
                        "Add a repository to see the extensions it offers.",
                        color = Muted,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionRow(
    ext: ExtensionInfo,
    installed: InstalledExtension?,
    loadError: String?,
    busy: Boolean,
    onAction: (ExtensionsAction) -> Unit,
) {
    val status = statusOf(ext, installed)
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
            if (ext.nsfw) Text("18+", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        val language = if (ext.lang == "all") "All languages" else ext.lang.uppercase()
        Text(
            "$language · v${ext.versionName} · ${ext.sources.size} sources",
            color = Muted,
            fontSize = 12.sp,
        )
        if (ext.repoName.isNotEmpty()) {
            Text(ext.repoName, color = Muted, fontSize = 12.sp)
        }
        if (installed != null && loadError != null) {
            Text("Could not load: $loadError", color = Muted, fontSize = 12.sp)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(22.dp), color = Green, strokeWidth = 2.dp)
                status == ExtensionStatus.NOT_INSTALLED ->
                    Button(
                        onClick = { onAction(ExtensionsAction.Install(ext)) },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                    ) { Text("Install") }
                status == ExtensionStatus.UPDATE -> {
                    Button(
                        onClick = { onAction(ExtensionsAction.Install(ext)) },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                    ) { Text("Update") }
                    TextButton(onClick = { onAction(ExtensionsAction.Uninstall(ext.pkg)) }) {
                        Text("Uninstall", color = Green)
                    }
                }
                else -> {
                    Text("Installed", color = Green, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedButton(onClick = { onAction(ExtensionsAction.Uninstall(ext.pkg)) }) {
                        Text("Uninstall", color = Green)
                    }
                }
            }
        }
    }
}
