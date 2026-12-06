package com.example.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MangaRepository
import com.example.source.ChapterModel
import com.example.source.MangaModel
import com.example.data.local.DownloadEntity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive

class ChapterDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_MANGA_URL = "key_manga_url"
        const val KEY_MANGA_TITLE = "key_manga_title"
        const val KEY_MANGA_COVER_URL = "key_manga_cover_url"
        const val KEY_SOURCE_ID = "key_source_id"
        const val KEY_CHAPTER_ID = "key_chapter_id"
        const val KEY_CHAPTER_TITLE = "key_chapter_title"
        const val KEY_CHAPTER_URL = "key_chapter_url"

        fun createInputData(
            manga: MangaModel,
            chapter: ChapterModel
        ): Data {
            return Data.Builder()
                .putString(KEY_MANGA_URL, manga.url)
                .putString(KEY_MANGA_TITLE, manga.title)
                .putString(KEY_MANGA_COVER_URL, manga.coverUrl)
                .putString(KEY_SOURCE_ID, manga.sourceId)
                .putString(KEY_CHAPTER_ID, chapter.id)
                .putString(KEY_CHAPTER_TITLE, chapter.title)
                .putString(KEY_CHAPTER_URL, chapter.chapterUrl)
                .build()
        }
    }

    override suspend fun doWork(): Result {
        val chapterId = inputData.getString(KEY_CHAPTER_ID) ?: return Result.failure()
        return DownloadWorkHelper.chapterLock(chapterId).withLock {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            download()
        }
    }

    private suspend fun download(): Result {
        val mangaUrl = inputData.getString(KEY_MANGA_URL) ?: return Result.failure()
        val mangaTitle = inputData.getString(KEY_MANGA_TITLE) ?: ""
        val mangaCoverUrl = inputData.getString(KEY_MANGA_COVER_URL) ?: ""
        val sourceId = inputData.getString(KEY_SOURCE_ID) ?: ""
        val chapterId = inputData.getString(KEY_CHAPTER_ID) ?: return Result.failure()
        val chapterTitle = inputData.getString(KEY_CHAPTER_TITLE) ?: ""
        val chapterUrl = inputData.getString(KEY_CHAPTER_URL) ?: ""

        val db = AppDatabase.getDatabase(applicationContext)
        val downloadManager = ChapterDownloadManager(
            context = applicationContext,
            downloadDao = db.downloadDao()
        )
        val preferencesRepository = UserPreferencesRepository(applicationContext)
        val repository = MangaRepository(
            mangaDao = db.mangaDao(),
            progressDao = db.progressDao(),
            downloadDao = db.downloadDao(),
            readingSessionDao = db.readingSessionDao(),
            downloadManager = downloadManager,
            preferencesRepository = preferencesRepository,
            chapterDao = db.chapterDao(),
            bookmarkDao = db.bookmarkDao(),
            searchHistoryDao = db.searchHistoryDao(),
            appContext = applicationContext
        )

        val manga = MangaModel(
            url = mangaUrl,
            id = mangaUrl.hashCode().toString(),
            title = mangaTitle,
            coverUrl = mangaCoverUrl,
            sourceId = sourceId
        )

        val chapter = ChapterModel(
            id = chapterId,
            title = chapterTitle,
            chapterUrl = chapterUrl
        )

        val dao = db.downloadDao()
        dao.markEnqueued(DownloadWorkHelper.record(manga, chapter))
        try {
            return coroutineScope {
                // Promote before waiting for a transfer slot, including metadata/PDF preparation.
                setForeground(DownloadNotifications.foregroundInfo(applicationContext, id,
                    dao.getDownloadSync(chapterId) ?: DownloadWorkHelper.record(manga, chapter)))
                DownloadWorkHelper.activeDownloads.withPermit {
                    val notifications = launch {
                        dao.getDownload(chapterId).filterNotNull()
                            .distinctUntilChangedBy { Triple(it.downloadState, it.downloadedPagesCount, it.totalPages) }
                            .collect { setForeground(DownloadNotifications.foregroundInfo(applicationContext, id, it)) }
                    }
                    try {
                        if (downloadManager.getDownloadedPages(chapterId).isNotEmpty()) return@withPermit Result.success()
                        dao.markPreparing(DownloadWorkHelper.record(manga, chapter))
                        val pages = repository.getPages(chapterUrl, chapterId, sourceId)
                        if (pages.isEmpty()) throw java.io.IOException("A fonte não disponibilizou as páginas.")
                        if (!downloadManager.downloadChapter(manga, chapter, pages, propagateFailures = true))
                            throw java.io.IOException("Não foi possível concluir o capítulo.")
                        Result.success()
                    } finally { notifications.cancelAndJoin() }
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            withContext(NonCancellable) { dao.markStateIfPresent(chapterId, DownloadEntity.STATE_QUEUED) }
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("ChapterDownload", "Falha ao baixar capítulo", error)
            val retry = shouldRetryDownload(error, runAttemptCount)
            dao.markStateIfPresent(chapterId, if (retry) DownloadEntity.STATE_RETRYING else DownloadEntity.STATE_FAILED)
            return if (retry) Result.retry() else Result.failure()
        } finally {
            withContext(NonCancellable) {
                val unfinished = dao.getDownloadSync(chapterId)
                if (unfinished?.downloadState in setOf(DownloadEntity.STATE_PREPARING, DownloadEntity.STATE_DOWNLOADING))
                    dao.markStateIfPresent(chapterId, DownloadEntity.STATE_FAILED)
            }
        }
    }
}

internal fun shouldRetryDownload(error: Throwable, attempt: Int): Boolean {
    val denied = generateSequence(error) { it.cause }.take(16).any {
        (it is retrofit2.HttpException && it.code() in listOf(403, 429)) ||
            (it is ChapterDownloadManager.PageHttpFailure && it.code in listOf(403, 429)) ||
            it is com.example.source.SourceVerificationRequiredException ||
            it is java.security.cert.CertificateException || it is javax.net.ssl.SSLPeerUnverifiedException
    }
    return !denied && attempt < 2
}
