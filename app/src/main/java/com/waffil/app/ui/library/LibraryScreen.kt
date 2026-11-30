package com.waffil.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.waffil.app.ui.theme.GlassIcon
import com.waffil.app.ui.theme.GlassKind
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.waffil.app.ui.coverModel
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.MangaWithStats
import com.waffil.app.data.settings.LibraryDisplay
import com.waffil.app.ui.theme.Brand
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenManga: (Long) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LibraryViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var sortMenu by remember { mutableStateOf(false) }
    // "files" or "folder" while the type dialog is open; the chosen type is kept until the picker returns.
    var addRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingType by rememberSaveable { mutableStateOf(ComicType.MANGA) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.onAction(LibraryAction.AddFiles(uris, pendingType))
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onAction(LibraryAction.AddFolder(uri, pendingType))
    }
    addRequest?.let { request ->
        TypeDialog(
            title = if (request == "folder") "Add folder as" else "Add files as",
            initial = state.tab,
            confirmLabel = if (request == "folder") "Choose folder" else "Choose files",
            onConfirm = { type ->
                addRequest = null
                pendingType = type
                if (request == "folder") folderPicker.launch(null) else picker.launch(arrayOf("*/*"))
            },
            onDismiss = { addRequest = null },
        )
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
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text("WAFFIL", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.2.sp, color = Ink)
                            Text("YOUR PERSONAL COMIC SHELF", fontSize = 9.sp, letterSpacing = 1.5.sp, color = Muted)
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenBrowse) {
                            GlassIcon(GlassKind.BROWSE, contentDescription = "Browse")
                        }
                        IconButton(onClick = onOpenHistory) {
                            GlassIcon(GlassKind.HISTORY, contentDescription = "History")
                        }
                        if (state.isScanning) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Green, strokeWidth = 2.dp)
                            }
                        } else {
                            IconButton(onClick = { viewModel.onAction(LibraryAction.Refresh) }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh library", tint = Green)
                            }
                        }
                        IconButton(onClick = { viewModel.onAction(LibraryAction.SetDisplay(state.display.next())) }) {
                        Icon(
                            when (state.display) {
                                LibraryDisplay.GRID -> Icons.Outlined.GridView
                                LibraryDisplay.COMPACT -> Icons.Outlined.ViewModule
                                LibraryDisplay.LIST -> Icons.Outlined.ViewList
                            },
                            contentDescription = "Display: ${state.display.label}",
                            tint = Green,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                            GlassIcon(GlassKind.SETTINGS, contentDescription = "Settings")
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
                TypeTabs(state, onSelect = { viewModel.onAction(LibraryAction.SetTab(it)) })
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = when (state.display) {
                LibraryDisplay.GRID -> GridCells.Adaptive(112.dp)
                LibraryDisplay.COMPACT -> GridCells.Adaptive(80.dp)
                LibraryDisplay.LIST -> GridCells.Fixed(1)
            },
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(if (state.display == LibraryDisplay.COMPACT) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (state.display == LibraryDisplay.GRID) 14.dp else 8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Hero(
                    count = state.items.size,
                    onAddFiles = { addRequest = "files" },
                    onAddFolder = { addRequest = "folder" },
                )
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
            if (state.visibleItems.isEmpty() && !state.isLoading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        when {
                            state.items.isEmpty() -> "Your shelf is waiting. Add files, or a folder where each sub-folder is a series."
                            state.tabCounts[state.tab] == 0 -> "No ${state.tab.label} yet. Add a folder or files and choose ${state.tab.label}."
                            else -> "Nothing matches this filter."
                        },
                        color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(state.visibleItems, key = { it.manga.id }) { item ->
                val open = { onOpenManga(item.manga.id) }
                when (state.display) {
                    LibraryDisplay.LIST -> MangaRow(item, onOpen = open, onAction = viewModel::onAction)
                    else -> MangaTile(item, compact = state.display == LibraryDisplay.COMPACT, onOpen = open, onAction = viewModel::onAction)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun TypeTabs(state: LibraryState, onSelect: (ComicType) -> Unit) {
    val types = ComicType.entries
    TabRow(selectedTabIndex = types.indexOf(state.tab), containerColor = Canvas, contentColor = Green) {
        types.forEach { type ->
            val selected = type == state.tab
            Tab(
                selected = selected,
                onClick = { onSelect(type) },
                text = {
                    Text(
                        "${type.label} ${state.tabCounts[type] ?: 0}",
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Green else Muted,
                    )
                },
            )
        }
    }
}

/** Picks Manga, Manhwa or Manhua. */
@Composable
private fun TypeDialog(
    title: String,
    initial: ComicType,
    confirmLabel: String,
    onConfirm: (ComicType) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                ComicType.entries.forEach { type ->
                    Row(
                        Modifier.fillMaxWidth().clickable { selected = type }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == type, onClick = { selected = type })
                        Text(type.label, color = Ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selected) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryChips(state: LibraryState, onSelect: (CategoryFilter) -> Unit) {
    val filters = listOf<CategoryFilter>(CategoryFilter.All, CategoryFilter.Unread, CategoryFilter.Favorites) + state.categories.map { CategoryFilter.Named(it) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters) { filter ->
            val label = when (filter) {
                CategoryFilter.All -> "All"
                CategoryFilter.Favorites -> "Favorites"
                CategoryFilter.Unread -> "Unread"
                is CategoryFilter.Named -> filter.name
            }
            FilterChip(selected = state.category == filter, onClick = { onSelect(filter) }, label = { Text(label) })
        }
    }
}

@Composable
private fun Hero(count: Int, onAddFiles: () -> Unit, onAddFolder: () -> Unit) {
    Surface(color = Brand, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Text("Stories,\nkept close.", color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("$count ${if (count == 1) "title" else "titles"} in your collection", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddFolder,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add folder", modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = onAddFiles, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Add files", color = Color.White, modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Long press or the ⋮ button opens [menu]. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.tileClicks(onOpen: () -> Unit, onMenu: () -> Unit) =
    combinedClickable(onClick = onOpen, onLongClick = onMenu)

@Composable
private fun Cover(manga: MangaEntity, modifier: Modifier, iconSize: Int = 32) {
    Box(modifier.clip(RoundedCornerShape(if (iconSize < 28) 8.dp else 14.dp)).background(Mint)) {
        if (manga.coverPath != null) {
            AsyncImage(
                model = coverModel(manga.coverPath),
                contentDescription = manga.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Green, modifier = Modifier.align(Alignment.Center).size(iconSize.dp))
        }
    }
}

@Composable
private fun Badges(item: MangaWithStats, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (item.unreadCount > 0) {
            Surface(color = Brand, shape = RoundedCornerShape(6.dp)) {
                Text("${item.unreadCount}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        if (item.manga.favorite) {
            Icon(Icons.Filled.Star, contentDescription = "Favorite", tint = Color(0xFFFFC94D), modifier = Modifier.size(18.dp))
        }
    }
}

private fun chapterLabel(count: Int) = "$count ${if (count == 1) "chapter" else "chapters"}"

/** Grid cell; [compact] uses smaller covers with a one-line title. */
@Composable
private fun MangaTile(item: MangaWithStats, compact: Boolean, onOpen: () -> Unit, onAction: (LibraryAction) -> Unit) {
    val manga = item.manga
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().tileClicks(onOpen) { menu = true }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f)) {
            Cover(manga, Modifier.fillMaxSize(), iconSize = if (compact) 24 else 32)
            Badges(item, Modifier.align(Alignment.TopStart).padding(if (compact) 4.dp else 6.dp))
            if (!compact) {
                Box(Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = Color.White)
                    }
                }
            }
            MangaMenu(item, expanded = menu, onDismiss = { menu = false }, onAction = onAction)
        }
        Text(
            manga.title, color = Ink, fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.SemiBold,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (compact) 4.dp else 6.dp),
        )
        if (!compact) Text(chapterLabel(item.chapterCount), color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun MangaRow(item: MangaWithStats, onOpen: () -> Unit, onAction: (LibraryAction) -> Unit) {
    val manga = item.manga
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().tileClicks(onOpen) { menu = true }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Cover(manga, Modifier.width(52.dp).height(74.dp), iconSize = 22)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(manga.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(chapterLabel(item.chapterCount), color = Muted, fontSize = 12.sp)
                Badges(item)
            }
            manga.category?.let { Text(it, color = Green, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = Muted) }
            MangaMenu(item, expanded = menu, onDismiss = { menu = false }, onAction = onAction)
        }
    }
}

/** Favorite, type, category and remove actions shared by every display mode. */
@Composable
private fun MangaMenu(item: MangaWithStats, expanded: Boolean, onDismiss: () -> Unit, onAction: (LibraryAction) -> Unit) {
    val manga = item.manga
    var categoryDialog by remember { mutableStateOf(false) }
    var typeDialog by remember { mutableStateOf(false) }

    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(if (manga.favorite) "Remove favorite" else "Add to favorites") },
            onClick = { onDismiss(); onAction(LibraryAction.ToggleFavorite(item)) },
        )
        DropdownMenuItem(text = { Text("Set type") }, onClick = { onDismiss(); typeDialog = true })
        DropdownMenuItem(text = { Text("Set category") }, onClick = { onDismiss(); categoryDialog = true })
        DropdownMenuItem(text = { Text("Remove from Waffil") }, onClick = { onDismiss(); onAction(LibraryAction.Remove(manga.id)) })
    }

    if (typeDialog) {
        TypeDialog(
            title = "Type",
            initial = ComicType.of(manga.type),
            confirmLabel = "Save",
            onConfirm = { type -> typeDialog = false; onAction(LibraryAction.SetType(manga.id, type)) },
            onDismiss = { typeDialog = false },
        )
    }

    if (categoryDialog) {
        var text by remember { mutableStateOf(manga.category.orEmpty()) }
        AlertDialog(
            onDismissRequest = { categoryDialog = false },
            title = { Text("Category") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, placeholder = { Text("e.g. Action") }) },
            confirmButton = {
                TextButton(onClick = { categoryDialog = false; onAction(LibraryAction.SetCategory(manga.id, text)) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { categoryDialog = false }) { Text("Cancel") } },
        )
    }
}
