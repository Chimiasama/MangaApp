package com.example.data.updates

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.data.local.MangaEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.source.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Short, serial metadata checks. No images, downloads, foreground service or retry loop. */
class FavoriteUpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = lock.withLock {
        val preferences = UserPreferencesRepository(applicationContext)
        if (preferences.favoriteUpdateIntervalHours.first() == 0) return@withLock Result.success()
        val dao = AppDatabase.getDatabase(applicationContext).mangaDao()
        val store = FavoriteUpdatesStore(applicationContext)
        val sources = defaultMangaSources(applicationContext.cacheDir)
        val registry = sources.associateBy { it.id }.toMutableMap()
        // Use the same optional custom source definitions as the foreground catalog.
        val custom = preferences.customRulesJson.first()
        if (!custom.isNullOrBlank()) runCatching {
            val moshi = com.squareup.moshi.Moshi.Builder().add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory()).build()
            val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, SourceRuleConfig::class.java)
            moshi.adapter<List<SourceRuleConfig>>(type).fromJson(custom).orEmpty().forEach { registry[it.id] = DynamicJsoupSource(it) }
        }
        withTimeoutOrNull(8 * 60_000L) {
            checkFavoriteUpdates(store, preferences.selectedLanguage.first(), dao::getAllFavoritesSync,
                fetch = { manga, language ->
                    val source = registry[manga.sourceId] ?: error("Fonte indisponível")
                    source.getChapters(manga.url, language).filter { ChapterLanguage.matches(it.language, language) }
                }, enabled = { preferences.favoriteUpdateIntervalHours.first() != 0 },
                notify = { manga, snapshot -> FavoriteUpdateNotifications.show(applicationContext, manga, snapshot.pending.size) })
        }
        Result.success()
    }
    companion object { private val lock = Mutex() }
}

internal suspend fun checkFavoriteUpdates(
    store: FavoriteUpdatesStore,
    language: String,
    favorites: suspend () -> List<MangaEntity>,
    fetch: suspend (MangaEntity, String) -> List<ChapterModel>,
    enabled: suspend () -> Boolean = { true },
    notify: (MangaEntity, FavoriteChapterSnapshot) -> Unit,
    now: () -> Long = System::currentTimeMillis,
    pause: suspend () -> Unit = { delay(500) }
) {
    val initial = store.all()
    for (manga in favorites().sortedBy { initial[FavoriteChapterSnapshot(it.url, it.sourceId, language).key]?.attemptedAt ?: 0 }) {
        if (!enabled()) return
        val prior = store.all()[FavoriteChapterSnapshot(manga.url, manga.sourceId, language).key]
            ?: FavoriteChapterSnapshot(manga.url, manga.sourceId, language)
        if (prior.attemptedAt > 0 && now() - prior.attemptedAt < 60 * 60_000L) continue
        val attempt = store.beginAttempt(prior.copy(attemptedAt = now()))
        try {
            val chapters = withTimeoutOrNull(40_000L) { fetch(manga, language) } ?: continue
            if (!enabled() || favorites().none { it.url == manga.url && it.sourceId == manga.sourceId }) {
                store.clear(manga.url, remove = true)
                continue
            }
            // An empty/temporarily truncated response must not erase the baseline.
            val ids = chapters.map { it.id }.filter { it.isNotBlank() }.toSet()
            if (ids.isNotEmpty()) {
                val result = store.received(attempt, ids)
                if ((result.pending - attempt.pending).isNotEmpty()) notify(manga, result)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { android.util.Log.w("FavoriteUpdates", "Falha ao verificar ${manga.sourceId}", error) }
        pause()
    }
}
