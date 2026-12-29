package com.example

import com.example.source.MangaModel
import com.example.ui.screens.groupSearchResultsByWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultGroupingTest {

    @Test
    fun `groups same work across sources using alternative titles and spacing`() {
        val mangadex = MangaModel(
            url = "https://mangadex.org/title/1",
            id = "md-1",
            title = "Kekkon Suru tte, Hontou desu ka: 365 Days To The Wedding",
            coverUrl = "",
            sourceId = "mangadex",
            alternativeTitles = listOf("365 Days to the Wedding", "Kekkon Suru tte, Hontou desu ka?")
        )
        val mangaflix = MangaModel(
            url = "https://mangaflix.net/br/manga/1",
            id = "mf-1",
            title = "Kekkon Surutte, Hontou desu ka?",
            coverUrl = "",
            sourceId = "mangaflix"
        )
        val atsumaru = MangaModel(
            url = "https://atsu.moe/manga/1",
            id = "at-1",
            title = "365 Days to the Wedding",
            coverUrl = "",
            sourceId = "atsumaru"
        )

        val groups = groupSearchResultsByWork(listOf(mangadex, mangaflix, atsumaru))
        assertEquals(1, groups.size)
        assertEquals(3, groups.first().sourceCount)
        assertTrue(groups.first().items.map { it.sourceId }.containsAll(listOf("mangadex", "mangaflix", "atsumaru")))
    }

    @Test
    fun `keeps colored and standard editions in separate groups`() {
        val standardDex = MangaModel(url = "u1", id = "1", title = "Dragon Ball", coverUrl = "", sourceId = "mangadex")
        val standardFlix = MangaModel(url = "u2", id = "2", title = "Dragon Ball", coverUrl = "", sourceId = "mangaflix")
        val standardDash = MangaModel(url = "u3", id = "3", title = "Dragon Ball", coverUrl = "", sourceId = "mangadash")
        val coloredDash = MangaModel(url = "u4", id = "4", title = "Dragon Ball Colorido", coverUrl = "", sourceId = "mangadash")

        val groups = groupSearchResultsByWork(listOf(standardDex, standardFlix, standardDash, coloredDash))
        assertEquals(2, groups.size)
        assertEquals(3, groups[0].sourceCount)
        assertEquals(1, groups[1].sourceCount)
        assertEquals("Dragon Ball Colorido", groups[1].displayTitle)
    }
}
