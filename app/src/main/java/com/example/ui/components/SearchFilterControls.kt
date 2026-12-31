package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.source.*
import kotlin.math.roundToInt

val searchLanguages = listOf("pt-br" to "Português", "en" to "Inglês", "es" to "Espanhol", "it" to "Italiano", "all" to "Todos")
fun languageLabel(language: String) = searchLanguages.find { it.first == language }?.second ?: language

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchFilterControls(
    request: BrowseFilterRequest,
    sources: List<MangaSource>,
    isNsfwEnabled: Boolean = false,
    showSourceAndLanguage: Boolean = true,
    enabledLanguages: Set<String> = ChapterLanguage.ALL_SUPPORTED.toSet(),
    onChanged: (BrowseFilterRequest) -> Unit
) {
    if (showSourceAndLanguage) {
        val visibleLanguages = searchLanguages.filter { (code, _) ->
            if (code == "all") enabledLanguages.size > 1 else code in enabledLanguages
        }
        Text("Idioma dos capítulos", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            visibleLanguages.forEach { (code, label) ->
                FilterChip(
                    selected = request.language == code,
                    onClick = { onChanged(request.copy(language = code)) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("lang_chip_$code")
                )
            }
        }

        var sourceExpanded by remember { mutableStateOf(request.sourceId != "all") }
        TextButton(
            onClick = { sourceExpanded = !sourceExpanded },
            modifier = Modifier.fillMaxWidth().testTag("filter_source_expand")
        ) {
            Text("Fonte: " + (sources.find { it.id == request.sourceId }?.name ?: "Todas"), Modifier.weight(1f))
            Text(if (sourceExpanded) "−" else "+")
        }
        if (sourceExpanded) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(request.sourceId == "all", { onChanged(request.copy(sourceId = "all")) }, label = { Text("Todas") })
            sources.forEach { source ->
                FilterChip(
                    selected = request.sourceId == source.id,
                    onClick = { onChanged(request.copy(sourceId = source.id)) },
                    label = { Text(source.name) },
                    modifier = Modifier.testTag("source_chip_${source.id}")
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
    }

    CatalogFilterEditor(
        filters = request.filters,
        onChanged = { onChanged(request.copy(filters = it)) },
        isNsfwEnabled = isNsfwEnabled,
        groups = listOf(FilterGroup.GENRE, FilterGroup.THEME, FilterGroup.FORMAT, FilterGroup.ORIGIN, FilterGroup.PUBLIC, FilterGroup.STATUS),
        showCombine = true
    )

    HorizontalDivider(Modifier.padding(vertical = 8.dp))

    val maxYear = remember { maxOf(2026, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) }
    val yearPresets = remember(maxYear) {
        listOf(
            "all" to "Todos",
            "2020-$maxYear" to "2020+",
            "2010-2019" to "2010–2019",
            "2000-2009" to "2000–2009",
            "1900-1999" to "Antes de 2000",
            "unknown" to "Sem data"
        )
    }
    val presetKeys = remember(yearPresets) { yearPresets.map { it.first }.toSet() }
    var customYearExpanded by remember { mutableStateOf(request.yearRange !in presetKeys && request.yearRange.isNotBlank()) }

    Text("Ano de lançamento", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        yearPresets.forEach { (key, label) ->
            FilterChip(
                selected = request.yearRange == key,
                onClick = { onChanged(request.copy(yearRange = key)) },
                label = { Text(label) },
                modifier = Modifier.testTag("year_chip_$key")
            )
        }
    }

    TextButton(
        onClick = { customYearExpanded = !customYearExpanded },
        modifier = Modifier.fillMaxWidth().testTag("year_custom_expand")
    ) {
        Text("Personalizar período", Modifier.weight(1f))
        Text(if (customYearExpanded) "−" else "+")
    }
    if (customYearExpanded) {
        val parts = request.yearRange.split('-')
        val start = parts.firstOrNull()?.toIntOrNull()?.coerceIn(1900, maxYear) ?: 1900
        val end = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(start, maxYear) ?: maxYear
        var startInput by remember(request.yearRange) { mutableStateOf(start.toString()) }
        var endInput by remember(request.yearRange) { mutableStateOf(end.toString()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = startInput,
                onValueChange = { text ->
                    startInput = text
                    text.toIntOrNull()?.takeIf { it in 1900..end }?.let {
                        onChanged(request.copy(yearRange = "$it-$end"))
                    }
                },
                label = { Text("De") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("year_start_input")
            )
            OutlinedTextField(
                value = endInput,
                onValueChange = { text ->
                    endInput = text
                    text.toIntOrNull()?.takeIf { it in start..maxYear }?.let {
                        onChanged(request.copy(yearRange = "$start-$it"))
                    }
                },
                label = { Text("Até") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("year_end_input")
            )
        }
    }
    Spacer(Modifier.height(12.dp))
}
