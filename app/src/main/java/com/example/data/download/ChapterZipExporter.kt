package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.local.DownloadEntity
import com.example.ui.screens.formatChapterTitle
import com.example.ui.screens.naturalAlphabeticalCompare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipExportResult(
    val chapterCount: Int,
    val pageCount: Int,
    val bytesWritten: Long,
    val destinationLabel: String
)

class CreateZipDocumentContract(
    private val initialUriProvider: () -> Uri? = { ChapterZipExporter.DEFAULT_DOWNLOADS_INITIAL_URI }
) : ActivityResultContracts.CreateDocument(ChapterZipExporter.ZIP_MIME_TYPE) {
    override fun createIntent(context: Context, input: String): Intent {
        val intent = super.createIntent(context, input)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            initialUriProvider()?.let { uri ->
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
            }
        }
        return intent
    }
}

class OpenZipFolderTreeContract(
    private val initialUriProvider: () -> Uri? = { ChapterZipExporter.DEFAULT_DOWNLOADS_INITIAL_URI }
) : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        val intent = super.createIntent(context, input)
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && input == null) {
            initialUriProvider()?.let { uri ->
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
            }
        }
        return intent
    }
}

object ChapterZipExporter {

    const val ZIP_MIME_TYPE = "application/zip"

    val DEFAULT_DOWNLOADS_INITIAL_URI: Uri =
        Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload")

    private val INVALID_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
    private val MULTI_UNDERSCORE = Regex("_+")
    private val MULTI_SPACE = Regex("\\s+")
    private val PAGE_FILE_REGEX = Regex("page_(\\d+)\\..+", RegexOption.IGNORE_CASE)

    fun sanitizeFileName(raw: String, fallback: String = "capitulo"): String {
        val cleaned = raw
            .replace(INVALID_FILENAME_CHARS, "_")
            .replace(MULTI_SPACE, " ")
            .replace(MULTI_UNDERSCORE, "_")
            .trim(' ', '.', '_')
            .take(80)
            .trim(' ', '.', '_')
        return cleaned.ifBlank { fallback }
    }

    fun ensureZipExtension(fileName: String): String {
        val trimmed = fileName.trim()
        val base = if (trimmed.endsWith(".zip", ignoreCase = true)) {
            trimmed.dropLast(4)
        } else {
            trimmed
        }
        return "${sanitizeFileName(base, "MangaReader_Capitulos")}.zip"
    }

    fun suggestedZipFileName(chapters: List<DownloadEntity>): String {
        val completed = chapters.filter { it.downloadState == DownloadEntity.STATE_COMPLETED }
        if (completed.isEmpty()) return "MangaReader_Capitulos.zip"

        val distinctMangas = completed.map { it.mangaUrl }.distinct()
        return when {
            completed.size == 1 -> {
                val chapter = completed.first()
                val mangaPart = sanitizeFileName(chapter.mangaTitle, "Manga")
                val chapterPart = sanitizeFileName(formatChapterTitle(chapter.chapterTitle), "Capitulo")
                "${mangaPart} - ${chapterPart}.zip"
            }
            distinctMangas.size == 1 -> {
                val mangaPart = sanitizeFileName(completed.first().mangaTitle, "Manga")
                "$mangaPart (${completed.size} capitulos).zip"
            }
            else -> {
                "MangaReader_${completed.size}_capitulos.zip"
            }
        }
    }

    fun collectChapterPages(download: DownloadEntity): List<File> {
        if (download.downloadState != DownloadEntity.STATE_COMPLETED || download.localPath.isBlank()) {
            return emptyList()
        }
        val chapterDir = File(download.localPath)
        if (!chapterDir.isDirectory) return emptyList()

        if (download.totalPages > 0) {
            val indexedPages = (0 until download.totalPages)
                .map { index -> File(chapterDir, "page_${index}.jpg") }
                .filter { it.isFile && it.length() > 0L }
            if (indexedPages.isNotEmpty()) {
                return indexedPages
            }
        }

        return chapterDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part", ignoreCase = true) }
            ?.sortedWith(compareBy<File>(
                { PAGE_FILE_REGEX.find(it.name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE },
                { it.name }
            ))
            .orEmpty()
    }

    fun writeChaptersToZipStream(
        chapters: List<DownloadEntity>,
        outputStream: OutputStream,
        destinationLabel: String = "Arquivo ZIP",
        onProgress: (exportedChapters: Int, totalChapters: Int) -> Unit = { _, _ -> }
    ): ZipExportResult {
        val sortedCompleted = chapters
            .filter { it.downloadState == DownloadEntity.STATE_COMPLETED }
            .distinctBy { it.chapterId }
            .sortedWith { a, b ->
                val mangaCmp = naturalAlphabeticalCompare(a.mangaTitle, b.mangaTitle)
                if (mangaCmp != 0) mangaCmp else naturalAlphabeticalCompare(a.chapterTitle, b.chapterTitle)
            }

        val chapterPages = sortedCompleted.mapNotNull { chapter ->
            val pages = collectChapterPages(chapter)
            if (pages.isEmpty()) null else chapter to pages
        }

        if (chapterPages.isEmpty()) {
            throw IOException("Nenhum capítulo concluído com páginas válidas encontrado para exportar.")
        }

        val singleManga = chapterPages.map { it.first.mangaUrl }.distinct().size <= 1
        val usedFolderPaths = mutableSetOf<String>()
        val countingStream = CountingOutputStream(BufferedOutputStream(outputStream))
        var totalPagesWritten = 0

        ZipOutputStream(countingStream).use { zipOut ->
            zipOut.setLevel(Deflater.BEST_SPEED)
            val buffer = ByteArray(16 * 1024)

            chapterPages.forEachIndexed { chapterIndex, (download, pages) ->
                val cleanChapter = sanitizeFileName(
                    formatChapterTitle(download.chapterTitle),
                    "Capitulo_${chapterIndex + 1}"
                )
                val baseFolder = if (singleManga) {
                    cleanChapter
                } else {
                    val cleanManga = sanitizeFileName(download.mangaTitle, "Manga")
                    "$cleanManga/$cleanChapter"
                }

                var uniqueFolder = baseFolder
                var suffix = 2
                while (!usedFolderPaths.add(uniqueFolder)) {
                    uniqueFolder = "${baseFolder}_$suffix"
                    suffix++
                }

                pages.forEachIndexed { pageIndex, pageFile ->
                    val ext = pageFile.extension.ifBlank { "jpg" }
                    val paddedIndex = (pageIndex + 1).toString().padStart(3, '0')
                    val entryName = "$uniqueFolder/$paddedIndex.$ext"

                    zipOut.putNextEntry(ZipEntry(entryName))
                    pageFile.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            zipOut.write(buffer, 0, read)
                        }
                    }
                    zipOut.closeEntry()
                    totalPagesWritten++
                }

                onProgress(chapterIndex + 1, chapterPages.size)
            }
            zipOut.finish()
            zipOut.flush()
        }

        return ZipExportResult(
            chapterCount = chapterPages.size,
            pageCount = totalPagesWritten,
            bytesWritten = countingStream.bytesWritten,
            destinationLabel = destinationLabel
        )
    }

    suspend fun exportToUri(
        context: Context,
        chapters: List<DownloadEntity>,
        targetUri: Uri,
        displayName: String = suggestedZipFileName(chapters),
        onProgress: (exportedChapters: Int, totalChapters: Int) -> Unit = { _, _ -> }
    ): ZipExportResult = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val output = context.contentResolver.openOutputStream(targetUri, "w")
            ?: throw IOException("Não foi possível gravar no local escolhido.")
        val label = formatDocumentName(context, targetUri, displayName)
        output.use { stream ->
            writeChaptersToZipStream(chapters, stream, destinationLabel = label, onProgress = onProgress)
        }
    }

    suspend fun exportToTreeUri(
        context: Context,
        chapters: List<DownloadEntity>,
        treeUri: Uri,
        fileName: String,
        onProgress: (exportedChapters: Int, totalChapters: Int) -> Unit = { _, _ -> }
    ): Pair<Uri, ZipExportResult> = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val safeName = ensureZipExtension(fileName)
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val createdUri = DocumentsContract.createDocument(resolver, parentUri, ZIP_MIME_TYPE, safeName)
            ?: throw IOException("Não foi possível criar '$safeName' na pasta selecionada.")

        try {
            val output = resolver.openOutputStream(createdUri, "w")
                ?: throw IOException("Não foi possível abrir o arquivo criado na pasta selecionada.")
            val folderLabel = formatSafUriLabel(context, treeUri.toString())
            val result = output.use { stream ->
                writeChaptersToZipStream(
                    chapters = chapters,
                    outputStream = stream,
                    destinationLabel = "$folderLabel/$safeName",
                    onProgress = onProgress
                )
            }
            createdUri to result
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw e
        }
    }

    suspend fun exportToPublicDownloads(
        context: Context,
        chapters: List<DownloadEntity>,
        fileName: String,
        onProgress: (exportedChapters: Int, totalChapters: Int) -> Unit = { _, _ -> }
    ): Pair<Uri, ZipExportResult> = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IOException("Salvamento direto requer Android 10+. Use 'Escolher local (SAF)'.")
        }
        val safeName = ensureZipExtension(fileName)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, ZIP_MIME_TYPE)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Não foi possível criar '$safeName' na pasta Downloads.")

        try {
            val output = resolver.openOutputStream(itemUri, "w")
                ?: throw IOException("Não foi possível abrir '$safeName' em Downloads.")
            val result = output.use { stream ->
                writeChaptersToZipStream(
                    chapters = chapters,
                    outputStream = stream,
                    destinationLabel = "Downloads/$safeName",
                    onProgress = onProgress
                )
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
            itemUri to result
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }
    }

    fun takePersistableFolderPermission(context: Context, uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    fun formatSafUriLabel(context: Context, uriString: String?): String {
        if (uriString.isNullOrBlank()) return "Downloads (ou escolher ao exportar)"
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return "Pasta personalizada"
        val docId = runCatching {
            when {
                DocumentsContract.isTreeUri(uri) -> DocumentsContract.getTreeDocumentId(uri)
                else -> DocumentsContract.getDocumentId(uri)
            }
        }.getOrNull()

        if (!docId.isNullOrBlank()) {
            return when {
                docId.equals("primary:Download", ignoreCase = true) -> "Downloads"
                docId.startsWith("primary:", ignoreCase = true) -> docId.substringAfter(":")
                docId.contains(":") -> docId.substringAfter(":")
                else -> docId
            }.ifBlank { "Pasta selecionada" }
        }
        return uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { null } ?: "Pasta selecionada"
    }

    private fun formatDocumentName(context: Context, uri: Uri, fallback: String): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return formatSafUriLabel(context, uri.toString()).ifBlank { fallback }
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            bytesWritten += len
        }
    }
}
