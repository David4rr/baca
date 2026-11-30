package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.NativeEpubBook
import uniffi.baca_core.ReaderBlock

sealed interface ScrollRow {
    data class ChapterHeader(val chapterIndex: Int, val title: String) : ScrollRow
    data class BlockRow(val chapterIndex: Int, val block: ReaderBlock) : ScrollRow
}

fun buildScrollRows(epub: NativeEpubBook): List<ScrollRow> = buildList {
    epub.chapters.forEachIndexed { chIdx, ch ->
        add(ScrollRow.ChapterHeader(chIdx, ch.title))
        ch.blocks.forEach { block -> add(ScrollRow.BlockRow(chIdx, block)) }
    }
}

fun buildChapterStartIndices(rows: List<ScrollRow>): Map<Int, Int> = buildMap {
    rows.forEachIndexed { idx, row ->
        if (row is ScrollRow.ChapterHeader) put(row.chapterIndex, idx)
    }
}

fun visibleScrollExcerpt(rows: List<ScrollRow>, firstIndex: Int): String {
    if (rows.isEmpty()) return ""
    val start = firstIndex.coerceIn(0, rows.lastIndex)
    return rows.subList(start, (start + 5).coerceAtMost(rows.size))
        .mapNotNull { (it as? ScrollRow.BlockRow)?.let { row -> blockText(row.block) } }
        .joinToString("\n")
}

@Composable
fun ReaderScrollContent(
    scrollState: LazyListState,
    rows: List<ScrollRow>,
    marginDp: Int,
    textStyle: TextStyle,
    palette: BacaPalette,
    searchQuery: String,
) {
    LazyColumn(
        state = scrollState,
        contentPadding = PaddingValues(start = marginDp.dp, end = marginDp.dp, top = 96.dp, bottom = 172.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(rows) { _, row ->
            when (row) {
                is ScrollRow.ChapterHeader -> ChapterHeaderBlock(row.chapterIndex, row.title, palette)
                is ScrollRow.BlockRow -> RenderBlock(row.block, textStyle, palette, searchQuery)
            }
        }
    }
}
