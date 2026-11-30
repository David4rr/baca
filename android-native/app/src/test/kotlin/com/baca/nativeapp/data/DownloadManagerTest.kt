package com.baca.nativeapp.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {

    private fun sampleItem() = NativeSearchBook(
        identifier = "id-1",
        title = "Sample",
        creator = "Author",
        description = "",
        coverUrl = "",
        epubUrl = "https://archive.org/1.epub",
        pdfUrl = null,
        hasEpub = true,
        hasPdf = false,
    )

    @Test
    fun `deduplicates concurrent downloads and emits progress`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val observedActive = mutableListOf<Float>()
        val manager = DownloadManager(
            scope = this,
            ioDispatcher = dispatcher,
            gateway = object : DownloadGateway {
                override suspend fun downloadBook(
                    item: NativeSearchBook,
                    format: String,
                    onProgress: (Float) -> Unit,
                ): Result<NativeBook> {
                    calls++
                    onProgress(0.5f)
                    delay(50)
                    onProgress(1.0f)
                    return Result.success(
                        NativeBook("b1", item.title, item.creator, "/tmp/b1.epub", "epub", null, 5u, 0u, 0f, 0L, 1L)
                    )
                }
            },
        )

        var completedCount = 0
        val item = sampleItem()
        manager.enqueue(item, "epub", onComplete = { completedCount++ }, onFailure = {})
        // Duplicate call while active must be ignored
        manager.enqueue(item, "epub", onComplete = { completedCount++ }, onFailure = {})
        assertTrue(manager.isDownloadingAnyFormat("id-1"))

        testScheduler.advanceTimeBy(10)
        testScheduler.runCurrent()
        manager.progressFor("id-1", "epub")?.let { observedActive.add(it.progress) }

        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(1, completedCount)
        assertTrue(manager.activeDownloads.isEmpty())
        assertTrue(observedActive.contains(0.5f))
    }
}
