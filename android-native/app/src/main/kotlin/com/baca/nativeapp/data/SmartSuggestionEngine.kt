package com.baca.nativeapp.data

import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

data class SmartRecommendation(
    val query: String,
    val reasonLabel: String,
    val anchorBookTitle: String?,
    val isPersonalized: Boolean,
)

object SmartSuggestionEngine {
    private val ignoredAuthors = setOf(
        "dokumen pdf",
        "unknown author",
        "pengarang tidak dikenal",
        "unknown",
        "anonymous",
        "none",
        "n/a",
    )

    private val stopWords = setOf(
        "about", "after", "again", "against", "book", "books", "chapter", "classic", "classics",
        "collection", "complete", "dari", "dalam", "dengan", "edisi", "edition", "ebook",
        "first", "from", "guide", "handbook", "illustrated", "into", "introduction", "jilid",
        "oleh", "other", "part", "pengantar", "pada", "selected", "series", "short", "some",
        "stories", "story", "study", "tentang", "that", "their", "them", "these", "this",
        "those", "through", "title", "translated", "translation", "untuk", "volume", "volumes",
        "where", "which", "while", "with", "works", "yang",
    )

    fun deriveRecommendation(books: List<NativeBook>): SmartRecommendation {
        if (books.isEmpty()) {
            return SmartRecommendation(
                query = "",
                reasonLabel = "Pilihan Klasik Populer Archive.org",
                anchorBookTitle = null,
                isPersonalized = false,
            )
        }

        val ranked = books.sortedWith(
            compareByDescending<NativeBook> { it.lastReadAt }
                .thenByDescending { it.progressPercent }
                .thenByDescending { it.createdAt },
        )
        val anchor = ranked.first()
        val basis = if (anchor.lastReadAt > 0L || anchor.progressPercent > 0f) {
            "Karena kamu membaca \"${anchor.title}\""
        } else {
            "Terinspirasi dari \"${anchor.title}\""
        }

        val recurringTopic = findRecurringTitleKeyword(ranked.take(5))
        if (recurringTopic != null) {
            return SmartRecommendation(
                query = recurringTopic,
                reasonLabel = basis,
                anchorBookTitle = anchor.title,
                isPersonalized = true,
            )
        }

        val cleanAuthor = extractSearchableAuthor(anchor.author)
        if (cleanAuthor != null) {
            return SmartRecommendation(
                query = cleanAuthor,
                reasonLabel = basis,
                anchorBookTitle = anchor.title,
                isPersonalized = true,
            )
        }

        val titleKeywords = extractTitleKeywords(anchor.title)
        if (titleKeywords.isNotEmpty()) {
            return SmartRecommendation(
                query = titleKeywords.take(2).joinToString(" "),
                reasonLabel = basis,
                anchorBookTitle = anchor.title,
                isPersonalized = true,
            )
        }

        return SmartRecommendation(
            query = "",
            reasonLabel = "Pilihan Klasik Populer Archive.org",
            anchorBookTitle = null,
            isPersonalized = false,
        )
    }

    fun filterSuggestions(
        libraryBooks: List<NativeBook>,
        candidates: List<NativeSearchBook>,
        limit: Int = 10,
    ): List<NativeSearchBook> {
        if (candidates.isEmpty()) return emptyList()
        return candidates
            .asSequence()
            .filter { item ->
                (item.hasEpub || item.hasPdf || item.epubUrl != null || item.pdfUrl != null) &&
                    ExploreRepository.findSavedMatch(libraryBooks, item) == null
            }
            .take(limit)
            .toList()
    }

    private fun extractSearchableAuthor(rawAuthor: String): String? {
        val primary = rawAuthor.substringBefore(',').substringBefore(';').substringBefore('(').trim()
        if (primary.length !in 3..42) return null
        if (primary.equals("http", ignoreCase = true) || primary.contains("://") || primary.contains("@")) return null
        if (primary.lowercase() in ignoredAuthors) return null
        val alphaChars = primary.count { it.isLetter() }
        return if (alphaChars >= 3) primary else null
    }

    private fun findRecurringTitleKeyword(recentBooks: List<NativeBook>): String? {
        if (recentBooks.size < 2) return null
        val counts = LinkedHashMap<String, Int>()
        for (book in recentBooks) {
            for (token in extractTitleKeywords(book.title).toSet()) {
                counts[token] = (counts[token] ?: 0) + 1
            }
        }
        return counts.entries
            .filter { it.value >= 2 }
            .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length })
            ?.key
    }

    private fun extractTitleKeywords(title: String): List<String> =
        title
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { token ->
                token.length >= 4 && token.any { it.isLetter() } && token !in stopWords
            }
}
