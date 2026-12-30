package com.example

import com.example.data.icons.APP_ICON_MODE_AUTO
import com.example.data.icons.AppIconOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AppIconManagerTest {
    private fun calendarOf(year: Int, month: Int, day: Int): Calendar = Calendar.getInstance().apply {
        set(year, month - 1, day, 12, 0, 0)
    }

    @Test
    fun `fixed special dates resolve to their matching icons`() {
        assertEquals(AppIconOption.NEW_YEAR, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 31)))
        assertEquals(AppIconOption.NEW_YEAR, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 1, 1)))
        assertEquals(AppIconOption.RPG_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 2, 24)))
        assertEquals(AppIconOption.RPG_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 7, 27)))
        assertEquals(AppIconOption.GM_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 3, 4)))
        assertEquals(AppIconOption.WOMENS_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 3, 8)))
        assertEquals(AppIconOption.BOOK_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 4, 23)))
        assertEquals(AppIconOption.STAR_WARS, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 5, 4)))
        assertEquals(AppIconOption.NERD_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 5, 25)))
        assertEquals(AppIconOption.FIRST_CHAT, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 6, 10)))
        assertEquals(AppIconOption.VALENTINES, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 6, 12)))
        assertEquals(AppIconOption.WEDDING, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 6, 19)))
        assertEquals(AppIconOption.WINTER, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 6, 21)))
        assertEquals(AppIconOption.FESTA_JUNINA, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 6, 24)))
        assertEquals(AppIconOption.WIFE_BIRTHDAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 7, 5)))
        assertEquals(AppIconOption.FRIENDS_DAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 7, 20)))
        assertEquals(AppIconOption.HUSBAND_BIRTHDAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 8, 27)))
        assertEquals(AppIconOption.HALLOWEEN, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 10, 31)))
        assertEquals(AppIconOption.CHRISTMAS, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 24)))
        assertEquals(AppIconOption.CHRISTMAS, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 25)))
    }

    @Test
    fun `movable holidays Carnival and Easter compute accurately across years`() {
        // 2026: Easter is April 5, Carnival Tuesday is Feb 17 (Sat Feb 14 - Tue Feb 17).
        assertEquals(4 to 5, AppIconOption.easterSunday(2026))
        assertEquals(AppIconOption.EASTER, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 4, 5)))
        assertEquals(AppIconOption.CARNIVAL, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 2, 14)))
        assertEquals(AppIconOption.CARNIVAL, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 2, 17)))
        assertEquals(AppIconOption.DEFAULT, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 2, 18)))

        // 2027: Easter is March 28, Carnival Tuesday is Feb 9.
        assertEquals(3 to 28, AppIconOption.easterSunday(2027))
        assertEquals(AppIconOption.EASTER, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 3, 28)))
        assertEquals(AppIconOption.CARNIVAL, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 2, 9)))
    }

    @Test
    fun `regular dates rotate through everyday icons and surprise with capybara`() {
        // 2026-12-30 is Wednesday (regular day)
        assertEquals(AppIconOption.DEFAULT, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 30), dailyRotationIndex = 0))
        assertEquals(AppIconOption.DAILY_READING, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 30), dailyRotationIndex = 1))
        assertEquals(AppIconOption.DAILY_BED, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 12, 30), dailyRotationIndex = 2))
        assertEquals(1, AppIconOption.nextDailyRotationIndex(0))
        assertEquals(2, AppIconOption.nextDailyRotationIndex(1))
        assertEquals(0, AppIconOption.nextDailyRotationIndex(2))

        // Regular Saturday 2027-01-02 -> everyday rotation
        assertEquals(AppIconOption.DAILY_READING, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 1, 2), dailyRotationIndex = 1))
        // Regular Sunday 2027-01-03 -> Capybara surprise day!
        assertEquals(AppIconOption.DAILY_CAPYBARA, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 1, 3), dailyRotationIndex = 0))
        // Day 14 (2027-01-14 Thursday, % 7 == 0) -> Capybara surprise day!
        assertEquals(AppIconOption.DAILY_CAPYBARA, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2027, 1, 14), dailyRotationIndex = 2))

        // Special holidays ALWAYS override Sunday capybara (Easter 2026-04-05 and Wife Birthday 2026-07-05 are Sundays)
        assertEquals(AppIconOption.EASTER, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 4, 5), dailyRotationIndex = 1))
        assertEquals(AppIconOption.WIFE_BIRTHDAY, AppIconOption.resolveForMode(APP_ICON_MODE_AUTO, calendarOf(2026, 7, 5), dailyRotationIndex = 2))

        // None of the everyday icons display an opening greeting
        AppIconOption.dailyOptions.forEach { option ->
            assertTrue("Daily icon ${option.id} should not be special", !option.isSpecialDay)
            assertNull("Daily icon ${option.id} should have no greeting", AppIconOption.greetingFor(option))
        }
        assertEquals(19, AppIconOption.specialOptions.size)
        assertEquals(4, AppIconOption.dailyOptions.size)
    }

    @Test
    fun `greetings exist for every special icon and personalize key dates`() {
        assertNull(AppIconOption.greetingFor(AppIconOption.DEFAULT))
        AppIconOption.specialOptions.forEach { option ->
            val greeting = AppIconOption.greetingFor(option)
            assertNotNull("Expected greeting for ${option.id}", greeting)
        }
        val rafael = AppIconOption.greetingFor(AppIconOption.HUSBAND_BIRTHDAY, calendarOf(2026, 8, 27))!!
        assertTrue(rafael.title.contains("Rafael"))
        assertTrue(rafael.message.contains("Muitas felicidades"))

        val patricia = AppIconOption.greetingFor(AppIconOption.WIFE_BIRTHDAY, calendarOf(2026, 7, 5))!!
        assertTrue(patricia.title.contains("Patricia"))
        assertTrue(patricia.message.contains("Muitas felicidades"))
        assertTrue(!patricia.title.contains("Patrícia"))
        assertTrue(!patricia.message.contains("Patrícia"))

        val gm = AppIconOption.greetingFor(AppIconOption.GM_DAY, calendarOf(2026, 3, 4))!!
        assertTrue(gm.message.contains("aventuras"))

        val womens = AppIconOption.greetingFor(AppIconOption.WOMENS_DAY, calendarOf(2026, 3, 8))!!
        assertTrue(womens.title.contains("Patricia"))

        val gygax = AppIconOption.greetingFor(AppIconOption.RPG_DAY, calendarOf(2026, 7, 27))!!
        assertEquals("27/07", gygax.badge)
        assertTrue(gygax.message.contains("Gygax"))

        val nye = AppIconOption.greetingFor(AppIconOption.NEW_YEAR, calendarOf(2026, 12, 31))!!
        assertEquals("31/12", nye.badge)
        assertTrue(nye.message.contains("virada"))
        assertTrue(nye.message.contains("Rafael") && nye.message.contains("Patricia"))

        val xmas = AppIconOption.greetingFor(AppIconOption.CHRISTMAS, calendarOf(2026, 12, 25))!!
        assertEquals("25/12", xmas.badge)
    }

    @Test
    fun `special greeting displays up to 3 openings per day and resets on new key`() {
        val key = AppIconOption.greetingKey(AppIconOption.WIFE_BIRTHDAY, calendarOf(2026, 7, 5))
        assertEquals("2026-07-05|wife_birthday", key)

        assertTrue(AppIconOption.shouldShowGreeting(null, 0, key))
        assertEquals(1, AppIconOption.nextGreetingCount(null, 0, key))

        assertTrue(AppIconOption.shouldShowGreeting(key, 1, key))
        assertEquals(2, AppIconOption.nextGreetingCount(key, 1, key))

        assertTrue(AppIconOption.shouldShowGreeting(key, 2, key))
        assertEquals(3, AppIconOption.nextGreetingCount(key, 2, key))

        assertTrue(!AppIconOption.shouldShowGreeting(key, 3, key))

        val nextIconKey = AppIconOption.greetingKey(AppIconOption.RPG_DAY, calendarOf(2026, 7, 5))
        assertTrue(AppIconOption.shouldShowGreeting(key, 3, nextIconKey))
        assertEquals(1, AppIconOption.nextGreetingCount(key, 3, nextIconKey))
    }

    @Test
    fun `aliasClassName uses manifest namespace distinct from applicationId`() {
        val aliasClass = com.example.data.icons.AppIconManager.aliasClassName(AppIconOption.CHRISTMAS)
        assertEquals("com.example.LauncherChristmas", aliasClass)
        assertTrue(!aliasClass.startsWith("com.aistudio.mangareader.kmvpxz"))
        assertEquals("com.example.LauncherDailyReading", com.example.data.icons.AppIconManager.aliasClassName(AppIconOption.DAILY_READING))
        assertEquals("com.example.LauncherDailyBed", com.example.data.icons.AppIconManager.aliasClassName(AppIconOption.DAILY_BED))
        assertEquals("com.example.LauncherDailyCapybara", com.example.data.icons.AppIconManager.aliasClassName(AppIconOption.DAILY_CAPYBARA))
    }

    @Test
    fun `suppressNextSync suppresses only the next automatic icon sync`() {
        com.example.data.icons.AppIconManager.suppressNextSync(windowMs = 60_000L)
        assertTrue(com.example.data.icons.AppIconManager.consumeSuppressedSync())
        assertTrue(!com.example.data.icons.AppIconManager.consumeSuppressedSync())
    }
}
