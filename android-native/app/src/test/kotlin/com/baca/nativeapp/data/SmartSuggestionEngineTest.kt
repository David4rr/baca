package com.baca.nativeapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

class SmartSuggestionEngineTest {

    private fun book(
        id: String,
        title: String,
        author: String,
        lastReadAt: Long = 0L,
        progress: Float = 0f,
    ): NativeBook = NativeBook(
        id = id,
        title = title,
        author = author,
        filePath = "/books/$id.epub",
        format = "epub",
        coverImage = null,
        totalChapters = 5u,
        currentChapter = 0u,
        progressPercent = progress,
        lastReadAt = lastReadAt,
        createdAt = 10L,
    )

    private fun candidate(id: String, title: String, creator: String): NativeSearchBook =
        NativeSearchBook(
            identifier = id,
            title = title,
            creator = creator,
            description = "",
            coverUrl = "https://example.org/$id.jpg",
            epubUrl = "https://archive.org/download/$id/$id.epub",
            pdfUrl = null,
            hasEpub = true,
            hasPdf = false,
        )

    @Test
    fun `empty library yields non-personalized classics curation`() {
        val rec = SmartSuggestionEngine.deriveRecommendation(emptyList())
        assertFalse(rec.isPersonalized)
        assertEquals("", rec.query)
        assertNull(rec.anchorBookTitle)
    }

    @Test
    fun `uses most recently read author when user reads a book`() {
        val rec = SmartSuggestionEngine.deriveRecommendation(
            listOf(
                book("1", "Old Book", "Old Author", lastReadAt = 50L),
                book("2", "Pride and Prejudice", "Jane Austen", lastReadAt = 500L, progress = 0.4f),
            ),
        )
        assertTrue(rec.isPersonalized)
        assertEquals("Jane Austen", rec.query)
        assertEquals("Pride and Prejudice", rec.anchorBookTitle)
    }

    @Test
    fun `detects recurring topic across multiple shelf books`() {
        val rec = SmartSuggestionEngine.deriveRecommendation(
            listOf(
                book("1", "Foundations of Physics", "Author A", lastReadAt = 300L),
                book("2", "Modern Physics Lectures", "Author B", lastReadAt = 200L),
            ),
        )
        assertTrue(rec.isPersonalized)
        assertEquals("physics", rec.query)
    }

    @Test
    fun `falls back cleanly to title keywords when author is generic PDF label`() {
        val rec = SmartSuggestionEngine.deriveRecommendation(
            listOf(book("1", "Stoic Meditations Notebook", "Dokumen PDF", lastReadAt = 100L)),
        )
        assertTrue(rec.isPersonalized)
        assertEquals("stoic meditations", rec.query)
    }

    @Test
    fun `filters out books already saved in local library`() {
        val library = listOf(book("1", "Pride and Prejudice", "Jane Austen"))
        val filtered = SmartSuggestionEngine.filterSuggestions(
            libraryBooks = library,
            candidates = listOf(
                candidate("a1", "Pride and Prejudice", "Jane Austen"),
                candidate("a2", "Emma", "Jane Austen"),
            ),
        )
        assertEquals(listOf("a2"), filtered.map { it.identifier })
    }

    @Test
    fun `handles symbols-only titles and mixed case duplicates cleanly`() {
        val rec = SmartSuggestionEngine.deriveRecommendation(
            listOf(book("1", "!!! --- 12345", "???")),
        )
        assertFalse(rec.isPersonalized)
        assertEquals("", rec.query)

        val library = listOf(book("1", "  PRIDE AND PREJUDICE ", "Jane Austen"))
        val filtered = SmartSuggestionEngine.filterSuggestions(
            libraryBooks = library,
            candidates = listOf(
                candidate("a1", "pride and prejudice", "Austen"),
                candidate("a2", "Sense and Sensibility", "Jane Austen"),
            ),
        )
        assertEquals(listOf("a2"), filtered.map { it.identifier })
    }
}
