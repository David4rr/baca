package com.baca.nativeapp.ui.explore

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.data.DownloadManager
import com.baca.nativeapp.theme.BookCoverArt
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreBookSheet(
    target: NativeSearchBook,
    savedBook: NativeBook?,
    downloadManager: DownloadManager,
    onDownload: (String) -> Unit,
    onOpenSaved: (NativeBook) -> Unit,
    onDismiss: () -> Unit,
) {
    val epubDl = downloadManager.progressFor(target.identifier, "epub")
    val pdfDl = downloadManager.progressFor(target.identifier, "pdf")
    val activeDl = epubDl ?: pdfDl
    val canEpub = target.hasEpub || target.epubUrl != null
    val canPdf = target.hasPdf || target.pdfUrl != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .animateContentSize(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BookCoverArt(
                    coverDataUri = null,
                    remoteCoverUrl = target.coverUrl,
                    title = target.title,
                    author = target.creator,
                    modifier = Modifier.width(88.dp).aspectRatio(2f / 3f),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.title,
                        fontFamily = FontFamily.Serif,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = target.creator,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (target.description.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = target.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            activeDl?.let { dl ->
                val pct = (dl.progress * 100f).roundToInt().coerceIn(0, 100)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Mengunduh ${dl.format.uppercase()} ($pct%) — aman ditutup",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { dl.progress.coerceIn(0.02f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                )
            }

            Spacer(Modifier.height(18.dp))

            when {
                savedBook != null -> Button(
                    onClick = { onDismiss(); onOpenSaved(savedBook) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Baca Sekarang")
                }

                !canEpub && !canPdf -> Text(
                    text = "Format EPUB/PDF tidak tersedia untuk buku ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )

                else -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canEpub) {
                        Button(
                            enabled = epubDl == null,
                            onClick = { onDownload("epub") },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (epubDl != null) "Mengunduh..." else "Unduh EPUB", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (canPdf) {
                        FilledTonalButton(
                            enabled = pdfDl == null,
                            onClick = { onDownload("pdf") },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (pdfDl != null) "Mengunduh..." else "Unduh PDF", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
