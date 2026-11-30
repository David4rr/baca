package com.baca.nativeapp.theme

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object LocalCoverMemoryCache {
    private val cache = LruCache<String, ImageBitmap>(48)
    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }
    fun put(key: String, bmp: ImageBitmap) { synchronized(cache) { cache.put(key, bmp) } }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Modifier.expressivePressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressivePressScale",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun BookCoverArt(
    coverDataUri: String?,
    remoteCoverUrl: String? = null,
    title: String,
    author: String,
    targetWidthPx: Int = 220,
    targetHeightPx: Int = 330,
    elevated: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val baseModifier = modifier
        .let { if (elevated) it.shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.14f)) else it }
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)

    if (!coverDataUri.isNullOrBlank()) {
        val cacheKey = remember(coverDataUri) { "${coverDataUri.length}_${coverDataUri.hashCode()}" }
        var localBitmap by remember(cacheKey) { mutableStateOf(LocalCoverMemoryCache.get(cacheKey)) }
        LaunchedEffect(cacheKey) {
            if (localBitmap != null) return@LaunchedEffect
            val decoded = withContext(Dispatchers.Default) { decodeDataUriBitmap(coverDataUri)?.asImageBitmap() }
            if (decoded != null) LocalCoverMemoryCache.put(cacheKey, decoded)
            localBitmap = decoded
        }
        Box(modifier = baseModifier) {
            if (localBitmap != null) {
                Image(bitmap = localBitmap!!, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                EditorialBookCover(title = title, author = author)
            }
        }
        return
    }

    if (!remoteCoverUrl.isNullOrBlank()) {
        val context = LocalContext.current
        var loadFailed by remember(remoteCoverUrl) { mutableStateOf(false) }
        val request = remember(context, remoteCoverUrl, targetWidthPx, targetHeightPx) {
            ImageRequest.Builder(context)
                .data(remoteCoverUrl)
                .size(targetWidthPx, targetHeightPx)
                .crossfade(false)
                .build()
        }
        Box(modifier = baseModifier) {
            if (loadFailed) {
                EditorialBookCover(title = title, author = author)
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        return
    }

    Box(modifier = baseModifier) {
        EditorialBookCover(title = title, author = author)
    }
}

private fun decodeDataUriBitmap(uri: String): android.graphics.Bitmap? = try {
    val base64Part = uri.substringAfter("base64,", "")
    if (base64Part.isEmpty()) null else {
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }
} catch (e: Exception) {
    android.util.Log.w("CoverArt", "Failed to decode cover data URI", e)
    null
}
