package com.baca.nativeapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baca.nativeapp.data.BacaAppState
import com.baca.nativeapp.data.MainTab
import com.baca.nativeapp.data.NativeRoute
import com.baca.nativeapp.theme.BacaExpressiveTheme
import com.baca.nativeapp.ui.BacaNavHost
import com.baca.nativeapp.ui.components.ActiveDownloadBanner
import com.baca.nativeapp.ui.components.BacaFloatingToolbar
import com.baca.nativeapp.ui.components.DynamicPillToast
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BacaRootApp(activity = this) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BacaRootApp(activity: ComponentActivity) {
    val scope = rememberCoroutineScope()
    val appState = remember { BacaAppState(activity.applicationContext, scope, BuildConfig.VERSION_NAME) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) { appState.initialize() }
    LaunchedEffect(appState.toastMsg) {
        if (appState.toastMsg != null) {
            delay(2600)
            appState.clearToast()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) appState.importFromUri(uri)
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) appState.exportBackupToUri(uri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) appState.importBackupFromUri(uri)
    }

    BacaExpressiveTheme(
        themeMode = appState.settings?.theme ?: "warm",
        useDynamicColor = appState.dynamicColorEnabled,
    ) {
        if (appState.initError != null) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                Text(appState.initError!!, color = MaterialTheme.colorScheme.onBackground)
            }
            return@BacaExpressiveTheme
        }
        if (!appState.isReady) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            return@BacaExpressiveTheme
        }

        BackHandler {
            when (appState.route) {
                is NativeRoute.EpubReader, is NativeRoute.PdfReader, is NativeRoute.BookDetail -> appState.backToShell()
                NativeRoute.Shell -> {
                    if (appState.activeTab != MainTab.Shelf) {
                        appState.selectTab(MainTab.Shelf)
                    } else {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs < 2000L) activity.finish()
                        else {
                            lastBackPressMs = now
                            appState.showToast("Tekan sekali lagi untuk keluar")
                        }
                    }
                }
            }
        }

        BacaNavHost(
            appState = appState,
            onImportClick = { importLauncher.launch(arrayOf("application/epub+zip", "application/pdf")) },
            onExportBackup = { exportBackupLauncher.launch("baca-backup.json") },
            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json")) },
            onOpenUrl = { url ->
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onFailure { err -> appState.showToast(err.message ?: "Tidak ada aplikasi untuk membuka tautan") }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = appState.route == NativeRoute.Shell,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActiveDownloadBanner(activeDownloads = appState.downloadManager.activeDownloads)
                        BacaFloatingToolbar(
                            activeTab = appState.activeTab,
                            hasUpdateBadge = appState.availableUpdate != null,
                            onSelect = appState::selectTab,
                        )
                    }
                }
                DynamicPillToast(
                    message = appState.toastMsg,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
                )
            }
        }
    }
}
