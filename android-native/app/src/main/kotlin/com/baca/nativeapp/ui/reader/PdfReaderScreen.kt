package com.baca.nativeapp.ui.reader

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.baca.nativeapp.theme.BacaPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.baca_core.NativeBook
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PdfReaderScreen(
    book: NativeBook,
    palette: BacaPalette,
    onProgressCommit: (Float) -> Unit,
    onSessionEnd: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val startTimeMs = remember(book.id) { System.currentTimeMillis() }
    DisposableEffect(book.id) {
        onDispose { onSessionEnd(((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)) }
    }

    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var fd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    val pageCache = remember(book.filePath) { LruCache<Int, ImageBitmap>(6) }

    LaunchedEffect(book.filePath) {
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(File(book.filePath), ParcelFileDescriptor.MODE_READ_ONLY)
                pfd to PdfRenderer(pfd)
            }
        }.onSuccess { (pfd, pdf) ->
            fd = pfd; renderer = pdf; pageCount = pdf.pageCount
        }.onFailure { errorMsg = "Gagal membuka PDF: ${it.message}" }
    }

    DisposableEffect(book.filePath) {
        onDispose {
            try { renderer?.close() } catch (_: Exception) {}
            try { fd?.close() } catch (_: Exception) {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { isFullscreen = !isFullscreen },
    ) {
        when {
            errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(errorMsg!!, color = palette.textSecondary) }
            pageCount == 0 || renderer == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
            else -> {
                val initialPage = (book.progressPercent * pageCount).toInt().coerceIn(0, pageCount - 1)
                val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
                val scope = rememberCoroutineScope()
                var zoomScale by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
                var offsetX by remember(pagerState.currentPage) { mutableFloatStateOf(0f) }
                var offsetY by remember(pagerState.currentPage) { mutableFloatStateOf(0f) }

                LaunchedEffect(pagerState.settledPage) {
                    onProgressCommit((pagerState.settledPage + 1).toFloat() / pageCount.toFloat())
                    val pdf = renderer ?: return@LaunchedEffect
                    withContext(Dispatchers.IO) {
                        listOf(pagerState.settledPage - 1, pagerState.settledPage + 1)
                            .filter { it in 0 until pageCount && synchronized(pageCache) { pageCache.get(it) } == null }
                            .forEach { idx ->
                                renderPdfPage(pdf, idx).onSuccess { bmp ->
                                    synchronized(pageCache) { pageCache.put(idx, bmp) }
                                }
                            }
                    }
                }

                HorizontalPager(state = pagerState, userScrollEnabled = zoomScale <= 1.05f, modifier = Modifier.fillMaxSize()) { index ->
                    PdfPageImage(
                        renderer = renderer!!,
                        pageCache = pageCache,
                        pageIndex = index,
                        zoomScale = if (index == pagerState.currentPage) zoomScale else 1f,
                        offsetX = if (index == pagerState.currentPage) offsetX else 0f,
                        offsetY = if (index == pagerState.currentPage) offsetY else 0f,
                        onDoubleTapZoom = {
                            if (zoomScale > 1.1f) { zoomScale = 1f; offsetX = 0f; offsetY = 0f } else zoomScale = 2f
                        },
                        onPanZoom = { z, px, py ->
                            val next = (zoomScale * z).coerceIn(1f, 3f)
                            zoomScale = next
                            if (next <= 1.05f) { offsetX = 0f; offsetY = 0f } else { offsetX += px; offsetY += py }
                        },
                        onSingleTap = { isFullscreen = !isFullscreen },
                    )
                }

                AnimatedVisibility(visible = !isFullscreen, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
                    PdfTopBar(title = book.title, palette = palette, onBack = onBack)
                }
                AnimatedVisibility(visible = !isFullscreen, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                    PdfBottomScrubber(pagerState.currentPage, pageCount, palette) { page ->
                        scope.launch { pagerState.scrollToPage(page) }
                    }
                }
            }
        }
    }
}
