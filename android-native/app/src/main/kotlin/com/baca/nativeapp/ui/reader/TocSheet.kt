package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.NativeBookmark
import uniffi.baca_core.NativeEpubBook

@Composable
fun TocAndBookmarksSheet(
    epub: NativeEpubBook,
    currentChapter: Int,
    bookmarks: List<NativeBookmark>,
    palette: BacaPalette,
    onSelectChapter: (Int) -> Unit,
    onDeleteBookmark: (String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth().clip(CircleShape).background(palette.surfaceMuted).padding(4.dp)) {
            listOf("Chapters (${epub.chapters.size})", "Bookmarks (${bookmarks.size})").forEachIndexed { idx, label ->
                val active = tab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) palette.surface else Color.Transparent)
                        .clickable { tab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, color = palette.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
            if (tab == 0) {
                itemsIndexed(epub.chapters) { idx, ch ->
                    Text(
                        "${idx + 1}. ${ch.title}",
                        fontWeight = if (idx == currentChapter) FontWeight.Bold else FontWeight.Normal,
                        color = if (idx == currentChapter) palette.accent else palette.textPrimary,
                        modifier = Modifier.fillMaxWidth().clickable { onSelectChapter(idx) }.padding(vertical = 12.dp),
                    )
                }
            } else if (bookmarks.isEmpty()) {
                item {
                    Text("Belum ada markah untuk buku ini.", color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                }
            } else {
                itemsIndexed(bookmarks) { _, bm ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onSelectChapter(bm.chapterIndex.toInt()) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.chapterTitle, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                            if (bm.textSnippet.isNotBlank()) {
                                Text(bm.textSnippet, fontSize = 12.sp, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus markah", tint = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
