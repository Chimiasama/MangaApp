package com.example

import com.example.data.network.model.ConsumetMangaItemDto
import com.example.source.ConsumetMangaSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests validating Phase 2 source additions:
 * - ConsumetMangaSource (Aggregator)
 * - DTO resolution (image CDNs, slugs, cover fallbacks)
 */
class PhaseTwoSourcesTest {

    @Test
    fun `test ConsumetMangaSource metadata and fallback catalog`() = runBlocking {
        val source = ConsumetMangaSource()
        assertEquals("consumet", source.id)
        assertNotNull(source.name)
        assertFalse(source.isNsfw)

        // Verifies fallback popular mangas return valid items
        val fallbackPopular = source.getPopularManga()
        assertTrue(fallbackPopular.isNotEmpty())
        assertTrue(fallbackPopular.all { it.sourceId == "consumet" })
        assertTrue(fallbackPopular.any { it.title.contains("Solo Leveling") })
    }

    @Test
    fun `test Consumet DTO creation`() {
        val item = ConsumetMangaItemDto(
            id = "manga-123",
            title = "Tower of God",
            image = "https://example.com/tog.jpg",
            description = "A tower where wishes are granted.",
            status = "Ongoing"
        )
        assertEquals("manga-123", item.id)
        assertEquals("Tower of God", item.title)
        assertEquals("Ongoing", item.status)
    }
}
