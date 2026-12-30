package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.source.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogFilterEditor(
    filters: CatalogFilters,
    onChanged: (CatalogFilters) -> Unit,
    isNsfwEnabled: Boolean = false,
    groups: List<FilterGroup> = listOf(FilterGroup.GENRE, FilterGroup.THEME, FilterGroup.FORMAT, FilterGroup.ORIGIN, FilterGroup.PUBLIC, FilterGroup.STATUS),
    showCombine: Boolean = true
) {
    var search by remember { mutableStateOf("") }
    var expanded by remember {
        mutableStateOf(
            groups.filter { group ->
                CatalogTaxonomy.options.any { it.group == group && filters.selection(it.id) != FilterSelection.NEUTRAL }
            }.toSet()
        )
    }
    if (showCombine) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar gênero ou tema") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("filter_classification_search")
        )
        Text(
            text = "1 toque: incluir (+) · 2 toques: excluir (−) · 3 toques: limpar",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp).testTag("filter_tristate_hint")
        )
        if (filters.included.isNotEmpty() || filters.excluded.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("filter_active_summary"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                filters.included.mapNotNull(CatalogTaxonomy.byId::get).forEach { option ->
                    InputChip(
                        selected = true,
                        onClick = { onChanged(filters.without(option.id)) },
                        label = { Text("+ ${option.label}", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("filter_summary_include_${option.id}")
                    )
                }
                filters.excluded.mapNotNull(CatalogTaxonomy.byId::get).forEach { option ->
                    InputChip(
                        selected = true,
                        onClick = { onChanged(filters.without(option.id)) },
                        label = {
                            Text(
                                "− ${option.label}",
                                style = MaterialTheme.typography.labelSmall,
                                textDecoration = TextDecoration.LineThrough
                            )
                        },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("filter_summary_exclude_${option.id}")
                    )
                }
            }
        }
        if (filters.included.size >= 2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Combinar:", style = MaterialTheme.typography.bodySmall)
                FilterChip(
                    selected = filters.includeMode == IncludeMode.ALL,
                    onClick = { onChanged(filters.copy(includeMode = IncludeMode.ALL)) },
                    label = { Text("E (todos)") },
                    modifier = Modifier.testTag("filter_mode_all")
                )
                FilterChip(
                    selected = filters.includeMode == IncludeMode.ANY,
                    onClick = { onChanged(filters.copy(includeMode = IncludeMode.ANY)) },
                    label = { Text("OU (qualquer)") },
                    modifier = Modifier.testTag("filter_mode_any")
                )
            }
        }
    }

    for (group in groups) {
        if (group == FilterGroup.CONTENT_RATING) continue
        val choices = CatalogTaxonomy.options.filter { it.group == group }.filter {
            if (it.id in setOf("rating:pornographic", "rating:erotica", "genre:hentai", "genre:smut", "genre:sexual_violence")) false
            else search.isBlank() || (it.aliases + it.label).any { label -> normalizedClassification(label).contains(normalizedClassification(search)) }
        }
        if (choices.isEmpty()) continue
        val count = choices.count { filters.selection(it.id) != FilterSelection.NEUTRAL }
        val isExpanded = group in expanded || search.isNotBlank()
        TextButton(
            onClick = { expanded = if (group in expanded) expanded - group else expanded + group },
            modifier = Modifier.fillMaxWidth().testTag("filter_group_${group.name}")
        ) {
            Text(group.label + if (count > 0) " ($count)" else "", Modifier.weight(1f))
            Text(if (isExpanded) "−" else "+")
        }
        if (isExpanded) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.forEach { option ->
                    val selection = filters.selection(option.id)
                    val included = selection == FilterSelection.INCLUDE
                    val excluded = selection == FilterSelection.EXCLUDE
                    val chipText = when {
                        included -> "+ ${option.label}"
                        excluded -> "− ${option.label}"
                        else -> option.label
                    }
                    FilterChip(
                        selected = selection != FilterSelection.NEUTRAL,
                        onClick = { onChanged(filters.cycle(option.id)) },
                        label = { Text(chipText, textDecoration = if (excluded) TextDecoration.LineThrough else TextDecoration.None) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (excluded) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = if (excluded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_option_${option.id}").semantics {
                            contentDescription = "${option.label}: ${when (selection) { FilterSelection.INCLUDE -> "incluído"; FilterSelection.EXCLUDE -> "excluído"; else -> "sem filtro" }}"
                        }
                    )
                }
            }
        }
    }
    if (showCombine && filters.excluded.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(filters.hideUnknownForExclusions, { onChanged(filters.copy(hideUnknownForExclusions = it)) }, Modifier.testTag("filter_hide_unknown"))
        Text("Ocultar obras sem dados para verificar exclusões", style = MaterialTheme.typography.bodySmall)
    }
}
