package com.example.data.synopsis

import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.common.model.DownloadConditions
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
}

/** Translation stays on device; Google's language models are downloaded once when needed. */
class OnDeviceSynopsisTranslator : SynopsisTranslator {
    override suspend fun toPortuguese(text: String, languageHint: String?): PortugueseText {
        val identifier = LanguageIdentification.getClient(LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.8f).build())
        val detected = try { identifier.identifyLanguage(text).awaitSynopsis() } finally { identifier.close() }
        if (detected == "pt") return PortugueseText(text, false)
        val source = TranslateLanguage.fromLanguageTag(detected.takeUnless { it == "und" } ?: languageHint.orEmpty())
            ?: throw IOException("Não foi possível identificar o idioma da sinopse.")
        if (source == TranslateLanguage.PORTUGUESE) return PortugueseText(text, false)
        val translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(source).setTargetLanguage(TranslateLanguage.PORTUGUESE).build())
        return try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitSynopsis()
            val translated = synopsisChunks(text).map { translator.translate(it).awaitSynopsis() }.joinToString("\n\n").trim()
            if (translated.isBlank() || (text.length > 40 && translated == text))
                throw IOException("A tradução para português não ficou disponível.")
            PortugueseText(translated, true)
        } finally { translator.close() }
    }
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
private suspend fun <T> Task<T>.awaitSynopsis(): T = suspendCancellableCoroutine { continuation ->
    val direct = java.util.concurrent.Executor { it.run() }
    addOnSuccessListener(direct) { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener(direct) { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener(direct) { if (continuation.isActive) continuation.resumeWithException(IOException("A preparação da tradução foi interrompida.")) }
}
