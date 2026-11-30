package com.baca.nativeapp.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.NativeEpubBook

@Composable
fun ReaderTopBar(
    epub: NativeEpubBook,
    palette: BacaPalette,
    isBookmarked: Boolean,
    isPaged: Boolean,
    showSearch: Boolean,
    searchQuery: String,
    onBack: () -> Unit,
    onOpenTypography: () -> Unit,
    onOpenToc: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleSearch: () -> Unit,
    onTogglePaged: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onJumpChapter: (Int) -> Unit,
    onCloseSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = 0.94f))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = palette.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.size(40.dp).border(0.5.dp, palette.border, CircleShape),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Kembali", tint = palette.textPrimary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenTypography) {
                    Text("Aa", fontFamily = FontFamily.Serif, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                }
                IconButton(onClick = onOpenToc) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Daftar isi", tint = palette.textPrimary)
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Markah",
                        tint = if (isBookmarked) palette.accent else palette.textPrimary,
                    )
                }
                IconButton(onClick = onToggleSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Cari dalam buku", tint = if (showSearch) palette.accent else palette.textPrimary)
                }
                IconButton(onClick = onTogglePaged) {
                    Icon(
                        if (isPaged) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.SwapVert,
                        contentDescription = "Mode baca",
                        tint = if (isPaged) palette.accent else palette.textPrimary,
                    )
                }
            }
        }

        AnimatedVisibility(visible = showSearch) {
            InBookSearchBar(
                query = searchQuery,
                epub = epub,
                palette = palette,
                onQueryChange = onSearchQueryChange,
                onJumpChapter = onJumpChapter,
                onClose = onCloseSearch,
            )
        }
    }
}
