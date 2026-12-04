package com.example.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.example.MainActivity
import com.example.R
import com.example.data.local.DownloadEntity
import java.util.UUID

object DownloadNotifications {
    const val CHANNEL_ID = "chapter_downloads"
    const val EXTRA_OPEN_DOWNLOADS = "com.example.OPEN_DOWNLOADS"

    fun foregroundInfo(context: Context, workId: UUID, download: DownloadEntity): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Downloads de capítulos", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progresso dos capítulos baixados em segundo plano"
                setSound(null, null)
                enableVibration(false)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openDownloads = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(context, 4100, openDownloads,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val status = when (download.downloadState) {
            DownloadEntity.STATE_PREPARING -> "Preparando páginas…"
            DownloadEntity.STATE_DOWNLOADING -> "${download.downloadedPagesCount}/${download.totalPages} páginas"
            DownloadEntity.STATE_RETRYING -> "Aguardando nova tentativa"
            DownloadEntity.STATE_COMPLETED -> "Concluído"
            DownloadEntity.STATE_FAILED -> "Falha no download"
            else -> "Na fila"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(download.mangaTitle.ifBlank { "Download de mangá" })
            .setContentText("${download.chapterTitle} · $status")
            .setSubText("Downloads de capítulos")
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (download.totalPages > 0) setProgress(download.totalPages,
                    download.downloadedPagesCount.coerceIn(0, download.totalPages), false)
                else setProgress(0, 0, true)
            }.build()
        // A distinct ID per worker lets WorkManager remove only its own notification.
        val notificationId = (workId.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification)
    }
}
