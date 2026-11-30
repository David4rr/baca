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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
fun Modifier.expressivePressScale(interactionSource: MutableInteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressivePressScale",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun BookCoverArt(
    coverDataUri: String?,
    remoteCoverUrl: String? = null,
    title: String,
    author: String,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(coverDataUri) { coverDataUri?.let { "${it.length}_${it.hashCode()}" } }
    var localBitmap by remember(coverDataUri) { mutableStateOf(cacheKey?.let { LocalCoverMemoryCache.get(it) }) }

    LaunchedEffect(coverDataUri) {
        if (coverDataUri.isNullOrBlank()) {
            localBitmap = null
            return@LaunchedEffect
        }
        val cached = cacheKey?.let { LocalCoverMemoryCache.get(it) }
        if (cached != null) {
            localBitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.Default) {
            decodeDataUriBitmap(coverDataUri)?.asImageBitmap()
        }
        if (decoded != null && cacheKey != null) LocalCoverMemoryCache.put(cacheKey, decoded)
        localBitmap = decoded
    }

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.14f))
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        EditorialBookCover(title = title, author = author)

        if (localBitmap != null) {
            Image(
                bitmap = localBitmap!!,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!remoteCoverUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(remoteCoverUrl).crossfade(220).build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(6.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.18f), Color.White.copy(alpha = 0.12f), Color.Transparent)
                    )
                ),
        )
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
