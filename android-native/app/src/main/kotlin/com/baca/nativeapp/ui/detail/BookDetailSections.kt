package com.baca.nativeapp.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.data.ActiveDownload
import com.baca.nativeapp.data.hasStartedReading
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeSearchBook
import kotlin.math.roundToInt

@Composable
fun BookDetailActions(
    savedBook: NativeBook?,
    searchBook: NativeSearchBook?,
    epubDl: ActiveDownload?,
    pdfDl: ActiveDownload?,
    onReadSaved: (NativeBook) -> Unit,
    onDeletePrompt: () -> Unit,
    onDownload: (String) -> Unit,
) {
    val activeDl = epubDl ?: pdfDl
    val canEpub = searchBook != null && (searchBook.hasEpub || searchBook.epubUrl != null)
    val canPdf = searchBook != null && (searchBook.hasPdf || searchBook.pdfUrl != null)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        when {
            savedBook != null -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { onReadSaved(savedBook) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(54.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (savedBook.hasStartedReading()) "Lanjutkan Membaca" else "Baca Sekarang",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                FilledTonalIconButton(
                    onClick = onDeletePrompt,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.size(54.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Buku")
                }
            }

            activeDl != null -> {
                val pct = (activeDl.progress * 100f).roundToInt().coerceIn(0, 100)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Mengunduh ${activeDl.format.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text("$pct%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        LinearProgressIndicator(
                            progress = { activeDl.progress.coerceIn(0.02f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                        )
                        Text(
                            text = "Unduhan berjalan di latar belakang — aman berpindah halaman",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            !canEpub && !canPdf -> Text(
                text = "Berkas EPUB/PDF tidak tersedia pada arsip ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )

            else -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canEpub) {
                    Button(
                        enabled = epubDl == null,
                        onClick = { onDownload("epub") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unduh EPUB", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (canPdf) {
                    FilledTonalButton(
                        enabled = pdfDl == null,
                        onClick = { onDownload("pdf") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unduh PDF", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun BookDetailMetadataCard(
    savedBook: NativeBook?,
    searchBook: NativeSearchBook?,
) {
    val sourceName = when {
        searchBook?.identifier?.startsWith("gutenberg:") == true -> "Project Gutenberg"
        searchBook != null -> "Internet Archive"
        else -> "Perpustakaan Lokal"
    }
    val formats = buildList {
        if (savedBook != null) add(savedBook.format.uppercase())
        if (searchBook?.hasEpub == true || searchBook?.epubUrl != null) add("EPUB")
        if (searchBook?.hasPdf == true || searchBook?.pdfUrl != null) add("PDF")
    }.distinct().joinToString(" • ").ifBlank { "-" }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Detail Arsip", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            DetailMetaRow("Sumber", sourceName)
            DetailMetaRow("Format", formats)
            if (savedBook != null && savedBook.totalChapters > 0u) {
                DetailMetaRow("Struktur", "${savedBook.totalChapters} bab")
            }
            if (searchBook != null && !searchBook.identifier.startsWith("gutenberg:")) {
                DetailMetaRow("ID Arsip", searchBook.identifier)
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}
