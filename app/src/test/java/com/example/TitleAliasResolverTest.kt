package com.example

import com.example.source.ResolvedTitleGroup
import com.example.source.TitleAliasResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TitleAliasResolverTest {

    @Test
    fun `parses AniList aliases including romaji english native and synonyms`() {
        val json = """
            {
              "data": {
                "Page": {
                  "media": [
                    {
                      "title": {
                        "romaji": "Kekkon Suru tte, Hontou desu ka: 365 Days To The Wedding",
                        "english": "365 Days to the Wedding",
                        "native": "結婚するって、本当ですか 365 Days To The Wedding"
                      },
                      "synonyms": ["Are You Really Getting Married?", "결혼한다는 게, 정말인가요"]
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val groups = TitleAliasResolver.parseAniListAliasResponse(json)
        assertEquals(1, groups.size)
        val group = groups.first()
        assertTrue(group.matches("Kekkon Surutte, Hontou desu ka?"))
        assertTrue(group.matches("365 Days to the Wedding"))
        assertFalse(group.matches("Day by Day"))

        val candidates = group.searchCandidates("365 Days to Wedding")
        assertTrue(candidates.any { it.contains("Kekkon", ignoreCase = true) || it.contains("Married", ignoreCase = true) })
        assertTrue(candidates.none { it.contains("結婚") || it.contains("결혼") })
    }

    @Test
    fun `merges Kitsu and AniList groups and caches results`() = runBlocking {
        var kitsuCalls = 0
        var anilistCalls = 0
        val resolver = TitleAliasResolver(
            kitsuLookup = {
                kitsuCalls++
                listOf(
                    ResolvedTitleGroup(
                        listOf("365 Days to the Wedding", "Kekkon Surutte, Hontou desu ka?")
                    )
                )
            },
            anilistLookup = {
                anilistCalls++
                listOf(
                    ResolvedTitleGroup(
                        listOf("365 Days to the Wedding", "Map for The Wedding")
                    )
                )
            }
        )

        val first = resolver.resolve("365 Days to Wedding")
        val second = resolver.resolve("  365 days to wedding ")

        assertEquals(1, first.size)
        assertTrue(first.first().matches("Kekkon Surutte, Hontou desu ka?"))
        assertTrue(first.first().matches("Map for The Wedding"))
        assertEquals(first, second)
        assertEquals(1, kitsuCalls)
        assertEquals(1, anilistCalls)
    }
}
