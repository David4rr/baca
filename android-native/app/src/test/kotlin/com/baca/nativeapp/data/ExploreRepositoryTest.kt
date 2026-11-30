package com.baca.nativeapp.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreRepositoryTest {

    private fun localBook(
        id: String,
        title: String,
        author: String,
        lastReadAt: Long = 100L,
    ): NativeBook = NativeBook(
        id = id,
        title = title,
        author = author,
        filePath = "/books/$id.epub",
        format = "epub",
        coverImage = null,
        totalChapters = 10u,
        currentChapter = 2u,
        progressPercent = 0.25f,
        lastReadAt = lastReadAt,
        createdAt = 50L,
    )

    private fun fakeBook(id: String, title: String = "Book $id"): NativeSearchBook =
        NativeSearchBook(
            identifier = id,
            title = title,
            creator = "Author $id",
            description = "Desc",
            coverUrl = "https://example.org/$id.jpg",
            epubUrl = "https://example.org/$id.epub",
            pdfUrl = null,
            hasEpub = true,
            hasPdf = false,
        )

    @Test
    fun `explore starts with no active chip and toggles category cleanly with cache`() = runTest {
        var calls = 0
        val repo = ExploreRepository(
            scope = this,
            debounceMs = 100L,
            gateway = object : ExploreGateway {
                override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>> {
                    calls++
                    return Result.success(listOf(fakeBook("${query}_$page")))
                }
            },
        )

        assertNull(repo.activeCategory)
        repo.syncLibraryBooks(listOf(localBook("1", "The Republic", "Plato")), fetchSuggestions = true)
        advanceUntilIdle()
        assertEquals(1, calls)
        assertNull(repo.activeCategory)
        assertTrue(repo.isRecommendationMode)
        assertEquals("Plato_1", repo.results.first().identifier)
        assertEquals("Plato_1", repo.dashboardSuggestions.first().identifier)

        repo.selectCategory("Philosophy")
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals("Philosophy", repo.activeCategory)
        assertEquals("Philosophy_1", repo.results.first().identifier)

        // Tapping active chip again toggles filter OFF and restores personalized recommendation from cache
        repo.selectCategory("Philosophy")
        advanceUntilIdle()
        assertEquals(2, calls)
        assertNull(repo.activeCategory)
        assertEquals("Plato_1", repo.results.first().identifier)
    }

    @Test
    fun `newer query response is never overwritten by slower stale search`() = runTest {
        val repo = ExploreRepository(
            scope = this,
            debounceMs = 50L,
            gateway = object : ExploreGateway {
                override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>> {
                    if (query == "slow") delay(500) else delay(10)
                    return Result.success(listOf(fakeBook(query)))
                }
            },
        )

        repo.onQueryChanged("slow")
        advanceTimeBy(100) // triggers "slow"
        repo.onQueryChanged("fast")
        advanceUntilIdle()

        assertEquals("fast", repo.results.single().identifier)
        assertNull(repo.errorMsg)
    }

    @Test
    fun `prefetch warms page 2 and refresh preserves cached list on offline error`() = runTest {
        var failNext = false
        var calls = 0
        val repo = ExploreRepository(
            scope = this,
            debounceMs = 0L,
            gateway = object : ExploreGateway {
                override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>> {
                    calls++
                    if (failNext) return Result.failure(RuntimeException("Offline"))
                    val count = if (page == 1) 10 else 3
                    return Result.success((1..count).map { fakeBook("${page}_$it") })
                }
            },
        )

        repo.ensureInitialLoaded()
        advanceUntilIdle()
        // Page 1 + background prefetch of Page 2 both completed
        assertEquals(2, calls)
        assertTrue(repo.hasMore)

        // Load page 2 uses prefetched cache (no extra network call)
        repo.loadNextPage()
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(13, repo.results.size)
        assertFalse(repo.hasMore)

        // Refresh fails offline -> preserves existing 13 items & invokes non-fatal callback
        failNext = true
        var warning: String? = null
        repo.refresh { warning = it }
        advanceUntilIdle()
        assertEquals(13, repo.results.size)
        assertEquals("Offline", warning)
        assertNull(repo.errorMsg)
    }

    @Test
    fun `loadNextPage surfaces failure callback instead of swallowing errors`() = runTest {
        val repo = ExploreRepository(
            scope = this,
            debounceMs = 0L,
            gateway = object : ExploreGateway {
                override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>> =
                    when (page) {
                        1 -> Result.success((1..10).map { fakeBook("1_$it") })
                        else -> Result.failure(RuntimeException("Server 503"))
                    }
            },
        )

        repo.ensureInitialLoaded()
        advanceUntilIdle()
        assertEquals(10, repo.results.size)
        assertTrue(repo.hasMore)

        var loadMoreErr: String? = null
        repo.loadNextPage { loadMoreErr = it }
        advanceUntilIdle()
        assertEquals("Server 503", loadMoreErr)
        assertFalse(repo.isLoadingMore)
    }

    @Test
    fun `deduplicates overlapping page items and recovers recommendations from offline failure`() = runTest {
        var offline = true
        val repo = ExploreRepository(
            scope = this,
            debounceMs = 0L,
            gateway = object : ExploreGateway {
                override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean): Result<List<NativeSearchBook>> {
                    if (offline) return Result.failure(RuntimeException("Network down"))
                    return when (page) {
                        1 -> Result.success((1..10).map { fakeBook("item_$it", "Book $it") })
                        else -> Result.success(listOf(fakeBook("item_10", "Book 10"), fakeBook("item_11", "Book 11")))
                    }
                }
            },
        )

        repo.syncLibraryBooks(listOf(localBook("lib1", "Book 1", "Author 1")), fetchSuggestions = true)
        advanceUntilIdle()
        assertEquals("Network down", repo.recommendationsError)
        assertTrue(repo.dashboardSuggestions.isEmpty())

        offline = false
        repo.retryRecommendations()
        advanceUntilIdle()
        assertNull(repo.recommendationsError)
        // Book 1 is already owned -> excluded from dashboardSuggestions (9 left)
        assertEquals(9, repo.dashboardSuggestions.size)

        // Page 2 returns duplicate item_10 + fresh item_11 -> total 11 unique items in results
        repo.loadNextPage()
        advanceUntilIdle()
        assertEquals(11, repo.results.size)
        assertEquals(11, repo.results.map { it.identifier }.toSet().size)
    }
}
