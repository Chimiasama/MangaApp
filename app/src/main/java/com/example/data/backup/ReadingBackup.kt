package com.example.data.backup

import com.example.data.local.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException

const val BACKUP_FORMAT = "manga-reader-user-backup"
const val BACKUP_VERSION = 1
const val MAX_BACKUP_BYTES = 25 * 1024 * 1024

data class PortablePreference(val key: String, val kind: String, val value: String)
data class ReadingBackup(
    val format: String,
    val version: Int,
    val createdAt: Long,
    val appVersion: String,
    val mangas: List<MangaEntity> = emptyList(),
    val chapters: List<ChapterEntity> = emptyList(),
    val progress: List<ProgressEntity> = emptyList(),
    val readChapters: List<ReadChapterEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
    val preferences: List<PortablePreference> = emptyList()
) {
    fun summary() = BackupSummary(
        createdAt = createdAt,
        favorites = mangas.count { it.isFavorite },
        history = progress.size,
        readChapters = readChapters.size,
        bookmarks = bookmarks.count { !it.isAutoBookmark },
        markedRead = mangas.count { it.isMarkedRead },
        notInterested = mangas.count { it.isNotInterested }
    )
}
data class BackupSummary(
    val createdAt: Long,
    val favorites: Int,
    val history: Int,
    val readChapters: Int,
    val bookmarks: Int,
    val markedRead: Int = 0,
    val notInterested: Int = 0
)

object ReadingBackupCodec {
    private val adapter = Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter(ReadingBackup::class.java)
    fun encode(backup: ReadingBackup): ByteArray {
        validate(backup)
        return adapter.toJson(backup).toByteArray(Charsets.UTF_8).also { requireBackup(it.size <= MAX_BACKUP_BYTES, "O backup excede o limite de 25 MB.") }
    }
    fun decode(bytes: ByteArray): ReadingBackup {
        requireBackup(bytes.size <= MAX_BACKUP_BYTES, "O arquivo excede o limite de 25 MB.")
        return try {
            val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
            val backup = adapter.fromJson(text) ?: throw IOException("Backup vazio.")
            validate(backup)
            backup
        } catch (error: IOException) { throw error }
        catch (error: Exception) { throw IOException("O arquivo não é um backup válido do MangaReader.", error) }
    }
    fun validate(b: ReadingBackup) {
        requireBackup(b.format == BACKUP_FORMAT, "Este arquivo não é um backup do MangaReader.")
        requireBackup(b.version == BACKUP_VERSION, "Versão de backup não suportada. Atualize o aplicativo.")
        requireBackup(b.createdAt >= 0, "Data de backup inválida.")
        requireBackup(listOf(b.mangas.size, b.chapters.size, b.progress.size, b.readChapters.size, b.bookmarks.size, b.searchHistory.size, b.preferences.size).sum() <= 200_000,
            "O backup contém registros demais.")
        unique(b.mangas.map { it.url }); unique(b.chapters.map { it.id }); unique(b.progress.map { it.mangaUrl })
        unique(b.readChapters.map { "${it.mangaUrl}\n${it.sourceId}\n${it.chapterId}" })
        unique(b.bookmarks.map { bookmarkKey(it) }); unique(b.searchHistory.map { it.query }); unique(b.preferences.map { it.key })
        b.mangas.forEach { text(it.url); text(it.id); text(it.sourceId); text(it.title); text(it.description, 256_000, allowEmpty = true) }
        b.chapters.forEach { identity(it.id); text(it.mangaUrl); text(it.chapterUrl, allowEmpty = true); requireBackup(it.chapterNumber.isFinite() && it.lastPageRead >= 0 && it.totalPages >= 0, "Capítulo inválido.") }
        b.progress.forEach { text(it.mangaUrl); identity(it.chapterId); text(it.chapterUrl, allowEmpty = true); page(it.lastPageRead, it.totalPages); requireBackup(it.timestamp >= 0 && it.scrollOffset >= 0, "Progresso inválido.") }
        b.readChapters.forEach { text(it.mangaUrl); text(it.sourceId); identity(it.chapterId); requireBackup(it.completedAt >= 0, "Capítulo lido inválido.") }
        b.bookmarks.forEach { text(it.mangaUrl); identity(it.chapterId); requireBackup(it.pageIndex in 0..1_000_000 && it.scrollOffset >= 0 && it.timestamp >= 0, "Marcador inválido."); text(it.note, 64_000, true) }
        b.searchHistory.forEach { text(it.query, 4096); requireBackup(it.timestamp >= 0, "Histórico de busca inválido.") }
        com.example.data.preferences.PortablePreferences.validate(b.preferences)
    }
    private fun unique(keys: List<String>) = requireBackup(keys.size == keys.toSet().size, "O backup contém registros duplicados.")
    private fun text(value: String, limit: Int = 8192, allowEmpty: Boolean = false) = requireBackup((allowEmpty || value.isNotBlank()) && value.length <= limit && '\u0000' !in value, "O backup contém um campo inválido.")
    private fun identity(value: String) {
        text(value)
        requireBackup(value.split('/', '\\').none { it == ".." || it == "." }, "Identificador de capítulo inválido.")
    }
    private fun page(index: Int, total: Int) = requireBackup(index in 0..1_000_000 && total in 0..1_000_000 && (total == 0 || index < total), "Página de leitura inválida.")
}
internal class BackupValidationException(message: String) : IOException(message)
internal fun requireBackup(valid: Boolean, message: String) { if (!valid) throw BackupValidationException(message) }
internal fun bookmarkKey(b: BookmarkEntity): String = if (b.isAutoBookmark) "${b.mangaUrl}\nauto" else "${b.mangaUrl}\n${b.chapterId}\n${b.pageIndex}\nmanual"
