package com.waffil.app.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.source.PageSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import timber.log.Timber

@Composable
fun ReaderScreen(bookId: Long, onBack: () -> Unit) {
    val viewModel: ReaderViewModel = koinViewModel(key = "reader-$bookId") { parametersOf(bookId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(state.keepScreenOn) {
        view.keepScreenOn = state.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            state.error != null -> Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(state.error.orEmpty(), color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.onAction(ReaderAction.Retry) }) { Text("Retry") }
                    TextButton(onClick = onBack) { Text("Back", color = Color.White) }
                }
            }
            else -> ReaderContent(state, viewModel::onAction, onBack)
        }
    }
}

@Composable
private fun ReaderContent(state: ReaderState, onAction: (ReaderAction) -> Unit, onBack: () -> Unit) {
    val source = state.source ?: return
    val widthPx = LocalContext.current.resources.displayMetrics.widthPixels
    val webtoon = state.mode == ReaderMode.WEBTOON
    val pagerState = rememberPagerState(initialPage = state.currentPage) { state.pageCount }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
    val scope = rememberCoroutineScope()
    val currentPage by rememberUpdatedState(state.currentPage)
    val report by rememberUpdatedState(onAction)

    // Align the newly active view with the saved position, then report scrolling from it.
    LaunchedEffect(webtoon) {
        if (webtoon) listState.scrollToItem(currentPage) else pagerState.scrollToPage(currentPage)
        if (webtoon) snapshotFlow { listState.firstVisibleItemIndex }.collect { report(ReaderAction.PageChanged(it)) }
        else snapshotFlow { pagerState.currentPage }.collect { report(ReaderAction.PageChanged(it)) }
    }

    // Warm the cache so the next pages are ready before the reader gets there.
    LaunchedEffect(source, state.currentPage) {
        for (i in state.currentPage + 1..minOf(state.currentPage + 3, state.pageCount - 1)) {
            try {
                source.load(i, widthPx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "ReaderScreen: prefetch $i failed")
            }
        }
    }

    val rtl = state.mode == ReaderMode.PAGED_RTL
    fun goBy(delta: Int) {
        scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + delta).coerceIn(0, state.pageCount - 1)) }
    }
    fun onPageTap(fraction: Float) = when (tapAction(fraction, rtl)) {
        TapAction.PREVIOUS -> goBy(-1)
        TapAction.NEXT -> goBy(1)
        TapAction.TOGGLE_MENU -> onAction(ReaderAction.ToggleChrome)
    }

    Box(
        Modifier.fillMaxSize().then(
            if (webtoon) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onAction(ReaderAction.ToggleChrome)
            } else Modifier
        )
    ) {
        if (webtoon) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(state.pageCount, key = { it }) { PageImage(source, it, widthPx, fit = false) }
            }
        } else {
            HorizontalPager(
                state = pagerState,
                reverseLayout = rtl,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page -> ZoomableBox(onTap = ::onPageTap) { PageImage(source, page, widthPx, fit = true) } }
        }

        AnimatedVisibility(state.chromeVisible, Modifier.align(Alignment.TopCenter)) {
            TopChrome(state, onBack, onMode = { onAction(ReaderAction.SetMode(it)) })
        }
        AnimatedVisibility(state.chromeVisible, Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.7f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("${state.currentPage + 1} / ${state.pageCount}", color = Color.White)
                if (state.pageCount > 1) {
                    val direction = if (state.mode == ReaderMode.PAGED_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        Slider(
                            value = state.currentPage.toFloat(),
                            valueRange = 0f..(state.pageCount - 1).toFloat(),
                            onValueChange = { value ->
                                scope.launch {
                                    if (webtoon) listState.scrollToItem(value.toInt()) else pagerState.scrollToPage(value.toInt())
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopChrome(state: ReaderState, onBack: () -> Unit, onMode: (ReaderMode) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.7f)).statusBarsPadding().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White) }
        Text(state.book?.title.orEmpty(), color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Reading mode", tint = Color.White) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf(
                    ReaderMode.PAGED_RTL to "Right to left",
                    ReaderMode.PAGED_LTR to "Left to right",
                    ReaderMode.WEBTOON to "Webtoon (vertical)",
                ).forEach { (mode, label) ->
                    DropdownMenuItem(
                        text = { Text(if (mode == state.mode) "✓  $label" else label) },
                        onClick = { menu = false; onMode(mode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageImage(source: PageSource, index: Int, widthPx: Int, fit: Boolean) {
    val bitmap by produceState<ImageBitmap?>(null, source, index) {
        value = runCatching { source.load(index, widthPx)?.asImageBitmap() }
            .onFailure { Timber.w(it, "ReaderScreen: page $index failed") }
            .getOrNull()
    }
    val image = bitmap
    if (image == null) {
        Box(
            (if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(360.dp)),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator(color = Color.White) }
    } else {
        Image(
            bitmap = image,
            contentDescription = "Page ${index + 1}",
            contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth,
            modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        )
    }
}
