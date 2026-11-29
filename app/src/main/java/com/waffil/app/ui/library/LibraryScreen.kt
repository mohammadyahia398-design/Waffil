package com.waffil.app.ui.library

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.waffil.app.data.db.BookEntity
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(onOpenReader: (Long) -> Unit, onOpenSettings: () -> Unit, viewModel: LibraryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var sortMenu by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.onAction(LibraryAction.AddFiles(uris))
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryEvent.OpenReader -> onOpenReader(event.bookId)
                is LibraryEvent.OpenExternal -> openWithExternalApp(context, event.uri)
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(LibraryAction.DismissMessage)
        }
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WAFFIL", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.2.sp, color = Ink)
                        Text("YOUR PERSONAL COMIC SHELF", fontSize = 9.sp, letterSpacing = 1.5.sp, color = Muted)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Green)
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.Outlined.Sort, contentDescription = "Sort", tint = Green)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label, fontWeight = if (order == state.sort) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { sortMenu = false; viewModel.onAction(LibraryAction.SetSort(order)) },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(112.dp),
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Hero(count = state.books.size, onAdd = { picker.launch(arrayOf("*/*")) })
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { viewModel.onAction(LibraryAction.SetQuery(it)) },
                        placeholder = { Text("Search your library") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CategoryChips(state, onSelect = { viewModel.onAction(LibraryAction.SetCategoryFilter(it)) })
                }
            }
            if (state.visibleBooks.isEmpty() && !state.isLoading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (state.books.isEmpty()) "Your shelf is waiting. Add a CBZ, ZIP or PDF to start reading."
                        else "Nothing matches this filter.",
                        color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(state.visibleBooks, key = { it.id }) { book ->
                BookTile(book, onAction = viewModel::onAction)
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryChips(state: LibraryState, onSelect: (CategoryFilter) -> Unit) {
    val filters = listOf<CategoryFilter>(CategoryFilter.All, CategoryFilter.Favorites) + state.categories.map { CategoryFilter.Named(it) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters) { filter ->
            val label = when (filter) {
                CategoryFilter.All -> "All"
                CategoryFilter.Favorites -> "Favorites"
                is CategoryFilter.Named -> filter.name
            }
            FilterChip(selected = state.category == filter, onClick = { onSelect(filter) }, label = { Text(label) })
        }
    }
}

@Composable
private fun Hero(count: Int, onAdd: () -> Unit) {
    Surface(color = Green, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Text("Stories,\nkept close.", color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("$count ${if (count == 1) "title" else "titles"} in your collection", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAdd,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Green),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Add files", modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BookTile(book: BookEntity, onAction: (LibraryAction) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var categoryDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().clickable { onAction(LibraryAction.Open(book)) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(14.dp)).background(Mint)) {
            if (book.coverPath != null) {
                AsyncImage(
                    model = File(book.coverPath),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Green, modifier = Modifier.align(Alignment.Center).size(32.dp))
            }
            if (book.favorite) {
                Icon(Icons.Filled.Star, contentDescription = "Favorite", tint = Color(0xFFFFC94D), modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp))
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = Color.White)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (book.favorite) "Remove favorite" else "Add to favorites") },
                        onClick = { menu = false; onAction(LibraryAction.ToggleFavorite(book)) },
                    )
                    DropdownMenuItem(text = { Text("Set category") }, onClick = { menu = false; categoryDialog = true })
                    DropdownMenuItem(text = { Text("Remove from Waffil") }, onClick = { menu = false; onAction(LibraryAction.Remove(book)) })
                }
            }
        }
        Text(book.title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        if (book.pageCount > 1 && book.lastReadAt != null) {
            LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = Green, trackColor = Mint)
        }
    }

    if (categoryDialog) {
        var text by remember { mutableStateOf(book.category.orEmpty()) }
        AlertDialog(
            onDismissRequest = { categoryDialog = false },
            title = { Text("Category") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, placeholder = { Text("e.g. Manhwa") }) },
            confirmButton = {
                TextButton(onClick = { categoryDialog = false; onAction(LibraryAction.SetCategory(book, text)) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { categoryDialog = false }) { Text("Cancel") } },
        )
    }
}

private fun openWithExternalApp(context: Context, uri: Uri) {
    val mime = context.contentResolver.getType(uri) ?: when (uri.lastPathSegment?.substringAfterLast('.')?.lowercase()) {
        "pdf" -> "application/pdf"
        "cbz", "zip" -> "application/zip"
        "cbr", "rar" -> "application/vnd.rar"
        else -> "*/*"
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (_: ActivityNotFoundException) {
        // Keep the file in the library when no compatible viewer is installed.
    }
}
