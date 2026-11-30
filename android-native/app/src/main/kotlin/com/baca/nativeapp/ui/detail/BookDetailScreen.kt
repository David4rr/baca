package com.baca.nativeapp.ui.detail

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baca.nativeapp.data.DownloadManager
import com.baca.nativeapp.data.ExploreRepository
import com.baca.nativeapp.data.formatBookProgressLabel
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BookDetailScreen(
    searchBook: NativeSearchBook?,
    initialSavedBook: NativeBook?,
    sharedKeyPrefix: String,
    libraryBooks: List<NativeBook>,
    openingBookId: String?,
    downloadManager: DownloadManager,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onReadBook: (NativeBook) -> Unit,
    onDownloadBook: (NativeSearchBook, String) -> Unit,
    onDeleteBook: (NativeBook) -> Unit,
    onBack: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }

    val liveSaved = remember(libraryBooks, searchBook, initialSavedBook) {
        initialSavedBook?.let { s -> libraryBooks.find { it.id == s.id } }
            ?: searchBook?.let { ExploreRepository.findSavedMatch(libraryBooks, it) }
    }

    val title = liveSaved?.title ?: searchBook?.title ?: "Detail Buku"
    val author = liveSaved?.author ?: searchBook?.creator ?: "Penulis Tidak Diketahui"
    val sharedId = liveSaved?.id ?: searchBook?.identifier ?: "detail"
    val epubDl = searchBook?.let { downloadManager.progressFor(it.identifier, "epub") }
    val pdfDl = searchBook?.let { downloadManager.progressFor(it.identifier, "pdf") }
    val statusBadge = liveSaved?.let { formatBookProgressLabel(it) ?: "Belum dibaca" }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                BookDetailHeader(
                    title = title,
                    author = author,
                    coverDataUri = liveSaved?.coverImage,
                    remoteCoverUrl = searchBook?.coverUrl,
                    sharedId = sharedId,
                    sharedKeyPrefix = sharedKeyPrefix,
                    statusBadge = statusBadge,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onBack = onBack,
                )
            }

            item {
                BookDetailActions(
                    savedBook = liveSaved,
                    searchBook = searchBook,
                    epubDl = epubDl,
                    pdfDl = pdfDl,
                    onReadSaved = onReadBook,
                    onDeletePrompt = { confirmDelete = true },
                    onDownload = { fmt -> if (searchBook != null) onDownloadBook(searchBook, fmt) },
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tentang Buku", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = searchBook?.description?.takeIf { it.isNotBlank() }
                                ?: if (liveSaved != null) "Tersimpan di perpustakaan lokal. Ketuk \"Baca Sekarang\" untuk mulai membaca."
                                else "Deskripsi tidak tersedia di arsip sumber.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { BookDetailMetadataCard(savedBook = liveSaved, searchBook = searchBook) }
        }

        if (openingBookId != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) { ContainedLoadingIndicator() }
        }
    }

    if (confirmDelete && liveSaved != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus Buku", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Hapus \"${liveSaved.title}\" dari perpustakaan?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleteBook(liveSaved)
                    if (searchBook == null) onBack()
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
    }
}
