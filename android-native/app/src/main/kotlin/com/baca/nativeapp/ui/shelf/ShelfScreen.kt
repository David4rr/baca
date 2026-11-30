package com.baca.nativeapp.ui.shelf

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.baca.nativeapp.data.DownloadManager
import com.baca.nativeapp.data.ExploreRepository
import com.baca.nativeapp.data.selectHeroReadingBook
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShelfScreen(
    books: List<NativeBook>,
    openingBookId: String?,
    importingBook: Boolean,
    exploreRepo: ExploreRepository,
    downloadManager: DownloadManager,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onImportClick: () -> Unit,
    onOpenBook: (NativeBook) -> Unit,
    onOpenBookDetail: (NativeBook) -> Unit,
    onOpenSuggestionDetail: (NativeSearchBook) -> Unit,
    onDeleteBook: (NativeBook) -> Unit,
    onExploreClick: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<NativeBook?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }

    val heroBook = remember(books) { selectHeroReadingBook(books) }
    val filteredBooks = remember(books, heroBook, searchQuery, showAll) {
        val base = if (searchQuery.isBlank()) {
            books.filter { it.id != heroBook?.id }
        } else {
            books.filter { it.title.contains(searchQuery, ignoreCase = true) || it.author.contains(searchQuery, ignoreCase = true) }
        }
        if (showAll || searchQuery.isNotBlank()) base else base.take(9)
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShelfTopHeader(
                    bookCount = books.size,
                    showSearch = showSearch,
                    searchQuery = searchQuery,
                    importingBook = importingBook,
                    onToggleSearch = { showSearch = !showSearch; if (!showSearch) searchQuery = "" },
                    onSearchQueryChange = { searchQuery = it },
                    onImportClick = onImportClick,
                )
            }

            if (books.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { EmptyShelfState(importing = importingBook, onImportClick = onImportClick) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SmartSuggestionsSection(
                        recommendation = exploreRepo.recommendationContext, suggestions = exploreRepo.dashboardSuggestions,
                        isLoading = exploreRepo.recommendationsLoading, errorMsg = exploreRepo.recommendationsError,
                        downloadManager = downloadManager, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope,
                        onSelectSuggestion = onOpenSuggestionDetail, onRetry = exploreRepo::retryRecommendations, onSeeAllExplore = onExploreClick,
                    )
                }
            } else {
                if (heroBook != null && searchQuery.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        HeroBookCard(
                            book = heroBook, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenBook(heroBook) }, onOpenDetail = { onOpenBookDetail(heroBook) }, onDeleteClick = { pendingDelete = heroBook },
                        )
                    }
                }

                if (searchQuery.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SmartSuggestionsSection(
                            recommendation = exploreRepo.recommendationContext, suggestions = exploreRepo.dashboardSuggestions,
                            isLoading = exploreRepo.recommendationsLoading, errorMsg = exploreRepo.recommendationsError,
                            downloadManager = downloadManager, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope,
                            onSelectSuggestion = onOpenSuggestionDetail, onRetry = exploreRepo::retryRecommendations, onSeeAllExplore = onExploreClick,
                        )
                    }
                }

                if (filteredBooks.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "Hasil Pencarian"
                                    heroBook == null -> "Siap Dibaca"
                                    else -> "Koleksi Lainnya"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (books.size > 9 && searchQuery.isBlank()) {
                                Text(
                                    text = if (showAll) "Lebih sedikit" else "Lihat semua",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showAll = !showAll }.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    items(filteredBooks, key = { it.id }) { book ->
                        BookGridCard(
                            book = book, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenBook(book) }, onOpenDetail = { onOpenBookDetail(book) }, onDeleteClick = { pendingDelete = book },
                        )
                    }
                }
            }
        }

        if (openingBookId != null) {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Buku", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Hapus \"${target.title}\" dari perpustakaan?") },
            confirmButton = { TextButton(onClick = { pendingDelete = null; onDeleteBook(target) }) { Text("Hapus", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } },
        )
    }
}
