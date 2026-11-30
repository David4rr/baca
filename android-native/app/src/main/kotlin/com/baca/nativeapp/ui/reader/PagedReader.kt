package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.baca.nativeapp.theme.BacaPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import uniffi.baca_core.NativeEpubBook
import uniffi.baca_core.ReaderBlock

data class PagedItem(
    val chapterIndex: Int,
    val headerTitle: String?,
    val blocks: List<ReaderBlock>,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PagedNativeContent(
    epub: NativeEpubBook,
    currentChapter: Int,
    jumpRequest: Pair<Int, Long>?,
    textStyle: TextStyle,
    palette: BacaPalette,
    highlightQuery: String,
    marginDp: Int,
    onPageSettled: (chapterIndex: Int, overallFraction: Float, firstBlockText: String) -> Unit,
) {
    val fontResolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = marginDp.dp, vertical = 104.dp),
    ) {
        val maxWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val maxHeightPx = constraints.maxHeight.coerceAtLeast(1)
        val headerReservePx = with(density) { 128.dp.roundToPx() }
        val blockSpacingPx = with(density) { 14.dp.roundToPx() }

        var pages by remember { mutableStateOf<List<PagedItem>?>(null) }

        LaunchedEffect(epub, textStyle, maxWidthPx, maxHeightPx) {
            pages = null
            pages = withContext(Dispatchers.Default) {
                val measurer = TextMeasurer(
                    defaultFontFamilyResolver = fontResolver,
                    defaultDensity = density,
                    defaultLayoutDirection = layoutDirection,
                    cacheSize = 0,
                )
                paginateEpub(epub, textStyle, measurer, maxWidthPx, maxHeightPx, headerReservePx, blockSpacingPx)
            }
        }

        val readyPages = pages
        if (readyPages == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            return@BoxWithConstraints
        }

        val initialPage = remember(readyPages) {
            readyPages.indexOfFirst { it.chapterIndex == currentChapter }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { readyPages.size })

        LaunchedEffect(jumpRequest, readyPages) {
            val (targetCh, _) = jumpRequest ?: return@LaunchedEffect
            val targetPage = readyPages.indexOfFirst { it.chapterIndex == targetCh }.coerceAtLeast(0)
            if (targetPage != pagerState.currentPage) {
                pagerState.scrollToPage(targetPage)
            }
        }

        LaunchedEffect(pagerState.settledPage, readyPages) {
            val item = readyPages.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
            val frac = (pagerState.settledPage + 1).toFloat() / readyPages.size.coerceAtLeast(1).toFloat()
            val excerpt = item.blocks.take(4).joinToString("\n") { blockText(it) }
            onPageSettled(item.chapterIndex, frac, excerpt)
        }

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIdx ->
            val page = readyPages[pageIdx]
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                page.headerTitle?.let { title ->
                    ChapterHeaderBlock(chapterIndex = page.chapterIndex, title = title, palette = palette)
                }
                page.blocks.forEach { block ->
                    RenderBlock(block, textStyle, palette, highlightQuery)
                }
            }
        }
    }
}

private suspend fun paginateEpub(
    epub: NativeEpubBook,
    textStyle: TextStyle,
    measurer: TextMeasurer,
    maxWidthPx: Int,
    maxHeightPx: Int,
    headerReservePx: Int,
    blockSpacingPx: Int,
): List<PagedItem> {
    val out = mutableListOf<PagedItem>()
    epub.chapters.forEachIndexed { chIdx, ch ->
        yield()
        val currentBlocks = mutableListOf<ReaderBlock>()
        var pendingHeader: String? = ch.title
        var usedHeight = headerReservePx

        ch.blocks.forEach { block ->
            val measured = measurer.measure(
                text = blockText(block),
                style = textStyle,
                constraints = Constraints(maxWidth = maxWidthPx),
            )
            val blockH = measured.size.height + blockSpacingPx
            if (usedHeight + blockH > maxHeightPx && currentBlocks.isNotEmpty()) {
                out.add(PagedItem(chIdx, pendingHeader, currentBlocks.toList()))
                currentBlocks.clear()
                pendingHeader = null
                usedHeight = 0
            }
            currentBlocks.add(block)
            usedHeight += blockH
        }
        if (currentBlocks.isNotEmpty() || pendingHeader != null) {
            out.add(PagedItem(chIdx, pendingHeader, currentBlocks.toList()))
        }
    }
    return if (out.isEmpty()) listOf(PagedItem(0, null, emptyList())) else out
}
