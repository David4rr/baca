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
    cacheTtlMs: Long = 5L * 60L * 1000L,
    private val debounceMs: Long = 320L,
) {
    var query by mutableStateOf(""); private set
    var activeCategory by mutableStateOf<String?>(null); private set
    var results by mutableStateOf<List<NativeSearchBook>>(emptyList()); private set
    var currentPage by mutableIntStateOf(1); private set
    var hasMore by mutableStateOf(false); private set
    var isLoading by mutableStateOf(false); private set
    var isRefreshing by mutableStateOf(false); private set
    var isLoadingMore by mutableStateOf(false); private set
    var errorMsg by mutableStateOf<String?>(null); private set
    var recommendationContext by mutableStateOf(SmartSuggestionEngine.deriveRecommendation(emptyList())); private set
    var dashboardSuggestions by mutableStateOf<List<NativeSearchBook>>(emptyList()); private set
    var recommendationsLoading by mutableStateOf(false); private set
    var recommendationsError by mutableStateOf<String?>(null); private set

    private val pageCache = ExplorePageCache(cacheTtlMs)
    private var rawRecommendationCandidates: List<NativeSearchBook> = emptyList()
    private var latestLibraryBooks: List<NativeBook> = emptyList()
    private var searchJob: Job? = null
    private var recommendationJob: Job? = null
    private var prefetchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var activeGeneration = 0L
    private var recGeneration = 0L
    private var initialized = false

    val isRecommendationMode: Boolean get() = query.trim().isEmpty() && activeCategory == null
    val effectiveTerm: String get() = query.trim().ifEmpty { activeCategory ?: recommendationContext.query }

    fun syncLibraryBooks(libraryBooks: List<NativeBook>, fetchSuggestions: Boolean = true) {
        val nextRec = SmartSuggestionEngine.deriveRecommendation(libraryBooks)
        val queryChanged = nextRec.query != recommendationContext.query
        latestLibraryBooks = libraryBooks
        recommendationContext = nextRec
        if (rawRecommendationCandidates.isNotEmpty()) {
            dashboardSuggestions = SmartSuggestionEngine.filterSuggestions(libraryBooks, rawRecommendationCandidates)
        }
        if (!fetchSuggestions) return
        val needsFetch = !initialized || queryChanged || (rawRecommendationCandidates.isEmpty() && !recommendationsLoading)
        if (!needsFetch) return
        if (isRecommendationMode) {
            initialized = true
            launchSearch(term = nextRec.query, debounced = false, forceRefresh = false)
        } else {
            loadDashboardRecommendations(forceRefresh = false)
        }
    }

    fun retryRecommendations() {
        if (isRecommendationMode) launchSearch(term = recommendationContext.query, debounced = false, forceRefresh = true)
        else loadDashboardRecommendations(forceRefresh = true)
    }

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
        val togglingOff = activeCategory == category && query.isBlank()
        activeCategory = if (togglingOff) null else category
        query = ""
        initialized = true
        launchSearch(term = effectiveTerm, debounced = false, forceRefresh = false)
    }

    fun refresh(onNonFatalError: (String) -> Unit = {}) {
        initialized = true
        val term = effectiveTerm
        val gen = ++activeGeneration
        searchJob?.cancel(); prefetchJob?.cancel(); loadMoreJob?.cancel()
        isRefreshing = true
        errorMsg = null
        searchJob = scope.launch {
            gateway.searchOnline(term, 1, forceRefresh = true)
                .onSuccess { list ->
                    if (gen != activeGeneration) return@onSuccess
                    applyFirstPageSuccess(term, list, gen, syncDash = isRecommendationMode)
                    isRefreshing = false
                }
                .onFailure { err ->
                    if (gen != activeGeneration) return@onFailure
                    isRefreshing = false
                    val msg = err.message ?: "Gagal memperbarui pencarian"
                    if (results.isEmpty()) errorMsg = msg else onNonFatalError(msg)
                    if (isRecommendationMode && dashboardSuggestions.isEmpty()) recommendationsError = msg
                }
        }
    }

    fun retry() = launchSearch(term = effectiveTerm, debounced = false, forceRefresh = true)

    fun loadNextPage(onError: (String) -> Unit = {}) {
        if (isLoading || isLoadingMore || !hasMore) return
        val term = effectiveTerm
        val nextPage = currentPage + 1
        val gen = activeGeneration
        pageCache.get(term, nextPage)?.let { cached ->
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
                    pageCache.put(term, nextPage, list)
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
        val syncDash = isRecommendationMode
        searchJob?.cancel(); prefetchJob?.cancel(); loadMoreJob?.cancel()
        isLoadingMore = false; isRefreshing = false; errorMsg = null
        if (!forceRefresh) {
            pageCache.get(term, 1)?.let { cached ->
                results = cached; currentPage = 1; hasMore = cached.size >= PAGE_THRESHOLD; isLoading = false
                if (syncDash) applyRecommendationSuccess(cached)
                schedulePrefetch(term, nextPage = 2, gen = gen)
                return
            }
        }
        isLoading = true
        if (syncDash) { recommendationsLoading = true; recommendationsError = null }
        searchJob = scope.launch {
            if (debounced && debounceMs > 0L) delay(debounceMs)
            gateway.searchOnline(term, 1, forceRefresh = forceRefresh)
                .onSuccess { list ->
                    if (gen != activeGeneration) return@onSuccess
                    applyFirstPageSuccess(term, list, gen, syncDash)
                    isLoading = false
                }
                .onFailure { err ->
                    if (gen != activeGeneration) return@onFailure
                    isLoading = false
                    val msg = err.message ?: "Gagal memuat pencarian"
                    errorMsg = msg
                    if (syncDash) { recommendationsLoading = false; recommendationsError = msg }
                }
        }
    }

    private fun loadDashboardRecommendations(forceRefresh: Boolean) {
        val term = recommendationContext.query
        val gen = ++recGeneration
        recommendationJob?.cancel()
        if (!forceRefresh) {
            pageCache.get(term, 1)?.let { cached -> applyRecommendationSuccess(cached); return }
        }
        recommendationsLoading = true
        recommendationsError = null
        recommendationJob = scope.launch {
            gateway.searchOnline(term, 1, forceRefresh = forceRefresh)
                .onSuccess { list ->
                    if (gen != recGeneration) return@onSuccess
                    pageCache.put(term, 1, list)
                    applyRecommendationSuccess(list)
                }
                .onFailure { err ->
                    if (gen != recGeneration) return@onFailure
                    recommendationsLoading = false
                    recommendationsError = err.message ?: "Gagal memuat rekomendasi"
                }
        }
    }

    private fun applyFirstPageSuccess(term: String, list: List<NativeSearchBook>, gen: Long, syncDash: Boolean) {
        pageCache.put(term, 1, list)
        results = list; currentPage = 1; hasMore = list.size >= PAGE_THRESHOLD
        if (syncDash) applyRecommendationSuccess(list)
        schedulePrefetch(term, nextPage = 2, gen = gen)
    }

    private fun applyRecommendationSuccess(list: List<NativeSearchBook>) {
        rawRecommendationCandidates = list
        dashboardSuggestions = SmartSuggestionEngine.filterSuggestions(latestLibraryBooks, list)
        recommendationsLoading = false
        recommendationsError = null
    }

    private fun schedulePrefetch(term: String, nextPage: Int, gen: Long) {
        if (!hasMore || pageCache.get(term, nextPage) != null) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            delay(450)
            if (gen != activeGeneration) return@launch
            gateway.searchOnline(term, nextPage, forceRefresh = false)
                .onSuccess { list -> if (gen == activeGeneration) pageCache.put(term, nextPage, list) }
        }
    }

    private fun appendUniquePage(newItems: List<NativeSearchBook>, page: Int) {
        val existingIds = results.mapTo(HashSet(results.size)) { it.identifier }
        results = results + newItems.filter { existingIds.add(it.identifier) }
        currentPage = page
        hasMore = newItems.size >= PAGE_THRESHOLD
    }

    companion object {
        private const val PAGE_THRESHOLD = 8
        fun findSavedMatch(libraryBooks: List<NativeBook>, candidate: NativeSearchBook): NativeBook? =
            matchSavedLibraryBook(libraryBooks, candidate)
    }
}
