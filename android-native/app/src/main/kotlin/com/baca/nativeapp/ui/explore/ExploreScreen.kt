package com.baca.nativeapp.ui.explore

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.data.DownloadManager
import com.baca.nativeapp.data.ExploreRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ExploreScreen(
    repo: ExploreRepository,
    libraryBooks: List<NativeBook>,
    downloadManager: DownloadManager,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenDetail: (NativeSearchBook) -> Unit,
    onOpenSaved: (NativeBook) -> Unit,
    onWarn: (String) -> Unit,
) {
    val categories = remember { listOf("Classic", "Philosophy", "Science", "History", "Fiction") }
    val listState = rememberLazyListState()

    val savedByTitle = remember(libraryBooks) {
        libraryBooks.associateBy { it.title.trim().lowercase() }
    }
    val displayedResults = remember(repo.results, savedByTitle, repo.isRecommendationMode) {
        if (!repo.isRecommendationMode) repo.results
        else repo.results.filter { it.title.trim().lowercase() !in savedByTitle }.ifEmpty { repo.results }
    }

    LaunchedEffect(listState, repo) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3 && repo.hasMore
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { repo.loadNextPage(onWarn) }
    }

    PullToRefreshBox(
        isRefreshing = repo.isRefreshing,
        onRefresh = { repo.refresh(onWarn) },
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", contentType = "header") { ExploreHeader(repo = repo, categories = categories) }
            val loadError = repo.errorMsg

            when {
                repo.isLoading && repo.results.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                }
                loadError != null && repo.results.isEmpty() -> item(key = "error") { ExploreErrorCard(message = loadError, onRetry = repo::retry) }
                repo.results.isEmpty() && !repo.isLoading -> item(key = "empty") {
                    val emptyTarget = repo.effectiveTerm.ifBlank { "rekomendasi ini" }
                    Text(
                        text = "Tidak ada buku ditemukan untuk \"$emptyTarget\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                else -> {
                    items(displayedResults, key = { it.identifier }, contentType = { "explore_book" }) { item ->
                        val saved = savedByTitle[item.title.trim().lowercase()]
                        ExploreBookRow(
                            item = item,
                            savedBook = saved,
                            downloading = downloadManager.isDownloadingAnyFormat(item.identifier),
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenDetail(item) },
                            onOpenSaved = { if (saved != null) onOpenSaved(saved) },
                        )
                    }
                    if (repo.isLoadingMore) {
                        item(key = "loadingMore") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(modifier = Modifier.size(32.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreHeader(repo: ExploreRepository, categories: List<String>) {
    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Text("Jelajah", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
        Text("Koleksi gratis Archive.org & Project Gutenberg", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = repo.query,
            onValueChange = repo::onQueryChanged,
            placeholder = { Text("Cari judul atau penulis...", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = { if (repo.query.isNotEmpty()) IconButton(onClick = { repo.onQueryChanged("") }) { Icon(Icons.Rounded.Close, "Hapus") } },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = repo.query.isBlank() && repo.activeCategory == cat,
                    onClick = { repo.selectCategory(cat) },
                    label = { Text(cat) },
                    shape = CircleShape,
                )
            }
        }
        if (repo.isRecommendationMode) {
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(repo.recommendationContext.reasonLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ExploreErrorCard(message: String, onRetry: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Coba Lagi")
            }
        }
    }
}
