package com.example

import com.example.source.CatalogFilters
import com.example.source.IncludeMode
import com.example.source.MangaflixSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class MangaflixSourceTest {

    private val sampleBrowseHtml = """
        <!DOCTYPE html>
        <html>
        <head><title>MangaFlix - Ler Mangás Online</title></head>
        <body>
        <div class="embla__container">
            <a href="/br/manga/651467d51a137ff269d69510">
                <div class="group">
                    <img alt="Poster do Manga Kill the Hero" src="https://static.mangaflix.net/up/kill_hero.jpg" />
                    <span class="text-white font-bold text-center mt-2">Kill the Hero</span>
                    <p class="line-clamp-4 text-sm text-gray-100">Um dia, o mundo se transformou em um jogo.</p>
                </div>
            </a>
            <a href="/br/manga/6514bc051a137ff2696da8b5">
                <div class="group">
                    <img alt="Poster do Manga To Not Die" data-src="https://static.mangaflix.net/up/to_not_die.jpg" />
                    <span class="text-white font-bold text-center mt-2">To Not Die</span>
                    <p class="line-clamp-4 text-sm text-gray-100">Im Dajun é um estudante que sofre bullying.</p>
                </div>
            </a>
        </div>
        </body>
        </html>
    """.trimIndent()

    private val sampleSearchJson = """
        {
          "status": 200,
          "data": {
            "works": [
              {
                "_id": "680fb247e6863af3d923b4fd",
                "name": "Imperador Solo",
                "description": "Traído por sua guilda e derrotado...",
                "poster": {
                  "default_url": "https://static.mangaflix.net/up/solo_emperor.jpg"
                },
                "genres": ["6511e95bae08773cd411c21c"]
              }
            ]
          }
        }
    """.trimIndent()

    private val sampleMangaDetailJson = """
        {
          "data": {
            "_id": "651467d51a137ff269d69510",
            "name": "Kill the Hero",
            "description": "Um dia, o mundo se transformou em um jogo...",
            "poster": {
              "default_url": "https://static.mangaflix.net/up/kill_hero.jpg"
            },
            "genres": [
              { "_id": "g1", "name": "Ação" },
              { "_id": "g2", "name": "Aventura" },
              { "_id": "g3", "name": "Sobrenatural" }
            ],
            "chapters": [
              {
                "_id": "ch_1",
                "number": "1",
                "date": "2024-01-01",
                "owners": [{ "name": "ScanA" }]
              },
              {
                "_id": "ch_2",
                "number": "2",
                "date": "2024-01-08",
                "owners": [{ "name": "ScanB" }]
              }
            ]
          }
        }
    """.trimIndent()

    private val sampleChapterPagesJson = """
        {
          "data": {
            "_id": "ch_1",
            "images": [
              {
                "_id": "img_2",
                "default_url": "https://static.mangaflix.net/pages/p02.jpg",
                "order": 2
              },
              {
                "_id": "img_1",
                "default_url": "https://static.mangaflix.net/pages/p01.jpg",
                "order": 1
              }
            ]
          }
        }
    """.trimIndent()

    @Test
    fun `getPopularManga parses catalog cards correctly`() = runBlocking {
        val calls = mutableListOf<String>()
        val source = MangaflixSource(fetch = { url ->
            calls.add(url)
            sampleBrowseHtml
        })

        val mangas = source.getPopularManga("pt-br")
        assertEquals(2, mangas.size)

        val first = mangas[0]
        assertEquals("Kill the Hero", first.title)
        assertEquals("https://mangaflix.net/br/manga/651467d51a137ff269d69510", first.url)
        assertEquals("mangaflix:651467d51a137ff269d69510", first.id)
        assertEquals("https://static.mangaflix.net/up/kill_hero.jpg", first.coverUrl)
        assertEquals("mangaflix", first.sourceId)
        assertFalse(first.isNsfw)

        val second = mangas[1]
        assertEquals("To Not Die", second.title)
        assertEquals("https://static.mangaflix.net/up/to_not_die.jpg", second.coverUrl)

        // Languages other than pt-br return empty list
        assertTrue(source.getPopularManga("ja").isEmpty())
    }

    @Test
    fun `searchManga queries API and returns parsed works`() = runBlocking {
        val calls = mutableListOf<String>()
        val source = MangaflixSource(fetch = { url ->
            calls.add(url)
            sampleSearchJson
        })

        val results = source.searchManga("Imperador", "pt-br")
        assertEquals(1, results.size)
        assertTrue(calls.first().contains("api.mangaflix.net/v1/search/mangas?query=Imperador"))

        val manga = results[0]
        assertEquals("Imperador Solo", manga.title)
        assertEquals("mangaflix", manga.sourceId)
        assertEquals("https://static.mangaflix.net/up/solo_emperor.jpg", manga.coverUrl)
        assertFalse(manga.isNsfw)
    }

    @Test
    fun `getMangaDetails parses detail response with genres`() = runBlocking {
        val source = MangaflixSource(fetch = { sampleMangaDetailJson })
        val details = source.getMangaDetails("https://mangaflix.net/br/manga/651467d51a137ff269d69510")

        assertEquals("Kill the Hero", details.title)
        assertEquals("mangaflix", details.sourceId)
        assertEquals(listOf("Ação", "Aventura", "Sobrenatural"), details.genres)
        assertEquals("https://static.mangaflix.net/up/kill_hero.jpg", details.coverUrl)
        assertFalse(details.isNsfw)
    }

    @Test
    fun `getChapters extracts chapters and sorts them descending by number`() = runBlocking {
        val source = MangaflixSource(fetch = { sampleMangaDetailJson })
        val chapters = source.getChapters("https://mangaflix.net/br/manga/651467d51a137ff269d69510", "pt-br")

        assertEquals(2, chapters.size)
        // Chapter 2 comes first due to descending sort
        assertEquals(2.0f, chapters[0].chapterNumber)
        assertEquals("Capítulo 2 - ScanB", chapters[0].title)
        assertEquals("pt-br", chapters[0].language)

        assertEquals(1.0f, chapters[1].chapterNumber)
        assertEquals("Capítulo 1 - ScanA", chapters[1].title)
    }

    @Test
    fun `getPages extracts and orders images by order attribute`() = runBlocking {
        val calls = mutableListOf<String>()
        val source = MangaflixSource(fetch = { url ->
            calls.add(url)
            sampleChapterPagesJson
        })

        val pages = source.getPages("https://api.mangaflix.net/v1/chapters/ch_1?selected_language=pt-br")
        assertEquals(2, pages.size)
        assertEquals("https://static.mangaflix.net/pages/p01.jpg", pages[0])
        assertEquals("https://static.mangaflix.net/pages/p02.jpg", pages[1])
        assertTrue(calls.first().contains("/v1/chapters/ch_1"))
    }

    @Test
    fun `detects Cloudflare WAF block and throws descriptive exception`() = runBlocking {
        val source = MangaflixSource(fetch = {
            "<html><head><title>Just a moment...</title></head><body>Verify you are human</body></html>"
        })

        try {
            source.getPopularManga("pt-br")
            fail("Should throw on Cloudflare block")
        } catch (e: IOException) {
            assertTrue(e.message?.contains("WAF") == true || e.message?.contains("verificação") == true)
        }
    }

    @Test
    fun `searchManga excludes novels and getChapters skips missing chapters`() = runBlocking {
        val searchJson = """
            {"data":{"works":[
              {"_id":"m1","name":"Solo Leveling","poster":{"default_url":"https://static.mangaflix.net/a.jpg"}},
              {"_id":"n1","name":"Solo Leveling (Novel)","poster":{"default_url":"https://static.mangaflix.net/b.jpg"}}
            ]}}
        """.trimIndent()
        val detailJson = """
            {"data":{"_id":"m1","name":"Solo Leveling","chapters":[
              {"_id":"c_missing","number":"3","pages_integrity_status":"missing","number_of_pages":28,"number_of_complete_pages":0},
              {"_id":"c_zero","number":"2","number_of_pages":10,"number_of_complete_pages":0},
              {"_id":"c_ok","number":"1","pages_integrity_status":"full","number_of_pages":15,"number_of_complete_pages":15}
            ]}}
        """.trimIndent()
        val source = MangaflixSource(fetch = { url -> if (url.contains("/search/")) searchJson else detailJson })
        val works = source.searchManga("Solo", "pt-br")
        assertEquals(listOf("Solo Leveling"), works.map { it.title })
        val chapters = source.getChapters("https://mangaflix.net/br/manga/m1", "pt-br")
        assertEquals(listOf("mangaflix_c_ok"), chapters.map { it.id })
    }

    @Test
    fun `getPopularManga skips featured badge and rank numbers in live browse markup`() = runBlocking {
        val liveHtml = """
            <a href="/br/manga/683f124e18d40db47ed58975">
              <span class="text-xs font-bold uppercase">Em destaque</span>
              <h2 class="mt-2 line-clamp-3 font-bold">Invocador de Demônios do Abismo</h2>
            </a>
            <a href="/br/manga/6513a5c4d0e2acdd1e1ab741">
              <span aria-hidden="true" class="font-bold tabular-nums">1</span>
              <span class="mt-2.5 line-clamp-2 font-bold">Martial Peak</span>
            </a>
        """.trimIndent()
        val source = MangaflixSource(fetch = { liveHtml })
        val items = source.getPopularManga("pt-br")
        assertEquals(listOf("Invocador de Demônios do Abismo", "Martial Peak"), items.map { it.title })
    }

    @Test
    fun `getFilteredCatalog fetches genre endpoint natively, caches genres, skips adults, and picks canonical id`() = runBlocking {
        val calls = mutableListOf<String>()
        val genresJson = """
            {"data":[
              {"_id":"686c1ef3a5d3434ba7f1a012","name":"Terror","adult":false},
              {"_id":"6511e963ae08773cd411c2ac","name":"Horror","adult":false},
              {"_id":"6511e960ae08773cd411c271","name":"Drama","adult":false},
              {"_id":"6511e960ae08773cd411c280","name":"Romance","adult":false},
              {"_id":"651216e7ae08773cd4da63c6","name":"Gastronomia","adult":false},
              {"_id":"686c08a1a5d3434ba7f0afb5","name":"Zumbi","adult":false}
            ]}
        """.trimIndent()
        val dramaJson = """
            {"data":[
              {"_id":"m1","name":"Obra Drama","is_adult":false,"poster":{"default_url":"https://static.mangaflix.net/d.jpg"},"genres":[{"name":"Drama"}]},
              {"_id":"m2","name":"Obra Drama Romance","is_adult":false,"poster":{"default_url":"https://static.mangaflix.net/dr.jpg"},"genres":[{"name":"Drama"},{"name":"Romance"}]},
              {"_id":"m3","name":"Obra Adulta","is_adult":true,"poster":{"default_url":"https://static.mangaflix.net/a.jpg"},"genres":[{"name":"Drama"}]}
            ]}
        """.trimIndent()
        val horrorJson = """
            {"data":[
              {"_id":"h1","name":"Obra Terror","is_adult":false,"poster":{"default_url":"https://static.mangaflix.net/h.jpg"},"genres":[{"name":"Horror"}]}
            ]}
        """.trimIndent()
        val source = MangaflixSource(fetch = { url ->
            calls += url
            when {
                url.contains("/v1/genres?") -> genresJson
                url.contains("/v1/genres/6511e960ae08773cd411c271/mangas") -> dramaJson
                url.contains("/v1/genres/6511e963ae08773cd411c2ac/mangas") -> horrorJson
                else -> """{"data":[]}"""
            }
        })

        assertTrue(source.supportsNativeCatalogFiltering)
        val drama = source.getFilteredCatalog("", "pt-br", "all", CatalogFilters(included = setOf("genre:drama")))
        assertEquals(listOf("Obra Drama", "Obra Drama Romance"), drama.map { it.title })
        assertEquals(listOf("Drama", "Romance"), drama[1].genres)

        // Second query reuses cached /v1/genres and prefers canonical 6511... ID for Horror/Terror
        val horror = source.getFilteredCatalog("", "pt-br", "all", CatalogFilters(included = setOf("genre:horror")))
        assertEquals(listOf("Obra Terror"), horror.map { it.title })
        assertEquals(1, calls.count { it.contains("/v1/genres?") })

        // Combined ALL filters intersect locally using returned genres
        val dramaRomance = source.getFilteredCatalog(
            "", "pt-br", "all",
            CatalogFilters(included = setOf("genre:drama", "genre:romance"), includeMode = IncludeMode.ALL)
        )
        assertEquals(listOf("Obra Drama Romance"), dramaRomance.map { it.title })

        // Portuguese synonyms map properly (Gastronomia -> theme:cooking, Zumbi -> theme:zombies)
        assertEquals(null, source.unsupportedFilterMessage(CatalogFilters(included = setOf("theme:cooking")), "pt-br"))
        assertEquals(null, source.unsupportedFilterMessage(CatalogFilters(included = setOf("theme:zombies")), "pt-br"))

        // Unsupported categories return empty list and clear explanation
        val joseiFilter = CatalogFilters(included = setOf("public:josei"))
        assertTrue(source.getFilteredCatalog("", "pt-br", "all", joseiFilter).isEmpty())
        assertTrue(source.unsupportedFilterMessage(joseiFilter, "pt-br")?.contains("Josei") == true)

        val statusFilter = CatalogFilters(included = setOf("status:completed"))
        assertTrue(source.getFilteredCatalog("", "pt-br", "all", statusFilter).isEmpty())
        assertTrue(source.unsupportedFilterMessage(statusFilter, "pt-br")?.contains("Concluído") == true)

        val exclusionOnly = CatalogFilters(excluded = setOf("genre:horror"))
        assertTrue(source.getFilteredCatalog("", "pt-br", "all", exclusionOnly).isEmpty())
        assertTrue(source.unsupportedFilterMessage(exclusionOnly, "pt-br")?.contains("pelo menos um gênero") == true)
    }
}
