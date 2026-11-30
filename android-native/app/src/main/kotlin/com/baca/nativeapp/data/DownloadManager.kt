package com.baca.nativeapp.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

data class ActiveDownload(
    val key: String,
    val title: String,
    val format: String,
    val progress: Float,
)

interface DownloadGateway {
    suspend fun downloadBook(
        item: NativeSearchBook,
        format: String,
        onProgress: (Float) -> Unit,
    ): Result<NativeBook>
}

@Stable
class DownloadManager(
    private val scope: CoroutineScope,
    private val gateway: DownloadGateway,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    var activeDownloads by mutableStateOf<Map<String, ActiveDownload>>(emptyMap())
        private set

    fun keyFor(identifier: String, format: String): String = "$identifier|${format.lowercase()}"

    fun progressFor(identifier: String, format: String): ActiveDownload? =
        activeDownloads[keyFor(identifier, format)]

    fun isDownloadingAnyFormat(identifier: String): Boolean =
        activeDownloads.keys.any { it.startsWith("$identifier|") }

    fun enqueue(
        item: NativeSearchBook,
        format: String,
        onComplete: (NativeBook) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val fmt = format.lowercase()
        val key = keyFor(item.identifier, fmt)
        if (activeDownloads.containsKey(key)) return

        activeDownloads = activeDownloads + (key to ActiveDownload(key, item.title, fmt, 0f))

        scope.launch {
            val result = withContext(ioDispatcher) {
                gateway.downloadBook(item, fmt) { pct ->
                    scope.launch {
                        val current = activeDownloads[key] ?: return@launch
                        activeDownloads = activeDownloads + (key to current.copy(progress = pct.coerceIn(0f, 1f)))
                    }
                }
            }
            activeDownloads = activeDownloads - key
            result
                .onSuccess(onComplete)
                .onFailure { onFailure(it.message ?: "Gagal mengunduh ${fmt.uppercase()}") }
        }
    }
}
