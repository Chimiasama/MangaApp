package com.example.data.updates

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

object FavoriteUpdateWork {
    const val PERIODIC = "favorite_chapter_updates_periodic"
    const val ON_OPEN = "favorite_chapter_updates_on_open"
    fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
    fun schedule(context: Context, hours: Int) {
        val manager = WorkManager.getInstance(context)
        if (hours == 0) {
            manager.cancelUniqueWork(PERIODIC)
            manager.cancelUniqueWork(ON_OPEN)
            return
        }
        manager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<FavoriteUpdateWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(constraints()).setInitialDelay(hours.toLong(), TimeUnit.HOURS).build())
    }
    fun onOpen(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(ON_OPEN, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<FavoriteUpdateWorker>().setConstraints(constraints()).build())
    }
}
