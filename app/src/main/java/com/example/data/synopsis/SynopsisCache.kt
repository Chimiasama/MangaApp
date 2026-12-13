package com.example.data.synopsis

import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class PortugueseSynopsis(val text: String, val origin: String, val translated: Boolean, val malId: Int? = null)
interface SynopsisCache {
    fun get(key: String): PortugueseSynopsis?
    fun put(key: String, value: PortugueseSynopsis)
}
class FileSynopsisCache(private val directory: File) : SynopsisCache {
    private fun file(key: String) = File(directory, MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        .joinToString("") { "%02x".format(it) } + ".json")
    override fun get(key: String): PortugueseSynopsis? = runCatching {
        val target = file(key)
        if (!target.exists() || target.length() > 256_000) return@runCatching null
        val json = JSONObject(AtomicFile(target).readFully().toString(Charsets.UTF_8))
        if (json.getInt("version") != 1 || json.getString("language") != "pt" ||
            System.currentTimeMillis() - json.getLong("savedAt") > 30L * 24 * 60 * 60 * 1000) return@runCatching null
        val text = json.getString("text").takeIf { it.isNotBlank() } ?: return@runCatching null
        PortugueseSynopsis(text, json.getString("origin"), json.getBoolean("translated"), json.optInt("malId", 0).takeIf { it > 0 })
    }.getOrNull()
    override fun put(key: String, value: PortugueseSynopsis) {
        directory.mkdirs()
        val atomic = AtomicFile(file(key))
        val bytes = JSONObject().put("version", 1).put("language", "pt").put("savedAt", System.currentTimeMillis())
            .put("text", value.text).put("origin", value.origin).put("translated", value.translated).put("malId", value.malId ?: 0)
            .toString().toByteArray()
        var output: java.io.FileOutputStream? = null
        try { output = atomic.startWrite(); output.write(bytes); atomic.finishWrite(output) }
        catch (error: Exception) { output?.let { atomic.failWrite(it) }; throw error }
        directory.listFiles().orEmpty().filter { it.extension == "json" }.sortedByDescending { it.lastModified() }.drop(200).forEach { it.delete() }
    }
}
internal class MemorySynopsisCache : SynopsisCache {
    private val values = LinkedHashMap<String, PortugueseSynopsis>()
    override fun get(key: String) = values[key]
    override fun put(key: String, value: PortugueseSynopsis) { values[key] = value; if (values.size > 200) values.remove(values.keys.first()) }
}
