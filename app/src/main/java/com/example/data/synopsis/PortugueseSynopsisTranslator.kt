package com.example.data.synopsis

import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PortugueseText(val text: String, val translated: Boolean)
fun interface SynopsisTranslator {
    suspend fun toPortuguese(text: String, languageHint: String?): PortugueseText
    suspend fun originalPortuguese(text: String): PortugueseText? = null
}

/** Model downloads are explicit, managed by TranslationModelDownloadWorker. */
class OnDeviceSynopsisTranslator internal constructor(
    private val detect: suspend (String) -> String = ::identifySynopsisLanguage,
    private val models: TranslationModelBackend = MlKitTranslationModels(),
    private val translateEnglish: suspend (String) -> String = ::translateEnglishLocally
) : SynopsisTranslator {
    override suspend fun originalPortuguese(text: String): PortugueseText? =
        if (detect(text) == "pt") PortugueseText(text, false) else null

    override suspend fun toPortuguese(text: String, languageHint: String?): PortugueseText {
        val detected = detect(text)
        val source = TranslateLanguage.fromLanguageTag(detected.takeUnless { it == "und" } ?: languageHint.orEmpty())
            ?: throw IOException("Não foi possível identificar o idioma da sinopse.")
        if (source == TranslateLanguage.PORTUGUESE) return PortugueseText(text, false)
        if (source != TranslateLanguage.ENGLISH) throw IOException("A tradução automática está disponível apenas de inglês para português.")
        if (!models.isReady()) throw TranslationModelRequiredException()
        val translated = translateEnglish(text).trim()
        if (translated.isBlank() || (text.length > 40 && translated == text))
            throw IOException("A tradução para português não ficou disponível.")
        return PortugueseText(translated, true)
    }
}
private suspend fun identifySynopsisLanguage(text: String): String {
    val identifier = LanguageIdentification.getClient(LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.8f).build())
    return try { identifier.identifyLanguage(text).awaitSynopsis() } finally { identifier.close() }
}
private suspend fun translateEnglishLocally(text: String): String {
    val translator = Translation.getClient(TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.PORTUGUESE).build())
    return try { synopsisChunks(text).map { translator.translate(it).awaitSynopsis() }.joinToString("\n\n") }
    finally { translator.close() }
}

/** Bound inference size without dropping words or truncating a long synopsis. */
internal fun synopsisChunks(text: String, maxLength: Int = 1200): List<String> {
    val chunks = mutableListOf<String>()
    var remaining = text.trim()
    while (remaining.length > maxLength) {
        val boundary = remaining.lastIndexOfAny(charArrayOf(' ', '\n'), maxLength).takeIf { it > maxLength / 2 } ?: maxLength
        chunks += remaining.substring(0, boundary).trim()
        remaining = remaining.substring(boundary).trim()
    }
    if (remaining.isNotBlank()) chunks += remaining
    return chunks
}
internal suspend fun <T> Task<T>.awaitSynopsis(): T = suspendCancellableCoroutine { continuation ->
    val direct = java.util.concurrent.Executor { it.run() }
    addOnSuccessListener(direct) { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener(direct) { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener(direct) { if (continuation.isActive) continuation.resumeWithException(IOException("A preparação da tradução foi interrompida.")) }
}
