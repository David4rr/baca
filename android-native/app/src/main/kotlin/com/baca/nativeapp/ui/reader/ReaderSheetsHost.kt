package com.baca.nativeapp.ui.reader

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.NativeBookmark
import uniffi.baca_core.NativeEpubBook
import uniffi.baca_core.NativeSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSheetsHost(
    showTypography: Boolean,
    showToc: Boolean,
    showAiModal: Boolean,
    epub: NativeEpubBook,
    currentChapter: Int,
    bookmarks: List<NativeBookmark>,
    settings: NativeSettings,
    palette: BacaPalette,
    visibleExcerpt: String,
    onDismissTypography: () -> Unit,
    onDismissToc: () -> Unit,
    onDismissAi: () -> Unit,
    onUpdateSettings: (NativeSettings) -> Unit,
    onSelectChapter: (Int) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onAskAi: suspend (String) -> Result<String>,
) {
    if (showTypography) {
        ModalBottomSheet(onDismissRequest = onDismissTypography, containerColor = palette.surface) {
            TypographySheet(settings = settings, palette = palette, onUpdate = onUpdateSettings)
        }
    }
    if (showToc) {
        ModalBottomSheet(onDismissRequest = onDismissToc, containerColor = palette.surface) {
            TocAndBookmarksSheet(
                epub = epub,
                currentChapter = currentChapter,
                bookmarks = bookmarks,
                palette = palette,
                onSelectChapter = { idx -> onDismissToc(); onSelectChapter(idx) },
                onDeleteBookmark = onDeleteBookmark,
            )
        }
    }
    if (showAiModal) {
        AiExplanationSheet(
            chapterTitle = epub.chapters.getOrNull(currentChapter)?.title ?: "Chapter ${currentChapter + 1}",
            excerpt = visibleExcerpt,
            palette = palette,
            onAskAi = onAskAi,
            onDismiss = onDismissAi,
        )
    }
}
