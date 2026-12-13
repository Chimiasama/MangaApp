package com.example.data.synopsis

import androidx.work.WorkInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TranslationModelsTest {
    private class Models(var ready: Boolean = false, val succeeds: Boolean = true) : TranslationModelBackend {
        var downloads = 0
        override suspend fun isReady() = ready
        override suspend fun download() { downloads++; if (succeeds) ready = true }
    }
    @Test fun `missing models require explicit action and never download during synopsis translation`() = runBlocking {
        val models = Models()
        val translator = OnDeviceSynopsisTranslator(detect = { "en" }, models = models, translateEnglish = { fail("Must not translate yet"); "" })
        try { translator.toPortuguese("A story about a young apothecary.", "en"); fail("Missing model should be reported") }
        catch (_: TranslationModelRequiredException) { }
        assertEquals(0, models.downloads)
    }
    @Test fun `download verifies readiness and is skipped when already installed`() = runBlocking {
        val models = Models()
        prepareTranslationModels(models); assertEquals(1, models.downloads); assertTrue(models.ready)
        prepareTranslationModels(models); assertEquals(1, models.downloads)
    }
    @Test fun `a completed download without available files cannot report success`() = runBlocking {
        val models = Models(succeeds = false)
        try { prepareTranslationModels(models); fail("Readiness must be checked") } catch (_: IOException) { }
        assertEquals(1, models.downloads); assertFalse(models.ready)
    }
    @Test fun `Portuguese needs neither model nor translation and English reuses installed model`() = runBlocking {
        val models = Models()
        val native = OnDeviceSynopsisTranslator(detect = { "pt" }, models = models, translateEnglish = { fail("Portuguese must be preserved"); "" })
        assertEquals(PortugueseText("Uma história.", false), native.toPortuguese("Uma história.", null))
        assertEquals(PortugueseText("Uma história.", false), native.originalPortuguese("Uma história."))
        assertEquals(0, models.downloads)
        models.ready = true
        val english = OnDeviceSynopsisTranslator(detect = { "en" }, models = models, translateEnglish = { "Uma história." })
        assertEquals(PortugueseText("Uma história.", true), english.toPortuguese("A story.", "en"))
        assertEquals(0, models.downloads)
    }
    @Test fun `other languages do not start unwanted model downloads`() = runBlocking {
        val models = Models(true)
        val translator = OnDeviceSynopsisTranslator(detect = { "es" }, models = models, translateEnglish = { fail("English only"); "" })
        try { translator.toPortuguese("Una historia.", null); fail("Unsupported language") } catch (_: IOException) { }
        assertEquals(0, models.downloads)
    }
    @Test fun `UI distinguishes waiting downloading ready and retryable failure including after process restart`() {
        assertEquals(TranslationModelStatus.MISSING, translationModelState(false, emptyList()).status)
        assertEquals(TranslationModelStatus.WAITING, translationModelState(false, listOf(WorkInfo.State.ENQUEUED)).status)
        assertEquals(TranslationModelStatus.DOWNLOADING, translationModelState(false, listOf(WorkInfo.State.RUNNING)).status)
        assertEquals(TranslationModelStatus.FAILED, translationModelState(false, listOf(WorkInfo.State.FAILED)).status)
        assertEquals(TranslationModelStatus.READY, translationModelState(true, emptyList()).status)
        assertEquals(TranslationModelStatus.READY, translationModelState(true, listOf(WorkInfo.State.FAILED)).status)
        assertEquals(TranslationModelStatus.WAITING, translationModelState(false, listOf(WorkInfo.State.FAILED, WorkInfo.State.ENQUEUED)).status)
        assertEquals(TranslationModelStatus.MISSING, translationModelState(false, listOf(WorkInfo.State.SUCCEEDED)).status)
    }
}
