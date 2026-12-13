package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.data.synopsis.PortugueseSynopsis
import com.example.source.MangaModel

/** All cover cards share one root-owned preview; no per-card network jobs or hidden screens. */
val LocalSynopsisPreview = staticCompositionLocalOf<((MangaModel, IntRect) -> Unit)?> { null }

data class SynopsisUiState(
    val manga: MangaModel? = null,
    val anchor: IntRect = IntRect.Zero,
    val loading: Boolean = false,
    val synopsis: PortugueseSynopsis? = null,
    val error: String? = null,
    val needsTranslationModel: Boolean = false
)

internal class SynopsisPositionProvider(private val anchor: IntRect, private val margin: Int, private val top: Int = margin, private val bottom: Int = margin) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - bottom).coerceAtLeast(top)
        val x = ((anchor.left + anchor.right - popupContentSize.width) / 2).coerceIn(margin, maxX)
        val above = anchor.top - popupContentSize.height - margin
        val below = anchor.bottom + margin
        val y = when {
            above >= top -> above
            below <= maxY -> below
            else -> (windowSize.height - popupContentSize.height) / 2
        }.coerceIn(top, maxY)
        return IntOffset(x, y)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SynopsisPreview(state: SynopsisUiState, onDismiss: () -> Unit, onRetry: () -> Unit,
    modelState: com.example.data.synopsis.TranslationModelUiState = com.example.data.synopsis.TranslationModelUiState(),
    onDownloadModel: () -> Unit = {}) {
    val manga = state.manga ?: return
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.roundToPx() }
    val top = maxOf(margin, WindowInsets.safeDrawing.getTop(density))
    val bottom = maxOf(margin, WindowInsets.safeDrawing.getBottom(density))
    val provider = remember(state.anchor, margin, top, bottom) { SynopsisPositionProvider(state.anchor, margin, top, bottom) }
    Popup(popupPositionProvider = provider, onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)) {
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 8.dp, shadowElevation = 12.dp,
            modifier = Modifier.width((configuration.screenWidthDp - 32).coerceIn(180, 360).dp)
                .heightIn(max = (configuration.screenHeightDp - 48).coerceIn(120, 480).dp).testTag("synopsis_preview")) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(manga.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Sinopse em português", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp).testTag("close_synopsis")) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar sinopse")
                    }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    state.loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Preparando sinopse em português…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    state.synopsis != null -> {
                        SelectionContainer(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                            Text(state.synopsis.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("synopsis_text"))
                        }
                        Spacer(Modifier.height(12.dp))
                        SynopsisAttribution(state.synopsis)
                    }
                    else -> {
                        Text(state.error ?: "Sinopse indisponível no momento.", style = MaterialTheme.typography.bodyMedium)
                        if (state.needsTranslationModel) {
                            Spacer(Modifier.height(8.dp))
                            TranslationModelControls(modelState, onDownloadModel)
                        }
                        if (!state.needsTranslationModel || modelState.status == com.example.data.synopsis.TranslationModelStatus.READY)
                            TextButton(onClick = onRetry, modifier = Modifier.align(Alignment.End).testTag("retry_synopsis")) { Text("Tentar novamente") }
                    }
                }
            }
        }
    }
}
