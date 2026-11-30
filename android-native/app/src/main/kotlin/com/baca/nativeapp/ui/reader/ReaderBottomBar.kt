package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import kotlin.math.roundToInt

@Composable
fun ReaderBottomBar(
    currentChapter: Int,
    totalChapters: Int,
    overallFraction: Float,
    palette: BacaPalette,
    onOpenAi: () -> Unit,
    onScrubChapter: (Int) -> Unit,
    onScrubFinish: (Int) -> Unit,
    onChangeTheme: (String) -> Unit,
) {
    val maxChapter = (totalChapters - 1).coerceAtLeast(1)
    val pct = (overallFraction * 100f).roundToInt().coerceIn(0, 100)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = 0.94f))
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                onClick = onOpenAi,
                shape = CircleShape,
                color = palette.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.border(0.5.dp, palette.border, CircleShape),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, "AI Assistant", tint = palette.accent, modifier = Modifier.size(15.dp))
                    Text("AI Explain", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Slider(
            value = currentChapter.toFloat(),
            onValueChange = { onScrubChapter(it.roundToInt().coerceIn(0, totalChapters - 1)) },
            onValueChangeFinished = { onScrubFinish(currentChapter) },
            valueRange = 0f..maxChapter.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = palette.textPrimary,
                activeTrackColor = palette.textPrimary,
                inactiveTrackColor = palette.border,
            ),
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (pct >= 100) "Finished ($pct%)" else "$pct%", fontSize = 11.sp, color = palette.textSecondary)
            Text("Chapter ${currentChapter + 1} of $totalChapters", fontSize = 11.sp, color = palette.textSecondary)
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.clip(CircleShape).background(palette.surfaceMuted).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThemeIconPill("light", Icons.Rounded.WbSunny, palette) { onChangeTheme("light") }
            ThemeIconPill("warm", Icons.Rounded.DragHandle, palette) { onChangeTheme("warm") }
            ThemeIconPill("amoled", Icons.Rounded.DarkMode, palette) { onChangeTheme("amoled") }
        }
    }
}

@Composable
private fun ThemeIconPill(
    id: String,
    icon: ImageVector,
    palette: BacaPalette,
    onClick: () -> Unit,
) {
    val active = palette.id == id || (id == "amoled" && palette.id == "slate")
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) palette.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = id, tint = if (active) palette.textPrimary else palette.textSecondary, modifier = Modifier.size(18.dp))
    }
}
