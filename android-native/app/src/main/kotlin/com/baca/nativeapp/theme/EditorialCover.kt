package com.baca.nativeapp.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EditorialBookCover(title: String, author: String) {
    val spineBg = remember(title) {
        val hues = listOf(
            Color(0xFFE7DFD1),
            Color(0xFF1F2937),
            Color(0xFF3E4C3D),
            Color(0xFF4A3728),
            Color(0xFF2B3A4A),
        )
        hues[(title.hashCode().ushr(1)) % hues.size]
    }
    val fg = if (spineBg == Color(0xFFE7DFD1)) Color(0xFF1C1917) else Color(0xFFF7F3EC)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(spineBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Serif,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = author,
            fontSize = 9.sp,
            color = fg.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
