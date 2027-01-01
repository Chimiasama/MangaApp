package com.example.data.synopsis

import com.example.data.network.JikanApiService
import com.example.data.network.model.*
import com.example.source.MangaModel
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SynopsisTest {
    @get:Rule val files = TemporaryFolder()
    private val manga = MangaModel("/obra", "1", "Kusuriya no Hitorigoto", "", sourceId = "mangadash", year = 2017)
    private class Api(var values: List<JikanMangaDataDto> = emptyList()) : JikanApiService {
        var searches = 0; var ids = mutableListOf<Int>(); var fail = false
        override suspend fun searchManga(query: String, limit: Int): JikanSearchMangaResponse {
            searches++; if (fail) throw IOException("offline"); return JikanSearchMangaResponse(values)
        }
        override suspend fun getManga(malId: Int): JikanMangaDetailsResponse {
            ids += malId; return JikanMangaDetailsResponse(values.singleOrNull { it.malId == malId })
        }
        override suspend fun getRecommendations(malId: Int) = JikanRecommendationsResponse()
    }
    private fun repo(api: Api, translator: SynopsisTranslator, cache: SynopsisCache = MemorySynopsisCache()) =
        MangaSynopsisRepository(api, translator, cache, details = { it }, sourceName = { "Fonte teste" }, externalSynopsisLookup = { null })

    @Test fun `MAL id wins over ambiguous name and Portuguese translation is cached across sources`() = runBlocking {
        val api = Api(listOf(JikanMangaDataDto(107562, title = manga.title, synopsis = "An apothecary solves mysteries.")))
        var translations = 0
        val repository = repo(api, SynopsisTranslator { text, hint ->
            assertEquals("en", hint); assertTrue(text.contains("apothecary")); translations++
            PortugueseText("Uma apotecária resolve mistérios.", true)
        })
        val first = repository.load(manga.copy(malId = 107562))
        assertEquals("MyAnimeList", first.origin)
        assertEquals("Uma apotecária resolve mistérios.", first.text)
        assertTrue(first.translated)
        assertEquals(first, repository.load(manga.copy(url = "/outra", sourceId = "mangadex", malId = 107562)))
        assertEquals(listOf(107562), api.ids); assertEquals(0, api.searches); assertEquals(1, translations)
    }
    @Test fun `original Portuguese is returned before contacting MAL or needing a model`() = runBlocking {
        val api = Api().apply { fail = true }
        val translator = object : SynopsisTranslator {
            override suspend fun originalPortuguese(text: String) = PortugueseText(text, false)
            override suspend fun toPortuguese(text: String, languageHint: String?): PortugueseText = error("Should use original")
        }
        val result = repo(api, translator).load(manga.copy(description = "Uma apotecária resolve mistérios."))
        assertEquals("Uma apotecária resolve mistérios.", result.text)
        assertFalse(result.translated); assertEquals(0, api.searches)
    }
    @Test fun `missing English model is preserved when MAL has a synopsis but provider has none`() = runBlocking {
        val api = Api(listOf(JikanMangaDataDto(1, title = manga.title, synopsis = "An English synopsis.")))
        try { repo(api, SynopsisTranslator { _, _ -> throw TranslationModelRequiredException() }).load(manga)
            fail("Must offer model download")
        } catch (_: TranslationModelRequiredException) { }
    }
    @Test fun `aliases match manga but never similar titles or a novel`() {
        val alias = JikanMangaDataDto(1, title = "Another name", titleEnglish = "The Apothecary Diaries", type = "Manga")
        val work = manga.copy(alternativeTitles = listOf("The Apothecary Diaries"))
        assertEquals(alias, selectMalSynopsis(work, listOf(alias, alias.copy(malId = 2, type = "Novel"))))
        assertNull(selectMalSynopsis(manga, listOf(alias.copy(title = "Kusuriya no Hitorigoto Gaiden"))))
    }
    @Test fun `ambiguous adaptations need a unique matching publication year`() {
        val a = JikanMangaDataDto(1, title = manga.title, published = JikanPublishedDto("2017-05-25"))
        val b = a.copy(malId = 2, published = JikanPublishedDto("2018-01-01"))
        assertEquals(a, selectMalSynopsis(manga, listOf(a,b)))
        assertNull(selectMalSynopsis(manga.copy(year = null), listOf(a,b)))
        assertNull(selectMalSynopsis(manga, listOf(a,b.copy(published = a.published))))
    }
    @Test fun `API failure falls back to provider Portuguese and credits the real source`() = runBlocking {
        val api = Api().apply { fail = true }
        val result = repo(api, SynopsisTranslator { text, hint -> assertNull(hint); PortugueseText(text, false) })
            .load(manga.copy(description = "Uma apotecária resolve mistérios."))
        assertEquals("Fonte teste", result.origin); assertFalse(result.translated)
        assertEquals("Uma apotecária resolve mistérios.", result.text)
    }
    @Test fun `failed translation cannot return or cache foreign text`() = runBlocking {
        val api = Api(listOf(JikanMangaDataDto(1, title = manga.title, synopsis = "English synopsis.")))
        val cache = MemorySynopsisCache()
        try {
            repo(api, SynopsisTranslator { _, _ -> throw IOException("model unavailable") }, cache)
                .load(manga.copy(description = "English provider description."))
            fail("Should not return untranslated content")
        } catch (_: IOException) { }
        assertNull(cache.get("${manga.sourceId}:${manga.url}")); assertNull(cache.get("mal:1"))
    }
    @Test fun `persistent cache survives repository recreation and rejects corruption foreign language and expired values`() {
        val directory = files.newFolder()
        val result = PortugueseSynopsis("Uma história em português.", "MyAnimeList", true, 1)
        FileSynopsisCache(directory).put("key", result)
        assertEquals(result, FileSynopsisCache(directory).get("key"))
        val file = directory.listFiles()!!.single()
        val original = file.readText()
        file.writeText(original.replace("\"language\":\"pt\"", "\"language\":\"en\""))
        assertNull(FileSynopsisCache(directory).get("key"))
        file.writeText(original.replace(Regex("\"savedAt\":\\d+"), "\"savedAt\":1"))
        assertNull(FileSynopsisCache(directory).get("key"))
        file.writeText("{broken")
        assertNull(FileSynopsisCache(directory).get("key"))
    }
    @Test fun `cancelling translation never saves a late result`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val api = Api(listOf(JikanMangaDataDto(1, title = manga.title, synopsis = "English synopsis.")))
        val cache = MemorySynopsisCache()
        val repository = repo(api, SynopsisTranslator { _, _ ->
            withContext(NonCancellable) {
                started.complete(Unit); release.await(); PortugueseText("Uma sinopse.", true)
            }
        }, cache)
        val job = launch { repository.load(manga) }
        started.await(); job.cancel(); release.complete(Unit); job.join()
        assertNull(cache.get("${manga.sourceId}:${manga.url}")); assertNull(cache.get("mal:1"))
    }
    @Test fun `MangaDex nullable links and aliases preserve MAL identity without breaking covers`() {
        val json = """{"id":"id","attributes":{"title":{"en":"The Apothecary Diaries"},"altTitles":[{"ja-ro":"Kusuriya no Hitorigoto"}],"links":{"mal":"107562","al":null}}}"""
        val dto = com.example.data.network.RetrofitClient.moshi.adapter(MangaDexMangaDto::class.java).fromJson(json)!!
        val mapped = com.example.data.mapping.MangaDexMapper.toMangaModel(dto)
        assertEquals(107562, mapped.malId)
        assertTrue(mapped.alternativeTitles.contains("Kusuriya no Hitorigoto"))
    }
    @Test fun `long translation chunks preserve every word and clean MAL attribution`() {
        val text = (1..1500).joinToString(" ") { "palavra$it" }
        val chunks = synopsisChunks(text)
        assertTrue(chunks.all { it.length <= 1200 }); assertEquals(text, chunks.joinToString(" "))
        assertEquals("Uma história.\nOutra linha.", cleanSynopsis("Uma história.<br>Outra linha. [Written by MAL Rewrite]"))
        assertEquals("", cleanSynopsis("Sem descrição disponível."))
    }
}
