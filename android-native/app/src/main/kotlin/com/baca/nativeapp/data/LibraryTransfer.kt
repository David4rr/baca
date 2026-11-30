package com.baca.nativeapp.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.baca_core.BacaCore
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeDailyStat
import uniffi.baca_core.NativeSettings

data class RestoredLibrary(
    val restoredCount: Int,
    val books: List<NativeBook>,
    val settings: NativeSettings,
    val stats: List<NativeDailyStat>,
    val totalMinutes: Int,
)

object LibraryTransfer {
    suspend fun importBook(context: Context, core: BacaCore, uri: Uri): Result<NativeBook> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (temp, name) = UriFileBridge.copyToTempFile(context, uri)
                try { core.importFile(temp.absolutePath, name) } finally { temp.delete() }
            }
        }

    suspend fun exportBackup(context: Context, core: BacaCore, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching { UriFileBridge.writeText(context, uri, core.exportBackupJson()) }
        }

    suspend fun importBackup(context: Context, core: BacaCore, uri: Uri): Result<RestoredLibrary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val count = core.importBackupJson(UriFileBridge.readText(context, uri))
                RestoredLibrary(
                    restoredCount = count.toInt(),
                    books = core.getAllBooks(),
                    settings = core.getSettings(),
                    stats = core.get7DayStats(),
                    totalMinutes = core.getTotalReadingMinutes().toInt(),
                )
            }
        }
}
