package com.waffil.app.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waffil.app.data.db.DownloadRow
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.downloads.formatBytes
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(onBack: () -> Unit, viewModel: DownloadsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(DownloadsAction.DismissMessage)
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all downloads?") },
            text = { Text("Saved chapters are removed from this device and the queue is cleared. Your library and reading progress stay.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; viewModel.onAction(DownloadsAction.ClearAll) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Downloads", fontWeight = FontWeight.Bold, color = Ink) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Green) }
                },
                actions = {
                    if (state.hasActive) {
                        IconButton(onClick = { viewModel.onAction(DownloadsAction.PauseAll) }) {
                            Icon(Icons.Outlined.Pause, contentDescription = "Pause all", tint = Green)
                        }
                    } else if (state.hasPaused) {
                        IconButton(onClick = { viewModel.onAction(DownloadsAction.ResumeAll) }) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Resume all", tint = Green)
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = Green) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (state.hasFailed) {
                                DropdownMenuItem(text = { Text("Retry failed") }, onClick = { menu = false; viewModel.onAction(DownloadsAction.RetryFailed) })
                            }
                            DropdownMenuItem(text = { Text("Delete all downloads") }, onClick = { menu = false; confirmClear = true })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    "${state.downloaded} chapter${if (state.downloaded == 1) "" else "s"} saved on this device · ${formatBytes(state.bytes)}",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = Mint)
            }
            if (state.rows.isEmpty()) {
                item {
                    Text(
                        "No downloads waiting. Use the download button on a chapter to save it for offline reading.",
                        color = Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(20.dp),
                    )
                }
            }
            items(state.rows, key = { it.download.chapterId }) { row ->
                QueueRow(row, onAction = viewModel::onAction)
                HorizontalDivider(color = Mint)
            }
        }
    }
}

@Composable
private fun QueueRow(row: DownloadRow, onAction: (DownloadsAction) -> Unit) {
    val download = row.download
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.mangaTitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(row.chapterName, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            when (download.state) {
                DownloadStatus.DOWNLOADING -> {
                    if (download.totalPages > 0) {
                        LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth(), color = Green)
                        Text("${download.donePages} / ${download.totalPages} pages", color = Muted, fontSize = 11.sp)
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green)
                        Text("Getting the page list", color = Muted, fontSize = 11.sp)
                    }
                }
                DownloadStatus.QUEUED -> Text("Waiting", color = Muted, fontSize = 11.sp)
                DownloadStatus.PAUSED -> Text("Paused", color = Muted, fontSize = 11.sp)
                DownloadStatus.FAILED -> Text(download.error ?: "Download failed", color = Color(0xFFB3261E), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                DownloadStatus.DONE -> Unit
            }
        }
        if (download.state == DownloadStatus.FAILED || download.state == DownloadStatus.PAUSED) {
            IconButton(onClick = { onAction(DownloadsAction.Retry(download.chapterId)) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Retry", tint = Green)
            }
        }
        IconButton(onClick = { onAction(DownloadsAction.Cancel(download.chapterId)) }) {
            Icon(Icons.Outlined.Close, contentDescription = "Remove from queue", tint = Muted)
        }
    }
}
