package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.data.local.*
import com.example.data.preferences.PortablePreferences
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

class ReadingBackupManager(
    private val database: AppDatabase,
    private val preferences: UserPreferencesRepository
) {
    suspend fun capture(): ReadingBackup = withContext(Dispatchers.IO) {
        database.withTransaction {
            val progress = database.progressDao().getAllProgressSync()
            val read = database.progressDao().getAllReadChaptersSync()
            val bookmarks = database.bookmarkDao().getAllBookmarksSync().groupBy(::bookmarkKey).values.map { entries -> entries.maxBy { it.timestamp } }
            val cached = database.mangaDao().getAllCachedMangasSync()
            val urls = (cached.filter { it.isFavorite || it.isMarkedRead || it.isNotInterested }.map { it.url } + progress.map { it.mangaUrl } + read.map { it.mangaUrl } + bookmarks.map { it.mangaUrl }).toSet()
            ReadingBackup(BACKUP_FORMAT, BACKUP_VERSION, System.currentTimeMillis(), BuildConfig.VERSION_NAME,
                mangas = cached.filter { it.url in urls },
                chapters = database.chapterDao().getAllChaptersSync().filter { it.mangaUrl in urls },
                progress = progress, readChapters = read,
                bookmarks = bookmarks.map { it.copy(id = 0, pageUrl = portableImage(it.pageUrl)) },
                searchHistory = database.searchHistoryDao().getAllSearchHistorySync().map { it.copy(id = 0) },
                preferences = preferences.exportPortablePreferences(progress.map { it.mangaUrl }.toSet()))
        }
    }

    suspend fun save(context: Context, uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val backup = capture()
        // Encode and validate everything before opening/truncating the chosen document.
        val bytes = ReadingBackupCodec.encode(backup)
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Não foi possível abrir o arquivo para salvar.")
        output.use { it.write(bytes) }
        backup.summary()
    }
    suspend fun read(context: Context, uri: Uri): ReadingBackup = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo de backup.")
        val bytes = input.use { stream ->
            val result = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                requireBackup(result.size() + count <= MAX_BACKUP_BYTES, "O arquivo excede o limite de 25 MB.")
                result.write(buffer, 0, count)
            }
            result.toByteArray()
        }
        ReadingBackupCodec.decode(bytes)
    }

    /** Merge rather than erase: recent resume positions win and local download rows remain untouched. */
    suspend fun restore(backup: ReadingBackup): BackupSummary = restoreLock.withLock {
        withContext(Dispatchers.IO) {
            ReadingBackupCodec.validate(backup)
            val previousPreferences = preferences.exportPortablePreferences()
            var changedKeys = emptySet<String>()
            try {
                database.withTransaction {
                    val winningProgress = backup.progress.filter {
                        val current = database.progressDao().getProgressForMangaSync(it.mangaUrl)
                        current == null || it.timestamp > current.timestamp
                    }
                    backup.mangas.forEach { manga ->
                        val current = database.mangaDao().getMangaByUrlSync(manga.url)
                        requireBackup(current == null || current.sourceId == manga.sourceId, "Há uma obra com fonte incompatível neste backup.")
                        val merged = if (current == null) manga else current.copy(
                            isFavorite = current.isFavorite || manga.isFavorite,
                            addedTimestamp = if (!current.isFavorite && manga.isFavorite) manga.addedTimestamp else current.addedTimestamp,
                            isMarkedRead = current.isMarkedRead || manga.isMarkedRead,
                            markedReadAt = maxOf(current.markedReadAt, manga.markedReadAt),
                            isNotInterested = current.isNotInterested || manga.isNotInterested,
                            notInterestedAt = maxOf(current.notInterestedAt, manga.notInterestedAt),
                            title = current.title.ifBlank { manga.title }, coverUrl = current.coverUrl.ifBlank { manga.coverUrl },
                            description = current.description.ifBlank { manga.description }, genres = current.genres.ifBlank { manga.genres },
                            year = current.year ?: manga.year,
                            originalLanguage = current.originalLanguage.ifBlank { manga.originalLanguage },
                            status = current.status.takeIf { it.isNotBlank() && it != "Unknown" } ?: manga.status)
                        database.mangaDao().insertManga(merged)
                    }
                    backup.chapters.forEach { chapter ->
                        val current = database.chapterDao().getChapterByIdSync(chapter.id)
                        requireBackup(current == null || current.mangaUrl == chapter.mangaUrl, "Há um capítulo com obra incompatível neste backup.")
                        val metadata = if (current == null || chapter.fetchedTimestamp > current.fetchedTimestamp) chapter else current
                        val position = winningProgress.firstOrNull { it.mangaUrl == chapter.mangaUrl && it.chapterId == chapter.id }
                        database.chapterDao().insertChapter(metadata.copy(
                            isRead = chapter.isRead || current?.isRead == true,
                            lastPageRead = position?.lastPageRead ?: maxOf(chapter.lastPageRead, current?.lastPageRead ?: 0),
                            totalPages = maxOf(chapter.totalPages, current?.totalPages ?: 0)))
                    }
                    winningProgress.forEach { database.progressDao().saveProgress(it) }
                    backup.readChapters.forEach { database.progressDao().markChapterRead(it) }
                    val bookmarks = database.bookmarkDao().getAllBookmarksSync().associateBy(::bookmarkKey).toMutableMap()
                    backup.bookmarks.forEach { incoming ->
                        val current = bookmarks[bookmarkKey(incoming)]
                        if (current == null || incoming.timestamp > current.timestamp) {
                            val merged = incoming.copy(id = current?.id ?: 0, pageUrl = portableImage(incoming.pageUrl))
                            database.bookmarkDao().insertBookmark(merged)
                        }
                    }
                    backup.searchHistory.forEach { query ->
                        val current = database.searchHistoryDao().getSearchHistoryByQuery(query.query)
                        if (current == null || query.timestamp > current.timestamp)
                            database.searchHistoryDao().insertOrUpdateSearchQuery(query.copy(id = current?.id ?: 0))
                    }
                    val viewportKeys = winningProgress.associateBy { preferences.viewportBackupKey(it.mangaUrl) }
                    val applicable = backup.preferences.filter { item ->
                        if (!PortablePreferences.isViewport(item.key)) true else {
                            val position = viewportKeys[item.key]
                            val json = JSONObject(item.value)
                            position != null && json.getString("chapter") == position.chapterId && json.getInt("page") == position.lastPageRead
                        }
                    }
                    changedKeys = applicable.map { it.key }.toSet() + viewportKeys.keys
                    preferences.applyPortablePreferences(applicable, clearKeys = viewportKeys.keys)
                }
            } catch (error: Exception) {
                // Room rolls back rows; undo the corresponding preference edit if its commit failed.
                withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching { preferences.rollbackPortablePreferences(previousPreferences, changedKeys) }
                        .onFailure { android.util.Log.e("ReadingBackup", "Falha ao recuperar configurações após erro de restauração", it) }
                }
                throw error
            }
            backup.summary()
        }
    }
    companion object {
        private val restoreLock = Mutex()
        private fun portableImage(url: String): String = url.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
    }
}
