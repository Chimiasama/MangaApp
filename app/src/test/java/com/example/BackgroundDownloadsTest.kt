package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.*
import com.example.data.local.*
import com.example.source.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundDownloadsTest {
    private val manga = MangaModel("book", "book", "Dragon Ball", "", sourceId = "mangadex")
    private val chapter = ChapterModel("one", "Capítulo 1", "chapter:one")

    @Test fun `foreground notification has transfer type real progress and opens the download list`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val record = DownloadEntity("one", chapter.title, chapter.chapterUrl, manga.url, manga.title, "", manga.sourceId,
            totalPages = 14, downloadedPagesCount = 9, downloadState = DownloadEntity.STATE_DOWNLOADING)
        val info = DownloadNotifications.foregroundInfo(context, UUID(0, 11), record)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, info.foregroundServiceType)
        assertEquals("Dragon Ball", info.notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Capítulo 1 · 9/14 páginas", info.notification.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(14, info.notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(9, info.notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(NotificationManager.IMPORTANCE_LOW,
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(DownloadNotifications.CHANNEL_ID).importance)
        val intent = shadowOf(info.notification.contentIntent).savedIntent
        assertTrue(intent.getBooleanExtra(DownloadNotifications.EXTRA_OPEN_DOWNLOADS, false))
        val other = DownloadNotifications.foregroundInfo(context, UUID(0, 12), record)
        assertNotEquals(info.notificationId, other.notificationId)
        val preparing = DownloadNotifications.foregroundInfo(context, UUID(0, 11), record.copy(totalPages = 0, downloadState = DownloadEntity.STATE_PREPARING))
        assertEquals(info.notificationId, preparing.notificationId)
        assertTrue(preparing.notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
    }

    @Test fun `destroying the UI caller does not cancel remaining chapter enqueues`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val firstEnqueued = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Int>()
        val chapters = (1..3).map { chapter.copy(id = "$it", chapterNumber = it.toFloat()) }
        try {
            val ui = launch {
                DownloadWorkHelper.runQueueOperation {
                    val count = DownloadWorkHelper.enqueueChapters(manga, chapters, db.downloadDao()) { item ->
                        if (item.id == "1") { firstEnqueued.complete(Unit); release.await() }
                    }
                    finished.complete(count)
                }
            }
            withTimeout(10_000) { firstEnqueued.await() }
            ui.cancelAndJoin()
            release.complete(Unit)
            assertEquals(3, withTimeout(10_000) { finished.await() })
            assertEquals(3, db.downloadDao().getAllDownloadsSync().size)
        } finally { release.complete(Unit); db.close() }
    }

    @Test fun `temporary failures retry but source denial and bad certificates do not`() {
        assertTrue(shouldRetryDownload(java.net.SocketException("Connection reset"), 0))
        assertFalse(shouldRetryDownload(java.net.SocketException("Connection reset"), 2))
        assertFalse(shouldRetryDownload(ChapterDownloadManager.PageHttpFailure(403), 0))
        assertFalse(shouldRetryDownload(ChapterDownloadManager.PageHttpFailure(429), 0))
        assertFalse(shouldRetryDownload(java.io.IOException(java.security.cert.CertificateException("invalid")), 0))
    }
}
