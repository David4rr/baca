package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uniffi.baca_core.NativeEpubBook

private data class SearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val snippet: String,
)

@Composable
fun InBookSearchBar(
    query: String,
    epub: NativeEpubBook,
    palette: BacaPalette,
    onQueryChange: (String) -> Unit,
    onJumpChapter: (Int) -> Unit,
    onClose: () -> Unit,
) {
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }

    LaunchedEffect(query, epub) {
        val q = query.trim()
        if (q.length < 2) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(200)
        hits = withContext(Dispatchers.Default) {
            buildList {
                epub.chapters.forEachIndexed { idx, ch ->
                    for (b in ch.blocks) {
                        val txt = blockText(b)
                        if (txt.contains(q, ignoreCase = true)) {
                            add(SearchHit(idx, ch.title, txt.take(110)))
                            if (size >= 50) return@buildList
                        }
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search in book...", fontSize = 13.sp) },
            trailingIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hits.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(0.5.dp, palette.border, RoundedCornerShape(12.dp)),
            ) {
                items(hits) { hit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onJumpChapter(hit.chapterIndex) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(hit.chapterTitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                        Text(hit.snippet, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
