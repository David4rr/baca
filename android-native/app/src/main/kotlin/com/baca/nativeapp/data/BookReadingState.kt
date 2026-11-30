package com.baca.nativeapp.data

import uniffi.baca_core.NativeBook
import kotlin.math.roundToInt

fun NativeBook.clampedProgress(): Float =
    progressPercent.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

fun NativeBook.hasStartedReading(): Boolean =
    lastReadAt > 0L || currentChapter > 0u || clampedProgress() > 0.001f

fun selectHeroReadingBook(books: List<NativeBook>): NativeBook? =
    books.filter { it.hasStartedReading() }.maxByOrNull { it.lastReadAt }

fun formatBookProgressLabel(book: NativeBook): String? {
    if (!book.hasStartedReading()) return null
    val pct = (book.clampedProgress() * 100f).roundToInt().coerceIn(0, 100)
    return if (pct >= 99) "Selesai" else "$pct%"
}
