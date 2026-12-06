package com.example.data.updates

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.favoriteUpdatesDataStore by preferencesDataStore(name = "favorite_chapter_updates")

data class FavoriteChapterSnapshot(
    val mangaUrl: String,
    val sourceId: String,
    val language: String,
    val known: Set<String>? = null,
    val pending: Set<String> = emptySet(),
    val attemptedAt: Long = 0
) {
    val key: String get() = "$sourceId\n$language\n$mangaUrl"
    fun received(ids: Set<String>): FavoriteChapterSnapshot = copy(
        known = known.orEmpty() + ids,
        pending = pending + if (known == null) emptySet() else ids - known
    )
}

/** Separate DataStore: snapshots survive process death and never change chapter/read history. */
class FavoriteUpdatesStore(context: Context) {
    private val store = context.applicationContext.favoriteUpdatesDataStore
    private val key = stringPreferencesKey("snapshots_v1")
    val snapshots = store.data.map { decode(it[key]) }
    suspend fun all() = snapshots.first()
    suspend fun beginAttempt(snapshot: FavoriteChapterSnapshot): FavoriteChapterSnapshot {
        var result = snapshot
        store.edit { prefs ->
            val all = decode(prefs[key]).toMutableMap()
            result = (all[snapshot.key] ?: snapshot).copy(attemptedAt = snapshot.attemptedAt)
            all[snapshot.key] = result
            prefs[key] = encode(all)
        }
        return result
    }
    suspend fun received(snapshot: FavoriteChapterSnapshot, ids: Set<String>): FavoriteChapterSnapshot {
        var result = snapshot
        store.edit { prefs ->
            val all = decode(prefs[key]).toMutableMap()
            val current = all[snapshot.key] ?: return@edit
            result = current.received(ids)
            all[snapshot.key] = result
            prefs[key] = encode(all)
        }
        return result
    }
    suspend fun clear(mangaUrl: String, language: String? = null, remove: Boolean = false, seenIds: Set<String>? = null) {
        store.edit { prefs ->
            val all = decode(prefs[key]).toMutableMap()
            all.values.filter { it.mangaUrl == mangaUrl && (language == null || it.language == language) }.forEach {
                if (remove) all.remove(it.key) else all[it.key] = it.copy(pending = if (seenIds == null) emptySet() else it.pending - seenIds)
            }
            prefs[key] = encode(all)
        }
    }
    companion object {
        internal fun encode(all: Map<String, FavoriteChapterSnapshot>): String = JSONArray().apply {
            all.values.forEach { entry -> put(JSONObject().put("url", entry.mangaUrl).put("source", entry.sourceId)
                .put("language", entry.language).put("known", entry.known?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
                .put("pending", JSONArray(entry.pending.toList())).put("attempted", entry.attemptedAt)) }
        }.toString()
        internal fun decode(raw: String?): Map<String, FavoriteChapterSnapshot> {
            if (raw == null) return emptyMap()
            return runCatching {
                val array = JSONArray(raw)
                fun strings(value: JSONArray?) = (0 until (value?.length() ?: 0)).map { value!!.getString(it) }.toSet()
                (0 until array.length()).map { array.getJSONObject(it) }.map {
                    FavoriteChapterSnapshot(it.getString("url"), it.getString("source"), it.getString("language"),
                        if (it.isNull("known")) null else strings(it.getJSONArray("known")), strings(it.optJSONArray("pending")), it.optLong("attempted"))
                }.associateBy { it.key }
            }.getOrDefault(emptyMap())
        }
    }
}
