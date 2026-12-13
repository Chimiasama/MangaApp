package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import com.example.data.synopsis.PortugueseSynopsis
import com.example.source.MangaModel
import com.example.ui.components.*
import com.example.ui.theme.MangaReaderTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SynopsisPreviewTest {
    @get:Rule val compose = createComposeRule()
    private val manga = MangaModel("/obra", "1", "Diários de uma Apotecária", "", sourceId = "mangadash")
    @Test fun `long press previews without navigating and normal click and favorite still work`() {
        var opened = 0; var favorites = 0; var previews = 0
        compose.setContent { MangaReaderTheme { Surface {
            CompositionLocalProvider(LocalSynopsisPreview provides { work, bounds ->
                assertEquals(manga, work); assertTrue(bounds.width > 0); previews++
            }) {
                MangaCard(manga, onClick = { opened++ }, onFavoriteToggle = { favorites++ }, modifier = Modifier.width(150.dp))
            }
        } } }
        compose.onNodeWithTag("manga_card_1").performTouchInput { longClick(center.copy(y = center.y + 30)) }
        compose.runOnIdle { assertEquals(1, previews); assertEquals(0, opened); assertEquals(0, favorites) }
        compose.onNodeWithTag("manga_card_1").performClick()
        compose.onNodeWithTag("favorite_button_1").performClick()
        compose.runOnIdle { assertEquals(1, opened); assertEquals(1, favorites); assertEquals(1, previews) }
    }
    @Test fun `popup shows Portuguese source and closes without navigating`() {
        var visible by mutableStateOf(true)
        compose.setContent { MangaReaderTheme {
            if (visible) SynopsisPreview(SynopsisUiState(manga, IntRect(10,250,160,500),
                synopsis = PortugueseSynopsis("Uma apotecária resolve mistérios no palácio.", "MyAnimeList", true)),
                onDismiss = { visible = false }, onRetry = {})
        } }
        compose.onNodeWithTag("synopsis_text").assertTextEquals("Uma apotecária resolve mistérios no palácio.")
        compose.onNodeWithText("MyAnimeList · Tradução automática").assertExists()
        compose.onNodeWithContentDescription("Sobre a tradução automática pelo Google Tradutor").performClick()
        compose.onNodeWithText("Sobre a tradução").assertExists()
        compose.onNodeWithText("Entendi").performClick()
        compose.onNodeWithTag("close_synopsis").performClick()
        compose.onNodeWithTag("synopsis_preview").assertDoesNotExist()
    }
    @Test fun `position stays within safe areas near every corner in landscape`() {
        for (anchor in listOf(IntRect(0,0,100,100), IntRect(600,200,800,330))) {
            val offset = SynopsisPositionProvider(anchor, 12, 24, 20).calculatePosition(IntRect.Zero,
                IntSize(800,360), LayoutDirection.Ltr, IntSize(360,300))
            assertTrue(offset.x >= 12); assertTrue(offset.x + 360 <= 788)
            assertTrue(offset.y >= 24); assertTrue(offset.y + 300 <= 340)
        }
    }
}
