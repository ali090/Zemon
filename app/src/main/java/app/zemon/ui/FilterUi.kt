package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

/** Renders the extension's own AnimeFilterList (Select, Text, CheckBox, TriState, Group, Sort...). */
@Composable
fun FilterDialog(filters: AnimeFilterList, onApply: () -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filters") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                key(tick) { filters.forEach { FilterItem(it) { tick++ } } }
            }
        },
        confirmButton = { TextButton(onClick = onApply) { Text("Apply") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

@Composable
private fun FilterItem(filter: AnimeFilter<*>, bump: () -> Unit) {
    when (filter) {
        is AnimeFilter.Header -> androidx.compose.material3.Text(
            filter.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
        )
        is AnimeFilter.Separator -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
        is AnimeFilter.Select<*> -> {
            var open by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Text(filter.name, Modifier.weight(1f))
                TextButton(onClick = { open = true }) {
                    androidx.compose.material3.Text(filter.values.getOrNull(filter.state)?.toString() ?: "-")
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    filter.values.forEachIndexed { i, v ->
                        DropdownMenuItem(
                            text = { androidx.compose.material3.Text(v.toString()) },
                            onClick = { filter.state = i; open = false; bump() },
                        )
                    }
                }
            }
        }
        is AnimeFilter.Text -> {
            var value by remember { mutableStateOf(filter.state) }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it; filter.state = it },
                label = { androidx.compose.material3.Text(filter.name) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        is AnimeFilter.CheckBox -> Row(
            Modifier.fillMaxWidth().clickable { filter.state = !filter.state; bump() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = filter.state, onCheckedChange = { filter.state = it; bump() })
            androidx.compose.material3.Text(filter.name)
        }
        is AnimeFilter.TriState -> {
            val next = {
                filter.state = when (filter.state) {
                    AnimeFilter.TriState.STATE_IGNORE -> AnimeFilter.TriState.STATE_INCLUDE
                    AnimeFilter.TriState.STATE_INCLUDE -> AnimeFilter.TriState.STATE_EXCLUDE
                    else -> AnimeFilter.TriState.STATE_IGNORE
                }
                bump()
            }
            Row(Modifier.fillMaxWidth().clickable { next() }, verticalAlignment = Alignment.CenterVertically) {
                TriStateCheckbox(
                    state = when (filter.state) {
                        AnimeFilter.TriState.STATE_INCLUDE -> ToggleableState.On
                        AnimeFilter.TriState.STATE_EXCLUDE -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                    onClick = { next() },
                )
                androidx.compose.material3.Text(filter.name)
            }
        }
        is AnimeFilter.Group<*> -> {
            var open by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                androidx.compose.material3.Text(filter.name, style = MaterialTheme.typography.titleSmall)
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open) {
                Column(Modifier.padding(start = 12.dp)) {
                    filter.state.forEach { child -> (child as? AnimeFilter<*>)?.let { FilterItem(it, bump) } }
                }
            }
        }
        is AnimeFilter.Sort -> {
            androidx.compose.material3.Text(filter.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            filter.values.forEachIndexed { i, label ->
                val sel = filter.state
                val selected = sel?.index == i
                Row(
                    Modifier.fillMaxWidth().clickable {
                        filter.state = if (selected) AnimeFilter.Sort.Selection(i, !(sel?.ascending ?: true))
                        else AnimeFilter.Sort.Selection(i, true)
                        bump()
                    }.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    androidx.compose.material3.Text(
                        label,
                        color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    )
                    if (selected) Icon(if (sel?.ascending == true) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        else -> {}
    }
}
