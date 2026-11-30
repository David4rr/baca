package com.baca.nativeapp.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

interface ExploreGateway {
    suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>>
}

@Stable
class ExploreRepository(
    private val scope: CoroutineScope,
    private val gateway: ExploreGateway,
    private val cacheTtlMs: Long = 5L * 60L * 1000L,
    private val debounceMs: Long = 320L,
) {
    private data class CachedPage(val items: List<NativeSearchBook>, val storedAtMs: Long)

    var query by mutableStateOf("")
        private set
    var activeCategory by mutableStateOf("Classic")
        private set
    var results by mutableStateOf<List<NativeSearchBook>>(emptyList())
        private set
    var currentPage by mutableIntStateOf(1)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set
    var errorMsg by mutableStateOf<String?>(null)
        private set

    private val pageCache = LinkedHashMap<Pair<String, Int>, CachedPage>(32, 0.75f, true)
    private var searchJob: Job? = null
    private var prefetchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var activeGeneration = 0L
    private var initialized = false

    val effectiveTerm: String
        get() = query.trim().ifBlank { activeCategory }

    fun ensureInitialLoaded() {
        if (initialized) return
        initialized = true
        launchSearch(term = effectiveTerm, debounced = false, forceRefresh = false)
    }

    fun onQueryChanged(newQuery: String) {
        if (query == newQuery) return
        query = newQuery
        initialized = true
        launchSearch(term = effectiveTerm, debounced = newQuery.isNotBlank(), forceRefresh = false)
    }

    fun selectCategory(category: String) {
        val changed = activeCategory != category || query.isNotBlank()
        activeCategory = category
        query = ""
        initialized = true
        if (changed || results.isEmpty()) {
            launchSearch(term = effectiveTerm, debounced = false, forceRefresh = false)
        }
    }

    fun refresh(onNonFatalError: (String) -> Unit = {}) {
        initialized = true
        val term = effectiveTerm
        val gen = ++activeGeneration
        searchJob?.cancel()
        prefetchJob?.cancel()
        loadMoreJob?.cancel()
        isRefreshing = true
        errorMsg = null

        searchJob = scope.launch {
            gateway.searchOnline(term, 1, forceRefresh = true)
                .onSuccess { list ->
                    if (gen != activeGeneration) return@onSuccess
                    putCache(term, 1, list)
                    results = list
                    currentPage = 1
                    hasMore = list.size >= PAGE_THRESHOLD
                    isRefreshing = false
                    schedulePrefetch(term, nextPage = 2, gen = gen)
                }
                .onFailure { err ->
                    if (gen != activeGeneration) return@onFailure
                    isRefreshing = false
                    val msg = err.message ?: "Gagal memperbarui pencarian"
                    if (results.isEmpty()) errorMsg = msg else onNonFatalError(msg)
                }
        }
    }

    fun retry() {
        launchSearch(term = effectiveTerm, debounced = false, forceRefresh = true)
    }

    fun loadNextPage(onError: (String) -> Unit = {}) {
        if (isLoading || isLoadingMore || !hasMore) return
        val term = effectiveTerm
        val nextPage = currentPage + 1
        val gen = activeGeneration

        getValidCache(term, nextPage)?.let { cached ->
            appendUniquePage(cached, nextPage)
            schedulePrefetch(term, nextPage + 1, gen)
            return
        }

        isLoadingMore = true
        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            gateway.searchOnline(term, nextPage, forceRefresh = false)
                .onSuccess { list ->
                    if (gen != activeGeneration) return@onSuccess
                    putCache(term, nextPage, list)
                    appendUniquePage(list, nextPage)
                    isLoadingMore = false
                    if (hasMore) schedulePrefetch(term, nextPage + 1, gen)
                }
                .onFailure { err ->
                    if (gen != activeGeneration) return@onFailure
                    isLoadingMore = false
                    onError(err.message ?: "Gagal memuat halaman berikutnya")
                }
        }
    }

    private fun launchSearch(term: String, debounced: Boolean, forceRefresh: Boolean) {
        val gen = ++activeGeneration
        searchJob?.cancel()
        prefetchJob?.cancel()
        loadMoreJob?.cancel()
        isLoadingMore = false
        isRefreshing = false
        errorMsg = null

        if (!forceRefresh) {
            getValidCache(term, 1)?.let { cached ->
                results = cached
                currentPage = 1
                hasMore = cached.size >= PAGE_THRESHOLD
                isLoading = false
                schedulePrefetch(term, nextPage = 2, gen = gen)
                return
            }
        }

        isLoading = true
        searchJob = scope.launch {
            if (debounced && debounceMs > 0L) delay(debounceMs)
            gateway.searchOnline(term, 1, forceRefresh = forceRefresh)
                .onSuccess { list ->
                    if (gen != activeGeneration) return@onSuccess
                    putCache(term, 1, list)
                    results = list
                    currentPage = 1
                    hasMore = list.size >= PAGE_THRESHOLD
                    isLoading = false
                    schedulePrefetch(term, nextPage = 2, gen = gen)
                }
                .onFailure { err ->
                    if (gen != activeGeneration) return@onFailure
                    isLoading = false
                    errorMsg = err.message ?: "Gagal memuat pencarian"
                }
        }
    }

    private fun schedulePrefetch(term: String, nextPage: Int, gen: Long) {
        if (!hasMore || getValidCache(term, nextPage) != null) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            delay(450)
            if (gen != activeGeneration) return@launch
            gateway.searchOnline(term, nextPage, forceRefresh = false)
                .onSuccess { list ->
                    if (gen == activeGeneration) putCache(term, nextPage, list)
                }
        }
    }

    private fun appendUniquePage(newItems: List<NativeSearchBook>, page: Int) {
        val existingIds = results.mapTo(HashSet(results.size)) { it.identifier }
        val fresh = newItems.filter { existingIds.add(it.identifier) }
        results = results + fresh
        currentPage = page
        hasMore = newItems.size >= PAGE_THRESHOLD
    }

    private fun getValidCache(term: String, page: Int): List<NativeSearchBook>? = synchronized(pageCache) {
        val key = term.trim().lowercase() to page
        val entry = pageCache[key] ?: return null
        if (System.currentTimeMillis() - entry.storedAtMs > cacheTtlMs) {
            pageCache.remove(key)
            return null
        }
        return entry.items
    }

    private fun putCache(term: String, page: Int, items: List<NativeSearchBook>) = synchronized(pageCache) {
        if (pageCache.size >= MAX_CACHE_ENTRIES) {
            val eldest = pageCache.keys.firstOrNull()
            if (eldest != null) pageCache.remove(eldest)
        }
        pageCache[term.trim().lowercase() to page] = CachedPage(items, System.currentTimeMillis())
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 32
        private const val PAGE_THRESHOLD = 8

        fun findSavedMatch(libraryBooks: List<NativeBook>, candidate: NativeSearchBook): NativeBook? {
            val titleNorm = candidate.title.trim()
            val authorNorm = candidate.creator.trim()
            return libraryBooks.firstOrNull { book ->
                book.title.equals(titleNorm, ignoreCase = true) &&
                    (authorNorm.isBlank() ||
                        book.author.equals(authorNorm, ignoreCase = true) ||
                        book.author.contains(authorNorm, ignoreCase = true))
            } ?: libraryBooks.firstOrNull { it.title.equals(titleNorm, ignoreCase = true) }
        }
    }
}
