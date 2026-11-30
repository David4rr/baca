package com.baca.nativeapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.baca_core.NativeBook

class BookReadingStateTest {

    private fun book(
        id: String,
        lastReadAt: Long = 0L,
        currentChapter: UInt = 0u,
        progress: Float = 0f,
    ): NativeBook = NativeBook(
        id = id,
        title = "Book $id",
        author = "Author $id",
        filePath = "/books/$id.epub",
        format = "epub",
        coverImage = null,
        totalChapters = 10u,
        currentChapter = currentChapter,
        progressPercent = progress,
        lastReadAt = lastReadAt,
        createdAt = 100L,
    )

    @Test
    fun `newly downloaded book without opens shows no reading progress and no hero card`() {
        val fresh = book("fresh", lastReadAt = 0L, currentChapter = 0u, progress = 0f)
        assertFalse(fresh.hasStartedReading())
        assertNull(formatBookProgressLabel(fresh))
        assertNull(selectHeroReadingBook(listOf(fresh)))
    }

    @Test
    fun `opened or progressed book surfaces real progress and hero selection`() {
        val unread = book("unread", lastReadAt = 0L, progress = 0f)
        val started = book("started", lastReadAt = 200L, currentChapter = 0u, progress = 0f)
        val mid = book("mid", lastReadAt = 500L, currentChapter = 3u, progress = 0.42f)

        assertTrue(started.hasStartedReading())
        assertEquals("0%", formatBookProgressLabel(started))
        assertEquals("42%", formatBookProgressLabel(mid))
        assertEquals("mid", selectHeroReadingBook(listOf(unread, started, mid))?.id)
    }

    @Test
    fun `clamps extreme NaN, infinite, negative, and overflow progress safely`() {
        val nanBook = book("nan", lastReadAt = 1L, progress = Float.NaN)
        val infBook = book("inf", lastReadAt = 1L, progress = Float.POSITIVE_INFINITY)
        val negBook = book("neg", lastReadAt = 1L, progress = -3.5f)
        val overBook = book("over", lastReadAt = 1L, progress = 2.75f)

        assertEquals(0f, nanBook.clampedProgress(), 0.0001f)
        assertEquals(0f, infBook.clampedProgress(), 0.0001f)
        assertEquals(0f, negBook.clampedProgress(), 0.0001f)
        assertEquals(1f, overBook.clampedProgress(), 0.0001f)
        assertEquals("Selesai", formatBookProgressLabel(overBook))
    }
}
