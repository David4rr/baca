package com.baca.nativeapp.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.theme.BacaPalette
import uniffi.baca_core.NativeSettings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TypographySheet(
    settings: NativeSettings,
    palette: BacaPalette,
    onUpdate: (NativeSettings) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Typography", fontFamily = FontFamily.Serif, fontSize = 20.sp, color = palette.textPrimary)

        val fonts = remember { listOf("serif" to "Serif", "sans" to "Sans", "mono" to "Mono") }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            fonts.forEachIndexed { idx, (id, label) ->
                val shapes = when (idx) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    fonts.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                ToggleButton(
                    checked = settings.fontFamily == id,
                    onCheckedChange = { onUpdate(settings.copy(fontFamily = id)) },
                    shapes = shapes,
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) { Text(label, fontSize = 13.sp) }
            }
        }

        StepperRow(
            label = "Font Size (${settings.fontSize}sp)",
            palette = palette,
            onDec = { onUpdate(settings.copy(fontSize = (settings.fontSize.toInt() - 1).coerceAtLeast(13).toUInt())) },
            onInc = { onUpdate(settings.copy(fontSize = (settings.fontSize.toInt() + 1).coerceAtMost(30).toUInt())) },
            decLabel = "A-",
            incLabel = "A+",
        )
        StepperRow(
            label = "Line Spacing (${String.format("%.1f", settings.lineHeight)})",
            palette = palette,
            onDec = { onUpdate(settings.copy(lineHeight = (settings.lineHeight - 0.1f).coerceAtLeast(1.2f))) },
            onInc = { onUpdate(settings.copy(lineHeight = (settings.lineHeight + 0.1f).coerceAtMost(2.2f))) },
        )
        StepperRow(
            label = "Margins (${settings.marginHorizontal}dp)",
            palette = palette,
            onDec = { onUpdate(settings.copy(marginHorizontal = (settings.marginHorizontal.toInt() - 4).coerceAtLeast(12).toUInt())) },
            onInc = { onUpdate(settings.copy(marginHorizontal = (settings.marginHorizontal.toInt() + 4).coerceAtMost(48).toUInt())) },
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StepperRow(
    label: String,
    palette: BacaPalette,
    onDec: () -> Unit,
    onInc: () -> Unit,
    decLabel: String = "-",
    incLabel: String = "+",
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = palette.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDec, shape = CircleShape) { Text(decLabel, color = palette.textPrimary) }
            OutlinedButton(onClick = onInc, shape = CircleShape) { Text(incLabel, color = palette.textPrimary) }
        }
    }
}
