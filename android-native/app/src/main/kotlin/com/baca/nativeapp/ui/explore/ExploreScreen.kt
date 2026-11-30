package com.baca.nativeapp.ui.explore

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.data.DownloadManager
import com.baca.nativeapp.data.ExploreRepository
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreScreen(
    repo: ExploreRepository,
    libraryBooks: List<NativeBook>,
    downloadManager: DownloadManager,
    onDownload: (NativeSearchBook, String) -> Unit,
    onOpenDownloaded: (NativeBook) -> Unit,
    onWarn: (String) -> Unit,
) {
    var selectedBook by remember { mutableStateOf<NativeSearchBook?>(null) }
    val categories = remember { listOf("Classic", "Philosophy", "Science", "History", "Fiction") }
    val listState = rememberLazyListState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, repo.hasMore, repo.results.size) {
        if (shouldLoadMore && repo.hasMore) repo.loadNextPage(onWarn)
    }

    PullToRefreshBox(
        isRefreshing = repo.isRefreshing,
        onRefresh = { repo.refresh(onWarn) },
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { ExploreHeader(repo = repo, categories = categories) }
            val loadError = repo.errorMsg

            when {
                repo.isLoading && repo.results.isEmpty() -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                }
                loadError != null && repo.results.isEmpty() -> item {
                    ExploreErrorCard(message = loadError, onRetry = repo::retry)
                }
                repo.results.isEmpty() && !repo.isLoading -> item {
                    Text(
                        text = "Tidak ada buku ditemukan untuk \"${repo.effectiveTerm}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                else -> {
                    items(repo.results, key = { it.identifier }) { item ->
                        val saved = remember(libraryBooks, item.identifier, item.title) { ExploreRepository.findSavedMatch(libraryBooks, item) }
                        ExploreBookRow(
                            item = item,
                            savedBook = saved,
                            downloading = downloadManager.isDownloadingAnyFormat(item.identifier),
                            onClick = { selectedBook = item },
                            onOpenSaved = { if (saved != null) onOpenDownloaded(saved) },
                        )
                    }
                    if (repo.isLoadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                LoadingIndicator(modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    selectedBook?.let { target ->
        val saved = remember(libraryBooks, target.identifier, target.title) { ExploreRepository.findSavedMatch(libraryBooks, target) }
        ExploreBookSheet(
            target = target,
            savedBook = saved,
            downloadManager = downloadManager,
            onDownload = { fmt -> onDownload(target, fmt) },
            onOpenSaved = onOpenDownloaded,
            onDismiss = { selectedBook = null },
        )
    }
}

@Composable
private fun ExploreHeader(repo: ExploreRepository, categories: List<String>) {
    Column {
        Text("Explore", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
        Text("Free classics from Archive.org & Gutenberg", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = repo.query,
            onValueChange = repo::onQueryChanged,
            placeholder = { Text("Search title or author...", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (repo.query.isNotEmpty()) IconButton(onClick = { repo.onQueryChanged("") }) { Icon(Icons.Rounded.Close, "Hapus") }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = repo.activeCategory == cat && repo.query.isBlank(),
                    onClick = { repo.selectCategory(cat) },
                    label = { Text(cat) },
                    shape = CircleShape,
                )
            }
        }
    }
}

@Composable
private fun ExploreErrorCard(message: String, onRetry: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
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
