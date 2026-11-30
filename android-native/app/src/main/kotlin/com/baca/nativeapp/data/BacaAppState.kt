package com.baca.nativeapp.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.baca_core.BacaCore
import uniffi.baca_core.DownloadProgressListener
import uniffi.baca_core.NativeBook
import uniffi.baca_core.NativeBookmark
import uniffi.baca_core.NativeDailyStat
import uniffi.baca_core.NativeEpubBook
import uniffi.baca_core.NativeReleaseInfo
import uniffi.baca_core.NativeSearchBook
import uniffi.baca_core.NativeSettings

sealed interface NativeRoute {
    data object Shell : NativeRoute
    data class EpubReader(val book: NativeBook, val epub: NativeEpubBook) : NativeRoute
    data class PdfReader(val book: NativeBook) : NativeRoute
}

enum class MainTab { Shelf, Stats, Explore, Settings }

@Stable
class BacaAppState(
    private val context: Context,
    private val scope: CoroutineScope,
    val appVersion: String,
) {
    private val prefs = BacaPrefs(context)
    private var core: BacaCore? = null

    var books by mutableStateOf<List<NativeBook>>(emptyList()); private set
    var settings by mutableStateOf<NativeSettings?>(null); private set
    var stats by mutableStateOf<List<NativeDailyStat>>(emptyList()); private set
    var totalMinutes by mutableIntStateOf(0); private set
    var bookmarks by mutableStateOf<List<NativeBookmark>>(emptyList()); private set
    var route by mutableStateOf<NativeRoute>(NativeRoute.Shell); private set
    var activeTab by mutableStateOf(MainTab.Shelf); private set
    var dynamicColorEnabled by mutableStateOf(prefs.dynamicColorEnabled); private set
    var availableUpdate by mutableStateOf(prefs.cachedRelease(appVersion)); private set
    var openingBookId by mutableStateOf<String?>(null); private set
    var importingBook by mutableStateOf(false); private set
    var initError by mutableStateOf<String?>(null); private set
    var toastMsg by mutableStateOf<String?>(null); private set

    val isReady: Boolean get() = core != null && settings != null

    val exploreRepository = ExploreRepository(
        scope = scope,
        gateway = object : ExploreGateway {
            override suspend fun searchOnline(query: String, page: Int, forceRefresh: Boolean) =
                runCoreIo { it.searchOnline(query, page.toUInt(), forceRefresh) }
        },
    )

    val downloadManager = DownloadManager(
        scope = scope,
        gateway = object : DownloadGateway {
            override suspend fun downloadBook(item: NativeSearchBook, format: String, onProgress: (Float) -> Unit) =
                runCoreIo { c ->
                    val direct = if (format == "pdf") item.pdfUrl else item.epubUrl
                    c.downloadOnlineBook(
                        item.identifier, item.title, item.creator, format, direct,
                        object : DownloadProgressListener { override fun onProgress(progress: Float) = onProgress(progress) },
                    )
                }
        },
    )

    fun initialize() {
        if (core != null || initError != null) return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val c = BacaCore.open(context.filesDir.absolutePath)
                    Triple(c, c.getAllBooks(), c.getSettings()) to (c.get7DayStats() to c.getTotalReadingMinutes().toInt())
                }
            }
            loaded.onSuccess { (head, tail) ->
                core = head.first; books = head.second; settings = head.third
                stats = tail.first; totalMinutes = tail.second
                if (prefs.shouldCheckUpdate()) scope.launch { delay(1500); checkForUpdate() }
            }.onFailure { initError = it.message ?: "Gagal membuka perpustakaan" }
        }
    }

    fun selectTab(tab: MainTab) { activeTab = tab; if (tab == MainTab.Explore) exploreRepository.ensureInitialLoaded() }
    fun backToShell() { route = NativeRoute.Shell }
    fun showToast(msg: String) { toastMsg = msg }
    fun clearToast() { toastMsg = null }
    fun setDynamicColor(enabled: Boolean) { dynamicColorEnabled = enabled; prefs.dynamicColorEnabled = enabled }

    private suspend fun <T> runCoreIo(block: (BacaCore) -> T): Result<T> {
        val c = core ?: return Result.failure(IllegalStateException("Core belum siap"))
        return try { Result.success(withContext(Dispatchers.IO) { block(c) }) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }

    fun openBook(book: NativeBook) {
        if (openingBookId != null) return
        openingBookId = book.id
        scope.launch {
            val touchRes = runCoreIo { it.touchLastRead(book.id) }
            if (touchRes.isFailure) {
                openingBookId = null; showToast(touchRes.exceptionOrNull()?.message ?: "Gagal membuka buku"); return@launch
            }
            val nowSec = System.currentTimeMillis() / 1000L
            books = books.map { if (it.id == book.id) it.copy(lastReadAt = nowSec) else it }
            if (book.format.equals("pdf", ignoreCase = true)) {
                openingBookId = null; route = NativeRoute.PdfReader(book)
            } else {
                val parsedRes = runCoreIo { it.parseEpubBlocks(book.filePath) to it.getBookmarks(book.id) }
                openingBookId = null
                parsedRes.onSuccess { (epub, marks) -> bookmarks = marks; route = NativeRoute.EpubReader(book, epub) }
                    .onFailure { showToast(it.message ?: "Gagal membuka EPUB") }
            }
        }
    }

    fun deleteBook(book: NativeBook) {
        scope.launch {
            runCoreIo { it.deleteBook(book.id, book.filePath) }
                .onSuccess { books = books.filterNot { it.id == book.id }; showToast("Buku dihapus") }
                .onFailure { showToast(it.message ?: "Gagal menghapus buku") }
        }
    }

    fun importFromUri(uri: Uri) {
        val c = core ?: return
        if (importingBook) return
        importingBook = true
        scope.launch {
            val res = LibraryTransfer.importBook(context, c, uri)
            importingBook = false
            res.onSuccess { saved ->
                books = listOf(saved) + books.filterNot { it.id == saved.id }
                showToast("Buku \"${saved.title}\" ditambahkan")
            }.onFailure { showToast(it.message ?: "Gagal mengimpor buku") }
        }
    }

    fun downloadExploreBook(item: NativeSearchBook, format: String) {
        downloadManager.enqueue(
            item = item,
            format = format,
            onComplete = { saved -> books = listOf(saved) + books.filterNot { it.id == saved.id }; showToast("\"${saved.title}\" siap dibaca") },
            onFailure = ::showToast,
        )
    }

    private fun <T> launchIo(fallbackError: String, block: (BacaCore) -> T, onSuccess: (T) -> Unit = {}) {
        scope.launch {
            runCoreIo(block)
                .onSuccess(onSuccess)
                .onFailure { showToast(it.message ?: fallbackError) }
        }
    }

    fun updateSettings(updated: NativeSettings, notify: Boolean = false) {
        val previous = settings
        settings = updated
        scope.launch {
            runCoreIo { it.saveSettings(updated) }
                .onSuccess { if (notify) showToast("Pengaturan disimpan") }
                .onFailure { settings = previous; showToast(it.message ?: "Gagal menyimpan pengaturan") }
        }
    }

    fun commitProgress(bookId: String, chapter: Int, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        val previous = books
        val nowSec = System.currentTimeMillis() / 1000L
        books = books.map { if (it.id == bookId) it.copy(currentChapter = chapter.toUInt(), progressPercent = clamped, lastReadAt = nowSec) else it }
        scope.launch {
            runCoreIo { it.updateProgress(bookId, chapter.toUInt(), clamped) }
                .onFailure { books = previous; showToast(it.message ?: "Gagal menyimpan progres baca") }
        }
    }

    fun toggleBookmark(bookId: String, chIdx: Int, title: String, snippet: String) {
        launchIo("Gagal memperbarui markah", { it.toggleBookmark(bookId, chIdx.toUInt(), title, snippet) to it.getBookmarks(bookId) }) { (added, list) ->
            bookmarks = list
            showToast(if (added) "Markah disimpan" else "Markah dihapus")
        }
    }

    fun deleteBookmark(bookId: String, bookmarkId: String) {
        launchIo("Gagal menghapus markah", { it.deleteBookmark(bookmarkId); it.getBookmarks(bookId) }) { bookmarks = it }
    }

    fun endReadingSession(bookId: String, seconds: Int) {
        launchIo("Gagal mencatat sesi baca", {
            it.recordReadingSession(bookId, seconds.toUInt())
            Triple(it.get7DayStats(), it.getTotalReadingMinutes().toInt(), it.getAllBooks())
        }) { (nextStats, nextMinutes, nextBooks) ->
            stats = nextStats; totalMinutes = nextMinutes; books = nextBooks
        }
    }

    suspend fun askAi(prompt: String): Result<String> {
        val current = settings ?: return Result.failure(IllegalStateException("Pengaturan belum dimuat"))
        val apiKey = current.geminiApiKey?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("API key Gemini belum diatur"))
        val model = current.geminiModel?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("Model Gemini belum diatur"))
        return runCoreIo { it.askAi(prompt, apiKey, model) }
    }

    fun exportBackupToUri(uri: Uri) {
        val c = core ?: return
        scope.launch {
            LibraryTransfer.exportBackup(context, c, uri)
                .onSuccess { showToast("Backup JSON tersimpan") }
                .onFailure { showToast(it.message ?: "Gagal menyimpan backup") }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        val c = core ?: return
        scope.launch {
            LibraryTransfer.importBackup(context, c, uri)
                .onSuccess { restored ->
                    books = restored.books; settings = restored.settings
                    stats = restored.stats; totalMinutes = restored.totalMinutes
                    showToast("${restored.restoredCount} buku dipulihkan dari backup")
                }
                .onFailure { showToast(it.message ?: "Gagal memulihkan backup") }
        }
    }

    suspend fun checkForUpdate(): Result<NativeReleaseInfo?> =
        runCoreIo { it.checkForUpdate(appVersion) }.onSuccess { release ->
            prefs.markUpdateChecked(release = release)
            availableUpdate = release
        }
}
