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
import uniffi.baca_core.NativeBook

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShelfScreen(
    books: List<NativeBook>,
    openingBookId: String?,
    importingBook: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onImportClick: () -> Unit,
    onOpenBook: (NativeBook) -> Unit,
    onDeleteBook: (NativeBook) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<NativeBook?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }

    val heroBook = remember(books) {
        books.filter { it.lastReadAt > 0L }.maxByOrNull { it.lastReadAt } ?: books.firstOrNull()
    }
    val filteredBooks = remember(books, searchQuery, showAll) {
        val base = if (searchQuery.isBlank()) books else books.filter {
            it.title.contains(searchQuery, ignoreCase = true) || it.author.contains(searchQuery, ignoreCase = true)
        }
        if (showAll || searchQuery.isNotBlank()) base else base.take(9)
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (books.isEmpty()) {
            EmptyShelfState(importing = importingBook, onImportClick = onImportClick)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ShelfTopHeader(
                        showSearch = showSearch,
                        searchQuery = searchQuery,
                        importingBook = importingBook,
                        onToggleSearch = { showSearch = !showSearch; if (!showSearch) searchQuery = "" },
                        onSearchQueryChange = { searchQuery = it },
                        onImportClick = onImportClick,
                    )
                }

                if (heroBook != null && searchQuery.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        HeroBookCard(
                            book = heroBook,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenBook(heroBook) },
                            onDeleteClick = { pendingDelete = heroBook },
                        )
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "Recent" else "Search Results",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (books.size > 9 && searchQuery.isBlank()) {
                            Text(
                                text = if (showAll) "Show less" else "View all",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showAll = !showAll }.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                items(filteredBooks, key = { it.id }) { book ->
                    BookGridCard(
                        book = book,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = { onOpenBook(book) },
                        onDeleteClick = { pendingDelete = book },
                    )
                }
            }
        }

        if (openingBookId != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) { ContainedLoadingIndicator() }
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
