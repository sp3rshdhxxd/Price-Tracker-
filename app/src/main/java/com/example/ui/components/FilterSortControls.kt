package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.util.PriceTrendFilter
import com.example.util.ProductFilterState
import com.example.util.ProductSortOption
import com.example.util.StockStatusFilter

@Composable
fun ProductListToolbar(
    sortOption: ProductSortOption,
    filterState: ProductFilterState,
    isReorderMode: Boolean,
    canReorder: Boolean,
    onSelectSort: (ProductSortOption) -> Unit,
    onOpenFilters: () -> Unit,
    onToggleReorder: () -> Unit,
    onClearStoreFilter: () -> Unit,
    onClearTrendFilter: () -> Unit,
    onClearStatusFilter: () -> Unit,
    onClearAllFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Sort Dropdown Chip
            Box {
                FilterChip(
                    selected = sortOption != ProductSortOption.CUSTOM && !isReorderMode,
                    onClick = { sortMenuExpanded = true },
                    label = {
                        Text(
                            text = sortOption.shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.action_sort),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("sort_dropdown_button"),
                )

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    ProductSortOption.entries.forEach { option ->
                        val isSelected = option == sortOption
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                sortMenuExpanded = false
                                onSelectSort(option)
                            },
                            modifier = Modifier.testTag("sort_option_${option.name.lowercase()}"),
                        )
                    }
                }
            }

            // Filter Sheet Chip
            FilterChip(
                selected = filterState.hasActiveFilters && !isReorderMode,
                onClick = onOpenFilters,
                enabled = !isReorderMode,
                label = {
                    val label = if (filterState.hasActiveFilters) {
                        "${stringResource(R.string.action_filter)} (${filterState.activeFilterCount})"
                    } else {
                        stringResource(R.string.action_filter)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("open_filters_button"),
            )

            Spacer(modifier = Modifier.weight(1f))

            // Reorder Toggle Chip
            FilterChip(
                selected = isReorderMode,
                onClick = onToggleReorder,
                enabled = canReorder,
                label = {
                    Text(
                        text = if (isReorderMode) {
                            stringResource(R.string.action_done)
                        } else {
                            stringResource(R.string.action_reorder)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("toggle_reorder_button"),
            )
        }

        // Reorder mode helper banner
        if (isReorderMode) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reorder_mode_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.reorder_banner_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Active Filter Pills Row
        if (filterState.hasActiveFilters && !isReorderMode) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (filterState.store != "All") {
                    item(key = "active_store") {
                        InputChip(
                            selected = true,
                            onClick = onClearStoreFilter,
                            label = { Text(filterState.store) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear store filter",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("active_filter_store"),
                        )
                    }
                }
                if (filterState.trend != PriceTrendFilter.ALL) {
                    item(key = "active_trend") {
                        InputChip(
                            selected = true,
                            onClick = onClearTrendFilter,
                            label = { Text(filterState.trend.label) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear price movement filter",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("active_filter_trend"),
                        )
                    }
                }
                if (filterState.status != StockStatusFilter.ALL) {
                    item(key = "active_status") {
                        InputChip(
                            selected = true,
                            onClick = onClearStatusFilter,
                            label = { Text(filterState.status.label) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear status filter",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("active_filter_status"),
                        )
                    }
                }
                item(key = "clear_all") {
                    TextButton(
                        onClick = onClearAllFilters,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("clear_all_filters_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear_filters),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterProductsSheet(
    filterState: ProductFilterState,
    availableStores: List<String>,
    matchingCount: Int,
    onSelectStore: (String) -> Unit,
    onSelectTrend: (PriceTrendFilter) -> Unit,
    onSelectStatus: (StockStatusFilter) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.filter_sheet_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (filterState.hasActiveFilters) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("filter_sheet_clear_button"),
                    ) {
                        Text(stringResource(R.string.action_clear_filters))
                    }
                }
            }

            // Store section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filter_section_store),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    availableStores.forEach { store ->
                        FilterChip(
                            selected = filterState.store == store,
                            onClick = { onSelectStore(store) },
                            label = { Text(store) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("filter_store_$store"),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Price Movement section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filter_section_trend),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PriceTrendFilter.entries.forEach { trend ->
                        FilterChip(
                            selected = filterState.trend == trend,
                            onClick = { onSelectTrend(trend) },
                            label = { Text(trend.label) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("filter_trend_${trend.name.lowercase()}"),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Availability & Status section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filter_section_status),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StockStatusFilter.entries.forEach { status ->
                        FilterChip(
                            selected = filterState.status == status,
                            onClick = { onSelectStatus(status) },
                            label = { Text(status.label) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("filter_status_${status.name.lowercase()}"),
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("filter_sheet_apply_button"),
            ) {
                val itemWord = if (matchingCount == 1) "item" else "items"
                Text(
                    text = "Show $matchingCount $itemWord",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
