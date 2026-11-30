package com.waffil.app.ui.manga

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaScreen(mangaId: Long, onOpenChapter: (Long) -> Unit, onBack: () -> Unit, onOpenDownloads: () -> Unit = {}) {
    val viewModel: MangaViewModel = koinViewModel(key = "manga-$mangaId") { parametersOf(mangaId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val openChapter by rememberUpdatedState(onOpenChapter)
    val back by rememberUpdatedState(onBack)
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Downloads run in the background; on Android 13+ the notification needs a one-time permission.
    fun startDownload(scope: DownloadScope) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.onAction(MangaAction.Download(scope))
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MangaEvent.OpenReader -> openChapter(event.chapterId)
                MangaEvent.Gone -> back()
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(MangaAction.DismissMessage)
        }
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(state.manga?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, color = Ink) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Green) }
                },
                actions = {
                    val favorite = state.manga?.favorite == true
                    IconButton(onClick = { viewModel.onAction(MangaAction.ToggleFavorite) }) {
                        Icon(
                            if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (favorite) "Remove favorite" else "Add to favorites",
                            tint = if (favorite) Color(0xFFE0A800) else Green,
                        )
                    }
                    if (state.isOnline) {
                        if (state.isRefreshing) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Green, strokeWidth = 2.dp)
                            }
                        } else {
                            IconButton(onClick = { viewModel.onAction(MangaAction.Refresh) }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh chapters", tint = Green)
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.onAction(MangaAction.ToggleSort) }) {
                        Icon(Icons.Outlined.SwapVert, contentDescription = "Reverse chapter order", tint = Green)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = Green) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Mark all as read") }, onClick = { menu = false; viewModel.onAction(MangaAction.MarkAll(true)) })
                            DropdownMenuItem(text = { Text("Mark all as unread") }, onClick = { menu = false; viewModel.onAction(MangaAction.MarkAll(false)) })
                            if (state.isOnline) {
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Download next 5 unread") }, onClick = { menu = false; startDownload(DownloadScope.NextUnread(5)) })
                                DropdownMenuItem(text = { Text("Download all unread") }, onClick = { menu = false; startDownload(DownloadScope.AllUnread) })
                                DropdownMenuItem(text = { Text("Download all") }, onClick = { menu = false; startDownload(DownloadScope.All) })
                                DropdownMenuItem(text = { Text("Delete downloads") }, onClick = { menu = false; viewModel.onAction(MangaAction.DeleteAllDownloads) })
                                DropdownMenuItem(text = { Text("Manage downloads") }, onClick = { menu = false; onOpenDownloads() })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        val manga = state.manga
        if (state.isLoading || manga == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Green) }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { Header(manga, state, onContinue = { viewModel.onAction(MangaAction.Continue) }) }
            items(state.visibleChapters, key = { it.id }) { chapter ->
                ChapterRow(
                    chapter,
                    download = state.downloads[chapter.id],
                    online = state.isOnline,
                    onDownload = { startDownload(it) },
                    onAction = viewModel::onAction,
                )
                HorizontalDivider(color = Mint)
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun Header(manga: MangaEntity, state: MangaState, onContinue: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.width(104.dp).height(148.dp).clip(RoundedCornerShape(14.dp)).background(Mint)) {
            if (manga.coverPath != null) {
                AsyncImage(model = coverModel(manga.coverPath), contentDescription = manga.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Green, modifier = Modifier.align(Alignment.Center).size(32.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(manga.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                "${state.chapters.size} ${if (state.chapters.size == 1) "chapter" else "chapters"} · ${state.unreadCount} unread",
                color = Muted, fontSize = 13.sp,
            )
            manga.category?.let { Text(it, color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(4.dp))
            val next = state.continueChapter
            if (next != null) {
                val started = state.chapters.any { it.lastReadAt != null }
                Button(onClick = onContinue, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (started) "Continue" else "Start reading", modifier = Modifier.padding(start = 6.dp))
                }
                Text(next.name, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRow(
    chapter: ChapterEntity,
    download: DownloadEntity?,
    online: Boolean,
    onDownload: (DownloadScope) -> Unit,
    onAction: (MangaAction) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val textColor = if (chapter.read) Muted else Ink
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { onAction(MangaAction.OpenChapter(chapter)) }, onLongClick = { menu = true })
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(chapter.name, color = textColor, fontSize = 14.sp, fontWeight = if (chapter.read) FontWeight.Normal else FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val detail = buildList {
                    add(chapter.format.uppercase())
                    if (!chapter.read && chapter.lastReadAt != null && chapter.pageCount > 0) add("Page ${chapter.lastPage + 1} / ${chapter.pageCount}")
                    if (chapter.read) add("Read")
                }.joinToString(" · ")
                Text(detail, color = Muted, fontSize = 11.sp)
            }
            if (online) DownloadButton(download, chapter, onDownload, onAction)
            IconButton(onClick = { onAction(MangaAction.ToggleBookmark(chapter)) }) {
                Icon(
                    if (chapter.bookmark) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (chapter.bookmark) "Remove bookmark" else "Bookmark",
                    tint = if (chapter.bookmark) Green else Muted,
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (chapter.read) "Mark as unread" else "Mark as read") },
                onClick = { menu = false; onAction(MangaAction.ToggleRead(chapter)) },
            )
            DropdownMenuItem(text = { Text("Mark previous as read") }, onClick = { menu = false; onAction(MangaAction.MarkPreviousRead(chapter)) })
            if (online) {
                val saved = download?.state
                if (saved == DownloadStatus.DONE) {
                    DropdownMenuItem(text = { Text("Delete download") }, onClick = { menu = false; onAction(MangaAction.DeleteDownload(chapter)) })
                } else if (saved == null || saved == DownloadStatus.FAILED || saved == DownloadStatus.PAUSED) {
                    DropdownMenuItem(text = { Text("Download") }, onClick = { menu = false; onDownload(DownloadScope.Only(chapter)) })
                }
                DropdownMenuItem(text = { Text("Download from here") }, onClick = { menu = false; onDownload(DownloadScope.From(chapter)) })
            }
        }
    }
}

/** One button that changes with the chapter's download: start, waiting, progress, paused, failed or saved. */
@Composable
private fun DownloadButton(
    download: DownloadEntity?,
    chapter: ChapterEntity,
    onDownload: (DownloadScope) -> Unit,
    onAction: (MangaAction) -> Unit,
) {
    when (download?.state) {
        null -> IconButton(onClick = { onDownload(DownloadScope.Only(chapter)) }) {
            Icon(Icons.Outlined.Download, contentDescription = "Download", tint = Muted)
        }
        DownloadStatus.QUEUED -> IconButton(onClick = { onAction(MangaAction.CancelDownload(chapter.id)) }) {
            Icon(Icons.Outlined.Schedule, contentDescription = "Queued. Tap to cancel", tint = Muted)
        }
        DownloadStatus.DOWNLOADING -> IconButton(onClick = { onAction(MangaAction.CancelDownload(chapter.id)) }) {
            Box(contentAlignment = Alignment.Center) {
                if ((download?.totalPages ?: 0) > 0) {
                    CircularProgressIndicator(progress = { download?.progress ?: 0f }, modifier = Modifier.size(24.dp), color = Green, strokeWidth = 2.dp)
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Green, strokeWidth = 2.dp)
                }
                Icon(Icons.Outlined.Close, contentDescription = "Downloading. Tap to cancel", tint = Green, modifier = Modifier.size(12.dp))
            }
        }
        DownloadStatus.PAUSED -> IconButton(onClick = { onAction(MangaAction.RetryDownload(chapter.id)) }) {
            Icon(Icons.Outlined.Pause, contentDescription = "Paused. Tap to resume", tint = Muted)
        }
        DownloadStatus.FAILED -> IconButton(onClick = { onAction(MangaAction.RetryDownload(chapter.id)) }) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Download failed. Tap to retry", tint = Color(0xFFB3261E))
        }
        DownloadStatus.DONE -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.DownloadDone, contentDescription = "Downloaded", tint = Green)
        }
    }
}
