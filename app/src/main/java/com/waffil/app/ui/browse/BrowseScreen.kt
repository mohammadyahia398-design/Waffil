package com.waffil.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.waffil.app.data.remote.RemoteManga
import com.waffil.app.ui.theme.Brand
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    onOpenManga: (Long) -> Unit,
    onOpenExtensions: () -> Unit,
    onBack: () -> Unit,
    viewModel: BrowseViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    val openManga by rememberUpdatedState(onOpenManga)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowseEvent.OpenManga -> openManga(event.mangaId)
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(BrowseAction.DismissMessage)
        }
    }
    state.preview?.let { preview ->
        PreviewDialog(preview, onAction = viewModel::onAction)
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Browse", color = Ink, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Green)
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenExtensions) {
                            Icon(Icons.Outlined.Extension, contentDescription = "Extensions", tint = Green)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.sources, key = { it.id }) { source ->
                        FilterChip(
                            selected = source.id == state.sourceId,
                            onClick = { viewModel.onAction(BrowseAction.SelectSource(source.id)) },
                            label = { Text(source.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { viewModel.onAction(BrowseAction.QueryChanged(it)) },
                    placeholder = { Text("Search titles") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Muted) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = {
                                viewModel.onAction(BrowseAction.QueryChanged(""))
                                viewModel.onAction(BrowseAction.Search)
                            }) { Icon(Icons.Outlined.Clear, contentDescription = "Clear search", tint = Muted) }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focus.clearFocus()
                        viewModel.onAction(BrowseAction.Search)
                    }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.items.isEmpty() && state.isLoading ->
                    CircularProgressIndicator(color = Green, modifier = Modifier.align(Alignment.Center))
                state.items.isEmpty() && state.error != null ->
                    Message(state.error.orEmpty(), action = "Retry", onAction = { viewModel.onAction(BrowseAction.Retry) })
                state.items.isEmpty() ->
                    Message(if (state.query.isBlank()) "Nothing to show." else "No results for \"${state.query}\".")
                else -> ResultsGrid(state, onAction = viewModel::onAction)
            }
        }
    }
}

@Composable
private fun ResultsGrid(state: BrowseState, onAction: (BrowseAction) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(state.items, key = { it.url }) { manga ->
            ResultCard(manga, onClick = { onAction(BrowseAction.OpenPreview(manga)) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                when {
                    state.isLoading -> CircularProgressIndicator(Modifier.size(24.dp), color = Green, strokeWidth = 2.dp)
                    state.error != null -> TextButton(onClick = { onAction(BrowseAction.Retry) }) { Text("Retry", color = Green) }
                    state.hasNextPage -> LaunchedEffect(state.page) { onAction(BrowseAction.LoadMore) }
                }
            }
        }
    }
}

@Composable
private fun ResultCard(manga: RemoteManga, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Cover(manga.coverUrl, Modifier.fillMaxWidth().aspectRatio(0.7f))
        Text(
            manga.title,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Cover(url: String?, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Mint)) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = Muted, fontSize = 14.sp)
        if (action != null) {
            OutlinedButton(onClick = onAction, modifier = Modifier.padding(top = 12.dp)) { Text(action, color = Green) }
        }
    }
}

@Composable
private fun PreviewDialog(preview: Preview, onAction: (BrowseAction) -> Unit) {
    val manga = preview.manga
    AlertDialog(
        onDismissRequest = { onAction(BrowseAction.ClosePreview) },
        title = { Text(manga.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Cover(manga.coverUrl, Modifier.width(96.dp).aspectRatio(0.7f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(manga.type.label, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        manga.author?.let { Text(it, color = Ink, fontSize = 13.sp) }
                        manga.status?.let { Text(it, color = Muted, fontSize = 12.sp) }
                        if (preview.libraryId != null) Text("In your library", color = Green, fontSize = 12.sp)
                    }
                }
                when {
                    preview.isLoadingDetails ->
                        CircularProgressIndicator(Modifier.padding(top = 16.dp).size(20.dp), color = Green, strokeWidth = 2.dp)
                    manga.description != null ->
                        Text(manga.description, color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = {
            when {
                preview.libraryId != null -> Button(
                    onClick = { onAction(BrowseAction.OpenInLibrary) },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                ) { Text("Open") }
                else -> Button(
                    onClick = { onAction(BrowseAction.AddToLibrary) },
                    enabled = !preview.isAdding && !preview.isLoadingDetails,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                ) {
                    if (preview.isAdding) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Add to library")
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = { onAction(BrowseAction.ClosePreview) }) { Text("Close", color = Green) } },
    )
}
