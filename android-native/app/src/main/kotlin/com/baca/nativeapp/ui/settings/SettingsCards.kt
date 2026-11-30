package com.baca.nativeapp.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    ElevatedCard(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private data class ThemeOption(val id: String, val label: String, val swatch: Color)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSection(
    selectedTheme: String,
    dynamicColorEnabled: Boolean,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectTheme: (String) -> Unit,
) {
    SettingsCard(title = "Tema Aplikasi & Pembaca") {
        val themes = remember {
            listOf(
                ThemeOption("warm", "Warm", Color(0xFFF2E8D8)),
                ThemeOption("light", "Light", Color(0xFFFFFFFF)),
                ThemeOption("slate", "Slate", Color(0xFF182338)),
                ThemeOption("amoled", "OLED", Color(0xFF000000)),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            themes.forEachIndexed { idx, opt ->
                val shapes = when (idx) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    themes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                ToggleButton(
                    checked = selectedTheme.equals(opt.id, ignoreCase = true),
                    onCheckedChange = { onSelectTheme(opt.id) },
                    shapes = shapes,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(opt.swatch)
                                .border(0.8.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                        Text(opt.label, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Material You Dynamic Color", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text("Serasikan aksen dengan wallpaper sistem (Android 12+)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = dynamicColorEnabled, onCheckedChange = onToggleDynamicColor)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GeminiSection(
    apiKey: String,
    model: String,
    onApiKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    SettingsCard(title = "Gemini AI Assistant") {
        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            label = { Text("Gemini API Key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { m ->
                ToggleButton(checked = model == m, onCheckedChange = { onModelChange(m) }) { Text(m, fontSize = 12.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onSave, shape = CircleShape) { Text("Simpan Pengaturan AI", fontSize = 13.sp) }
    }
}

@Composable
fun BackupSection(onExportBackup: () -> Unit, onImportBackup: () -> Unit) {
    SettingsCard(title = "Library Backup (JSON)") {
        Text(
            "Export or restore your library metadata, reading progress, and bookmarks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onExportBackup, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Export JSON", fontSize = 13.sp) }
            OutlinedButton(onClick = onImportBackup, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Restore JSON", fontSize = 13.sp) }
        }
    }
}
