package com.example.data.updates

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.MangaEntity

object FavoriteUpdateNotifications {
    const val CHANNEL = "favorite_new_chapters"
    const val EXTRA_OPEN_FAVORITES = "com.example.OPEN_FAVORITES"
    fun show(context: Context, manga: MangaEntity, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Novos capítulos dos favoritos", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Avisos quando uma obra favorita recebe capítulos no idioma escolhido"
        })
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val intent = Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_FAVORITES, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(manga.title).setContentText(if (count == 1) "Novo capítulo disponível" else "$count novos capítulos disponíveis")
            .setContentIntent(PendingIntent.getActivity(context, 4200, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true).setOnlyAlertOnce(true).build()
        try { manager.notify("favorite:${manga.url}", 4200, notification) } catch (_: SecurityException) { /* In-app badges remain available. */ }
    }
    fun dismiss(context: Context, url: String) {
        context.getSystemService(NotificationManager::class.java).cancel("favorite:$url", 4200)
    }
}
