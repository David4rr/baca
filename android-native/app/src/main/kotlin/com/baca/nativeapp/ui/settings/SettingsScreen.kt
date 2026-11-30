package com.baca.nativeapp.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uniffi.baca_core.NativeReleaseInfo
import uniffi.baca_core.NativeSettings

@Composable
fun SettingsScreen(
    settings: NativeSettings,
    appVersion: String,
    dynamicColorEnabled: Boolean,
    availableUpdate: NativeReleaseInfo?,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSaveSettings: (NativeSettings, Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onCheckUpdate: suspend () -> Result<NativeReleaseInfo?>,
    onOpenUrl: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var apiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey ?: "") }
    var model by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel ?: "gemini-2.5-flash") }
    var checkingUpdate by remember { mutableStateOf(false) }
    var manualStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Column {
                Text("Setelan", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
                Text("Tema aplikasi & pembaca, Gemini AI, cadangan & pembaruan", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            AppearanceSection(
                selectedTheme = settings.theme,
                dynamicColorEnabled = dynamicColorEnabled,
                onToggleDynamicColor = onToggleDynamicColor,
                onSelectTheme = { id -> onSaveSettings(settings.copy(theme = id), false) },
            )
        }
        item {
            GeminiSection(
                apiKey = apiKey,
                model = model,
                onApiKeyChange = { apiKey = it },
                onModelChange = { model = it },
                onSave = {
                    onSaveSettings(settings.copy(geminiApiKey = apiKey.trim().ifEmpty { null }, geminiModel = model), true)
                },
            )
        }
        item { BackupSection(onExportBackup = onExportBackup, onImportBackup = onImportBackup) }
        item {
            UpdatesSection(
                appVersion = appVersion,
                checkingUpdate = checkingUpdate,
                manualStatus = manualStatus,
                availableUpdate = availableUpdate,
                onCheck = {
                    checkingUpdate = true
                    manualStatus = null
                    scope.launch {
                        onCheckUpdate()
                            .onSuccess { rel -> manualStatus = if (rel != null) "Tersedia versi ${rel.tagName}" else "Sudah versi terbaru" }
                            .onFailure { manualStatus = it.message ?: "Gagal memeriksa pembaruan" }
                        checkingUpdate = false
                    }
                },
                onOpenUrl = onOpenUrl,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdatesSection(
    appVersion: String,
    checkingUpdate: Boolean,
    manualStatus: String?,
    availableUpdate: NativeReleaseInfo?,
    onCheck: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    SettingsCard(title = "App Version & Updates") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Baca Native v$appVersion", fontWeight = FontWeight.SemiBold)
                (manualStatus ?: availableUpdate?.let { "Tersedia ${it.tagName}" })?.let {
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            FilledTonalButton(enabled = !checkingUpdate, onClick = onCheck, shape = CircleShape) {
                if (checkingUpdate) LoadingIndicator(modifier = Modifier.size(18.dp)) else Text("Cek Update", fontSize = 12.sp)
            }
        }
        availableUpdate?.let { rel ->
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(rel.name, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (rel.body.isNotBlank()) Text(rel.body.take(220), fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onOpenUrl(rel.apkUrl ?: rel.htmlUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        shape = CircleShape,
                    ) { Text("Unduh ${rel.tagName}", fontSize = 13.sp) }
                }
            }
        }
    }
}
