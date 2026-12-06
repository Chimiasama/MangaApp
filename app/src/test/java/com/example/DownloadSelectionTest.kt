package com.example

import com.example.data.download.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [36], application = android.app.Application::class)
class DownloadSelectionTest {
    @Test fun `inclusive selection follows displayed order in either direction without crossing works`() {
        val ids = (80..100).map { it.toString() }
        assertEquals(ids.toSet(), downloadInterval(ids, "100", "80"))
        assertEquals(setOf("80", "81", "82"), downloadInterval(ids.reversed(), "80", "82"))
        assertEquals(setOf("90"), downloadInterval(ids, "90", "90"))
        assertTrue(downloadInterval(ids, "other-work", "90").isEmpty())
    }
    @Test fun `batch deletion deduplicates and continues after a file failure`() = runBlocking {
        val deleted = mutableListOf<String>()
        val failed = DownloadWorkHelper.cancelAndDeleteMany(null, listOf("1", "2", "1", "3")) {
            if (it == "2") throw java.io.IOException("file busy")
            deleted += it
        }
        assertEquals(listOf("1", "3"), deleted)
        assertEquals(listOf("2"), failed)
    }
}
