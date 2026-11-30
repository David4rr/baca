package com.baca.nativeapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.baca.nativeapp.data.BacaAppState
import com.baca.nativeapp.data.MainTab
import com.baca.nativeapp.data.NativeRoute
import com.baca.nativeapp.theme.BacaPalettes
import com.baca.nativeapp.ui.explore.ExploreScreen
import com.baca.nativeapp.ui.reader.PdfReaderScreen
import com.baca.nativeapp.ui.reader.ReaderScreen
import com.baca.nativeapp.ui.settings.SettingsScreen
import com.baca.nativeapp.ui.shelf.ShelfScreen
import com.baca.nativeapp.ui.stats.StatsScreen

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BacaNavHost(
    appState: BacaAppState,
    onImportClick: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenUrl: (String) -> Unit,
    overlayContent: @Composable () -> Unit,
) {
    val currentSettings = appState.settings ?: return
    val readerPalette = BacaPalettes.fromName(currentSettings.theme)
    val tabStateHolder = rememberSaveableStateHolder()

    SharedTransitionLayout {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AnimatedContent(
                targetState = appState.route,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "rootRoute",
            ) { current ->
                when (current) {
                    NativeRoute.Shell -> tabStateHolder.SaveableStateProvider(appState.activeTab) {
                        when (appState.activeTab) {
                            MainTab.Shelf -> ShelfScreen(
                                books = appState.books,
                                openingBookId = appState.openingBookId,
                                importingBook = appState.importingBook,
                                sharedTransitionScope = this@SharedTransitionLayout,
                                animatedVisibilityScope = this@AnimatedContent,
                                onImportClick = onImportClick,
                                onOpenBook = appState::openBook,
                                onDeleteBook = appState::deleteBook,
                            )

                            MainTab.Stats -> StatsScreen(
                                books = appState.books,
                                stats = appState.stats,
                                totalMinutes = appState.totalMinutes,
                            )

                            MainTab.Explore -> ExploreScreen(
                                repo = appState.exploreRepository,
                                libraryBooks = appState.books,
                                downloadManager = appState.downloadManager,
                                onDownload = appState::downloadExploreBook,
                                onOpenDownloaded = appState::openBook,
                                onWarn = appState::showToast,
                            )

                            MainTab.Settings -> SettingsScreen(
                                settings = currentSettings,
                                appVersion = appState.appVersion,
                                dynamicColorEnabled = appState.dynamicColorEnabled,
                                availableUpdate = appState.availableUpdate,
                                onToggleDynamicColor = appState::setDynamicColor,
                                onSaveSettings = appState::updateSettings,
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup,
                                onCheckUpdate = appState::checkForUpdate,
                                onOpenUrl = onOpenUrl,
                            )
                        }
                    }

                    is NativeRoute.EpubReader -> ReaderScreen(
                        book = current.book,
                        epub = current.epub,
                        palette = readerPalette,
                        settings = currentSettings,
                        bookmarks = appState.bookmarks,
                        onToggleBookmark = { ch, title, snippet -> appState.toggleBookmark(current.book.id, ch, title, snippet) },
                        onDeleteBookmark = { bmId -> appState.deleteBookmark(current.book.id, bmId) },
                        onProgressCommit = { ch, frac -> appState.commitProgress(current.book.id, ch, frac) },
                        onUpdateSettings = { appState.updateSettings(it) },
                        onAskAi = appState::askAi,
                        onSessionEnd = { sec -> appState.endReadingSession(current.book.id, sec) },
                        onBack = appState::backToShell,
                    )

                    is NativeRoute.PdfReader -> PdfReaderScreen(
                        book = current.book,
                        palette = readerPalette,
                        onProgressCommit = { frac -> appState.commitProgress(current.book.id, 0, frac) },
                        onSessionEnd = { sec -> appState.endReadingSession(current.book.id, sec) },
                        onBack = appState::backToShell,
                    )
                }
            }
            overlayContent()
        }
    }
}
