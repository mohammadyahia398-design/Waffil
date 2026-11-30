package com.waffil.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.remote.BrowseFilters
import com.waffil.app.data.remote.SortOrder
import com.waffil.app.data.remote.SourceTag
import com.waffil.app.ui.theme.Brand
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseFilterSheet(
    filters: BrowseFilters,
    tags: List<SourceTag>,
    isLoadingTags: Boolean,
    onApply: (BrowseFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(filters) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Canvas,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Section("Sort by") {
                SortOrder.entries.forEach { sort ->
                    Chip(sort.label, draft.sort == sort) { draft = draft.copy(sort = sort) }
                }
            }
            Section("Status") {
                BrowseFilters.STATUSES.forEach { status ->
                    Chip(status.replaceFirstChar { it.uppercase() }, status in draft.statuses) {
                        draft = draft.copy(statuses = draft.statuses.toggle(status))
                    }
                }
            }
            Section("Type") {
                ComicType.entries.forEach { type ->
                    Chip(type.label, type in draft.types) { draft = draft.copy(types = draft.types.toggle(type)) }
                }
            }
            Section("Demographic") {
                BrowseFilters.DEMOGRAPHICS.forEach { demographic ->
                    Chip(demographic.replaceFirstChar { it.uppercase() }, demographic in draft.demographics) {
                        draft = draft.copy(demographics = draft.demographics.toggle(demographic))
                    }
                }
            }
            Section("Content") {
                Chip("Safe only", draft.safeOnly) { draft = draft.copy(safeOnly = !draft.safeOnly) }
            }
            if (isLoadingTags && tags.isEmpty()) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Green, strokeWidth = 2.dp)
            }
            listOf("genre" to "Genres", "theme" to "Themes").forEach { (group, title) ->
                val inGroup = tags.filter { it.group == group }
                if (inGroup.isNotEmpty()) {
                    Section(title) {
                        inGroup.forEach { tag ->
                            Chip(tag.name, tag.id in draft.tagIds) { draft = draft.copy(tagIds = draft.tagIds.toggle(tag.id)) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { draft = BrowseFilters() }, modifier = Modifier.weight(1f)) {
                    Text("Reset", color = Green)
                }
                Button(
                    onClick = { onApply(draft) },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) { Text("Apply") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value
