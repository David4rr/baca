package com.baca.nativeapp.data

import uniffi.baca_core.BacaCore
import uniffi.baca_core.DownloadProgressListener
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

internal class ExplorePageCache(
    private val ttlMs: Long,
    private val maxEntries: Int = 32,
) {
    private data class Entry(val items: List<NativeSearchBook>, val storedAtMs: Long)

    private val entries = LinkedHashMap<Pair<String, Int>, Entry>(maxEntries, 0.75f, true)

    fun get(term: String, page: Int): List<NativeSearchBook>? = synchronized(entries) {
        val key = term.trim().lowercase() to page
        val entry = entries[key] ?: return null
        if (System.currentTimeMillis() - entry.storedAtMs > ttlMs) {
            entries.remove(key)
            return null
        }
        entry.items
    }

    fun put(term: String, page: Int, items: List<NativeSearchBook>) = synchronized(entries) {
        if (entries.size >= maxEntries) {
            entries.keys.firstOrNull()?.let(entries::remove)
        }
        entries[term.trim().lowercase() to page] = Entry(items, System.currentTimeMillis())
    }
}

internal fun matchSavedLibraryBook(libraryBooks: List<NativeBook>, candidate: NativeSearchBook): NativeBook? {
    val titleNorm = candidate.title.trim()
    val authorNorm = candidate.creator.trim()
    return libraryBooks.firstOrNull { book ->
        book.title.trim().equals(titleNorm, ignoreCase = true) &&
            (authorNorm.isBlank() ||
                book.author.trim().equals(authorNorm, ignoreCase = true) ||
                book.author.contains(authorNorm, ignoreCase = true))
    } ?: libraryBooks.firstOrNull { it.title.trim().equals(titleNorm, ignoreCase = true) }
}

internal inline fun createExploreGateway(crossinline ioCall: suspend ((BacaCore) -> List<NativeSearchBook>) -> Result<List<NativeSearchBook>>): ExploreGateway =
    object : ExploreGateway {
        override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean) =
            ioCall { it.searchOnline(query, page.toUInt(), forceRefresh) }
    }

internal inline fun createDownloadGateway(crossinline ioCall: suspend ((BacaCore) -> NativeBook) -> Result<NativeBook>): DownloadGateway =
    object : DownloadGateway {
        override suspend fun downloadBook(item: NativeSearchBook, format: String, onProgress: (Float) -> Unit) =
            ioCall { core ->
                val direct = if (format == "pdf") item.pdfUrl else item.epubUrl
                core.downloadOnlineBook(
                    item.identifier,
                    item.title,
                    item.creator,
                    format,
                    direct,
                    object : DownloadProgressListener { override fun onProgress(progress: Float) = onProgress(progress) },
                )
            }
    }
