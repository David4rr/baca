package com.baca.nativeapp.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import com.baca.nativeapp.theme.BacaPalettes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeBookmark
import uniffi.baca_core.NativeEpubBook
import uniffi.baca_core.NativeSettings

@Composable
fun ReaderScreen(
    book: NativeBook,
    epub: NativeEpubBook,
    palette: BacaPalette,
    settings: NativeSettings,
    bookmarks: List<NativeBookmark>,
    onToggleBookmark: (Int, String, String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onProgressCommit: (Int, Float) -> Unit,
    onUpdateSettings: (NativeSettings) -> Unit,
    onAskAi: suspend (String) -> Result<String>,
    onSessionEnd: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val startTimeMs = remember(book.id) { System.currentTimeMillis() }
    DisposableEffect(book.id) {
        onDispose { onSessionEnd(((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)) }
    }

    var isPaged by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showTypography by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAiModal by remember { mutableStateOf(false) }
    var pagedJumpRequest by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var pagedExcerpt by remember { mutableStateOf("") }

    val maxChapter = (epub.chapters.size - 1).coerceAtLeast(0)
    var currentChapter by remember(book.id) { mutableIntStateOf(book.currentChapter.toInt().coerceIn(0, maxChapter)) }
    var overallFraction by remember(book.id) { mutableFloatStateOf(book.progressPercent.coerceIn(0f, 1f)) }

    val fontFamily = remember(settings.fontFamily) { BacaPalettes.fontFamily(settings.fontFamily) }
    val textStyle = remember(settings, palette, fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = settings.fontSize.toInt().sp, lineHeight = (settings.fontSize.toFloat() * settings.lineHeight).sp, color = palette.textPrimary)
    }

    val scrollRows = remember(epub) { buildScrollRows(epub) }
    val chapterStarts = remember(scrollRows) { buildChapterStartIndices(scrollRows) }
    val scrollState = rememberLazyListState(initialFirstVisibleItemIndex = chapterStarts[currentChapter] ?: 0)
    val scope = rememberCoroutineScope()

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }.distinctUntilChanged().collect { scrolling ->
            if (!scrolling && !isPaged && scrollRows.isNotEmpty()) {
                val idx = scrollState.firstVisibleItemIndex.coerceIn(0, scrollRows.lastIndex)
                val chIdx = when (val r = scrollRows[idx]) {
                    is ScrollRow.ChapterHeader -> r.chapterIndex
                    is ScrollRow.BlockRow -> r.chapterIndex
                }
                val frac = ((idx + 1).toFloat() / scrollRows.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                currentChapter = chIdx; overallFraction = frac; onProgressCommit(chIdx, frac)
            }
        }
    }

    fun jumpToChapter(chIdx: Int) {
        val clamped = chIdx.coerceIn(0, maxChapter)
        currentChapter = clamped
        val approxFrac = (clamped + 1).toFloat() / epub.chapters.size.coerceAtLeast(1).toFloat()
        overallFraction = approxFrac
        if (isPaged) pagedJumpRequest = clamped to System.nanoTime()
        else scope.launch { chapterStarts[clamped]?.let { scrollState.scrollToItem(it) } }
        onProgressCommit(clamped, approxFrac)
    }

    val bookmarkedChapters = remember(bookmarks) { bookmarks.map { it.chapterIndex.toInt() }.toSet() }

    Box(
        modifier = Modifier.fillMaxSize().background(palette.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { isFullscreen = !isFullscreen },
    ) {
        if (!isPaged) {
            ReaderScrollContent(scrollState, scrollRows, settings.marginHorizontal.toInt(), textStyle, palette, searchQuery)
        } else {
            PagedNativeContent(
                epub = epub, currentChapter = currentChapter, jumpRequest = pagedJumpRequest,
                textStyle = textStyle, palette = palette, highlightQuery = searchQuery, marginDp = settings.marginHorizontal.toInt(),
                onPageSettled = { ch, frac, excerpt ->
                    currentChapter = ch; overallFraction = frac; pagedExcerpt = excerpt; onProgressCommit(ch, frac)
                },
            )
        }

        AnimatedVisibility(!isFullscreen, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }, modifier = Modifier.align(Alignment.TopCenter)) {
            ReaderTopBar(
                epub = epub, palette = palette, isBookmarked = currentChapter in bookmarkedChapters,
                isPaged = isPaged, showSearch = showSearch, searchQuery = searchQuery, onBack = onBack,
                onOpenTypography = { showTypography = true }, onOpenToc = { showToc = true },
                onToggleBookmark = {
                    val ch = epub.chapters.getOrNull(currentChapter)
                    onToggleBookmark(currentChapter, ch?.title ?: "Chapter ${currentChapter + 1}", ch?.blocks?.firstOrNull()?.let { blockText(it).take(100) } ?: "")
                },
                onToggleSearch = { showSearch = !showSearch },
                onTogglePaged = {
                    val nextPaged = !isPaged; isPaged = nextPaged
                    if (!nextPaged) scope.launch { chapterStarts[currentChapter]?.let { scrollState.scrollToItem(it) } }
                    else pagedJumpRequest = currentChapter to System.nanoTime()
                },
                onSearchQueryChange = { searchQuery = it }, onJumpChapter = ::jumpToChapter, onCloseSearch = { showSearch = false; searchQuery = "" },
            )
        }

        AnimatedVisibility(!isFullscreen, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }, modifier = Modifier.align(Alignment.BottomCenter)) {
            ReaderBottomBar(
                currentChapter = currentChapter, totalChapters = epub.chapters.size.coerceAtLeast(1),
                overallFraction = overallFraction, palette = palette, onOpenAi = { showAiModal = true },
                onScrubChapter = { currentChapter = it }, onScrubFinish = ::jumpToChapter,
                onChangeTheme = { themeId -> onUpdateSettings(settings.copy(theme = themeId)) },
            )
        }
    }

    val visibleExcerpt = remember(currentChapter, isPaged, pagedExcerpt, scrollState.firstVisibleItemIndex) {
        if (isPaged && pagedExcerpt.isNotBlank()) pagedExcerpt else visibleScrollExcerpt(scrollRows, scrollState.firstVisibleItemIndex)
    }
    ReaderSheetsHost(
        showTypography = showTypography, showToc = showToc, showAiModal = showAiModal,
        epub = epub, currentChapter = currentChapter, bookmarks = bookmarks, settings = settings, palette = palette, visibleExcerpt = visibleExcerpt,
        onDismissTypography = { showTypography = false }, onDismissToc = { showToc = false }, onDismissAi = { showAiModal = false },
        onUpdateSettings = onUpdateSettings, onSelectChapter = ::jumpToChapter, onDeleteBookmark = onDeleteBookmark, onAskAi = onAskAi,
    )
}
