package com.baca.nativeapp.ui.reader

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface PdfPageState {
    data object Loading : PdfPageState
    data class Ready(val bitmap: ImageBitmap) : PdfPageState
    data class Error(val message: String) : PdfPageState
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PdfPageImage(
    renderer: PdfRenderer,
    pageCache: LruCache<Int, ImageBitmap>,
    pageIndex: Int,
    zoomScale: Float,
    offsetX: Float,
    offsetY: Float,
    onDoubleTapZoom: () -> Unit,
    onPanZoom: (Float, Float, Float) -> Unit,
    onSingleTap: () -> Unit,
) {
    var pageState by remember(pageIndex) {
        val cached = synchronized(pageCache) { pageCache.get(pageIndex) }
        mutableStateOf<PdfPageState>(if (cached != null) PdfPageState.Ready(cached) else PdfPageState.Loading)
    }

    LaunchedEffect(pageIndex) {
        if (pageState is PdfPageState.Ready) return@LaunchedEffect
        pageState = withContext(Dispatchers.IO) {
            synchronized(pageCache) { pageCache.get(pageIndex) }?.let { PdfPageState.Ready(it) }
                ?: renderPdfPage(renderer, pageIndex).fold(
                    onSuccess = { bmp ->
                        synchronized(pageCache) { pageCache.put(pageIndex, bmp) }
                        PdfPageState.Ready(bmp)
                    },
                    onFailure = { err ->
                        PdfPageState.Error(err.message ?: "Gagal merender halaman ${pageIndex + 1}")
                    },
                )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .pointerInput(pageIndex) {
                detectTapGestures(onTap = { onSingleTap() }, onDoubleTap = { onDoubleTapZoom() })
            }
            .then(
                if (zoomScale > 1.05f) {
                    Modifier.pointerInput(pageIndex) {
                        detectTransformGestures { _, pan, zoom, _ -> onPanZoom(zoom, pan.x, pan.y) }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (val state = pageState) {
            is PdfPageState.Ready -> Image(
                bitmap = state.bitmap,
                contentDescription = "Halaman ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoomScale; scaleY = zoomScale; translationX = offsetX; translationY = offsetY
                },
            )
            PdfPageState.Loading -> ContainedLoadingIndicator()
            is PdfPageState.Error -> Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Halaman ${pageIndex + 1} gagal dirender",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun PdfTopBar(title: String, palette: BacaPalette, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(palette.bg.copy(alpha = 0.92f)).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(onClick = onBack, shape = CircleShape, color = palette.surface, shadowElevation = 4.dp, modifier = Modifier.size(40.dp).border(0.5.dp, palette.border, CircleShape)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Kembali", tint = palette.textPrimary)
            }
        }
        Text(title, fontFamily = FontFamily.Serif, color = palette.textPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
fun PdfBottomScrubber(
    currentPage: Int,
    pageCount: Int,
    palette: BacaPalette,
    onJumpPage: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().background(palette.bg.copy(alpha = 0.92f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pageCount > 1) {
            Slider(
                value = currentPage.toFloat(),
                onValueChange = { onJumpPage(it.toInt().coerceIn(0, pageCount - 1)) },
                valueRange = 0f..(pageCount - 1).toFloat(),
                colors = SliderDefaults.colors(thumbColor = palette.textPrimary, activeTrackColor = palette.textPrimary, inactiveTrackColor = palette.border),
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
        Text("Page ${currentPage + 1} of $pageCount", color = palette.textSecondary, fontSize = 12.sp)
    }
}

fun renderPdfPage(renderer: PdfRenderer, pageIndex: Int): Result<ImageBitmap> = try {
    Result.success(
        synchronized(renderer) {
            renderer.openPage(pageIndex).use { page ->
                val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp.asImageBitmap()
            }
        },
    )
} catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
