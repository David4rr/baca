package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.ReaderBlock

fun blockText(block: ReaderBlock): String = when (block) {
    is ReaderBlock.Heading -> block.text
    is ReaderBlock.Paragraph -> block.text
    is ReaderBlock.Blockquote -> block.text
    ReaderBlock.Divider -> "—"
}

@Composable
fun ChapterHeaderBlock(
    chapterIndex: Int,
    title: String,
    palette: BacaPalette,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
    ) {
        Text(
            text = "CHAPTER ${chapterIndex + 1}",
            fontSize = 11.sp,
            letterSpacing = 1.6.sp,
            color = palette.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            fontFamily = FontFamily.Serif,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.width(32.dp).height(1.dp).background(palette.border))
    }
}

@Composable
fun RenderBlock(
    block: ReaderBlock,
    textStyle: TextStyle,
    palette: BacaPalette,
    highlightQuery: String = "",
) {
    val q = highlightQuery.trim()
    val rawText = blockText(block)
    val annotated = remember(rawText, q, palette.accent) {
        buildAnnotatedString {
            append(rawText)
            if (q.length >= 2) {
                var start = 0
                while (true) {
                    val idx = rawText.indexOf(q, startIndex = start, ignoreCase = true)
                    if (idx < 0) break
                    addStyle(
                        SpanStyle(
                            background = palette.accent.copy(alpha = 0.28f),
                            fontWeight = FontWeight.SemiBold,
                        ),
                        idx,
                        idx + q.length,
                    )
                    start = idx + q.length
                }
            }
        }
    }

    when (block) {
        is ReaderBlock.Heading -> Text(
            text = annotated,
            style = textStyle.copy(
                fontSize = (textStyle.fontSize.value + 6f).sp,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(top = 8.dp),
        )
        is ReaderBlock.Paragraph -> Text(text = annotated, style = textStyle)
        is ReaderBlock.Blockquote -> Text(
            text = annotated,
            style = textStyle.copy(fontStyle = FontStyle.Italic, color = palette.textSecondary),
            modifier = Modifier
                .padding(start = 12.dp)
                .border(2.dp, palette.accent, RoundedCornerShape(2.dp))
                .padding(start = 12.dp),
        )
        ReaderBlock.Divider -> HorizontalDivider(
            color = palette.border,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}
