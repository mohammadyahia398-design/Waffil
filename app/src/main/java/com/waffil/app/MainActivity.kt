package com.waffil.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waffil.app.data.BookEntity

private val Ink = Color(0xFF172A27)
private val Muted = Color(0xFF71807B)
private val Canvas = Color(0xFFF4F6F2)
private val Green = Color(0xFF1E594A)
private val Warning = Color(0xFFB3261E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = androidx.compose.material3.lightColorScheme(
                    primary = Green, onPrimary = Color.White, background = Canvas,
                    surface = Color.White, onSurface = Ink, secondary = Color(0xFFB9D6C9)
                )
            ) { WaffilLibrary() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaffilLibrary(viewModel: LibraryViewModel = viewModel()) {
    val context = LocalContext.current
    val loadedBooks by viewModel.books.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val books = loadedBooks.orEmpty()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { selected -> viewModel.addPicked(selected) }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WAFFIL", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.2.sp, color = Ink)
                        Text("YOUR PERSONAL COMIC SHELF", fontSize = 9.sp, letterSpacing = 1.5.sp, color = Muted)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { HeroCard(count = books.size, onAdd = { picker.launch(arrayOf("*/*")) }) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("MY LIBRARY", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp, color = Muted)
                    Text("${books.size} ${if (books.size == 1) "FILE" else "FILES"}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Green)
                }
            }
            if (loadedBooks != null && books.isEmpty()) {
                item { EmptyLibrary(onAdd = { picker.launch(arrayOf("*/*")) }) }
            } else {
                items(books, key = { it.uri }) { book ->
                    BookRow(
                        book = book,
                        available = availability[book.uri] != false,
                        onOpen = {
                            when (openWithExternalApp(context, Uri.parse(book.uri))) {
                                OpenResult.Started -> viewModel.onOpened(book.uri)
                                OpenResult.NoViewer -> viewModel.postMessage("No installed app can open this file type.")
                                OpenResult.Unreadable -> viewModel.onUnreadable(book.uri)
                            }
                        },
                        onRemove = { viewModel.remove(book) }
                    )
                }
            }
            item {
                Text(
                    "Waffil currently organizes local files. The built-in comic reader and online source engine are being added next.",
                    color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 28.dp)
                )
            }
        }
    }
}

@Composable
private fun HeroCard(count: Int, onAdd: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Green)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(listOf(Color(0xFF163B34), Color(0xFF2C7560), Color(0xFF4B9278)))
            ).padding(22.dp)
        ) {
            Column {
                Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("A SHELF OF YOUR OWN", color = Color.White, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("Stories,\nkept close.", color = Color.White, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                Spacer(Modifier.height(8.dp))
                Text("$count local ${if (count == 1) "title" else "titles"} in your collection", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Green),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add local files", modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(horizontal = 22.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFEAF2ED)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = Green, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Your shelf is waiting", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(6.dp))
        Text("Add a comic archive or PDF from your device to start building your library.", fontSize = 12.sp, lineHeight = 18.sp, color = Muted)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAdd, shape = RoundedCornerShape(12.dp)) { Text("Choose files") }
    }
}

@Composable
private fun BookRow(book: BookEntity, available: Boolean, onOpen: () -> Unit, onRemove: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 13.dp, bottom = 13.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFEAF2ED)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Green)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(book.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (available) "Saved on this device" else "File unavailable - remove it and add it again",
                    color = if (available) Muted else Warning,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            IconButton(onClick = onOpen, enabled = available) {
                Icon(Icons.Outlined.OpenInNew, contentDescription = "Open with another app", tint = if (available) Green else Muted)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove from Waffil", tint = Muted)
            }
        }
    }
}

private enum class OpenResult { Started, NoViewer, Unreadable }

private fun openWithExternalApp(context: Context, uri: Uri): OpenResult {
    if (!BookAccess.isReadable(context, uri)) return OpenResult.Unreadable
    val mime = context.contentResolver.getType(uri) ?: FileTypes.mimeFor(uri.lastPathSegment)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        context.startActivity(Intent.createChooser(intent, "Open with"))
        OpenResult.Started
    } catch (_: ActivityNotFoundException) {
        OpenResult.NoViewer
    } catch (_: SecurityException) {
        OpenResult.Unreadable
    }
}
