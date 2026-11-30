package com.waffil.app.ui.updates

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.waffil.app.data.db.UpdateRow
import com.waffil.app.ui.coverModel
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.DuoIcon
import com.waffil.app.ui.theme.DuoKind
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Mint
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(onOpenChapter: (Long) -> Unit, viewModel: UpdatesViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UpdatesEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Updates", color = Ink) },
                actions = {
                    if (state.isRefreshing) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = Green, strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(onClick = { viewModel.onAction(UpdatesAction.Refresh) }) {
                            DuoIcon(DuoKind.REFRESH, contentDescription = "Check for new chapters", tint = Green)
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { DuoIcon(DuoKind.MORE, contentDescription = "More", tint = Green) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Mark all as read") },
                                enabled = state.unreadCount > 0,
                                onClick = {
                                    menu = false
                                    viewModel.onAction(UpdatesAction.MarkAllRead)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        if (state.rows.isEmpty() && !state.isLoading) {
            EmptyUpdates(Modifier.fillMaxSize().padding(padding), refreshing = state.isRefreshing) {
                viewModel.onAction(UpdatesAction.Refresh)
            }
            return@Scaffold
        }
        val groups = remember(state.rows) { state.rows.groupBy { dayStart(it.addedAt) } }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            groups.forEach { (day, rows) ->
                item(key = "day-$day") { DayHeader(day) }
                items(rows, key = { it.chapterId }) { row ->
                    UpdateItem(
                        row,
                        onOpen = { onOpenChapter(row.chapterId) },
                        onToggleRead = { viewModel.onAction(UpdatesAction.SetRead(row.chapterId, !row.read)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyUpdates(modifier: Modifier, refreshing: Boolean, onRefresh: () -> Unit) {
    Column(modifier.padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        DuoIcon(DuoKind.UPDATES, tint = Green, iconSize = 40.dp)
        Text("No new chapters yet", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(
            "New chapters of online titles in your library show up here. Turn on automatic checks in Settings.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
        )
        OutlinedButton(onClick = onRefresh, enabled = !refreshing, modifier = Modifier.padding(top = 16.dp)) { Text("Check now") }
    }
}

@Composable
private fun DayHeader(day: Long) {
    Text(
        dayLabel(day).uppercase(),
        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = Muted,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UpdateItem(row: UpdateRow, onOpen: () -> Unit, onToggleRead: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .alpha(if (row.read) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.width(48.dp).height(68.dp).clip(RoundedCornerShape(8.dp)).background(Mint)) {
                if (row.coverPath != null) {
                    AsyncImage(model = coverModel(row.coverPath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    DuoIcon(DuoKind.BOOK, tint = Green, modifier = Modifier.align(Alignment.Center).size(22.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(row.mangaTitle, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.chapterName, color = Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    DateUtils.getRelativeTimeSpanString(row.addedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                    color = Muted, fontSize = 12.sp,
                )
            }
            if (!row.read) Box(Modifier.size(10.dp).clip(CircleShape).background(Green))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (row.read) "Mark as unread" else "Mark as read") },
                onClick = {
                    menu = false
                    onToggleRead()
                },
            )
        }
    }
}

/** Local midnight of the day [time] falls on. */
private fun dayStart(time: Long): Long = Calendar.getInstance().apply {
    timeInMillis = time
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(day: Long): String {
    val today = dayStart(System.currentTimeMillis())
    val yesterday = dayStart(today - 12 * 60 * 60 * 1000L)
    return when (day) {
        today -> "Today"
        yesterday -> "Yesterday"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(day))
    }
}
