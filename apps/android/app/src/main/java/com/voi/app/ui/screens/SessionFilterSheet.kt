package com.voi.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.SessionSortOrder
import com.voi.app.core.model.SkillLevel
import com.voi.app.core.theme.LocalVoiColors
import com.voi.app.core.theme.VoiCard
import com.voi.app.core.theme.VoiSpacing
import com.voi.app.core.theme.VoiTintedButton
import com.voi.app.ui.AppViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionFilterSheet(
    appViewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val f = state.filters

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = VoiSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.filtersTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.ink
                )
                TextButton(onClick = onDismiss) {
                    Text(s.done, color = colors.court)
                }
            }

            OutlinedTextField(
                value = f.searchQuery,
                onValueChange = { q -> appViewModel.updateFilters { it.copy(searchQuery = q) } },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text(s.searchSessions) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Show: Upcoming / Past
            VoiCard {
                Text(s.filterShow, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                    FilterChip(
                        selected = !f.showPast,
                        onClick = { appViewModel.updateFilters { it.copy(showPast = false) } },
                        label = { Text(s.upcoming) },
                        colors = voiFilterChipColors()
                    )
                    if (state.isAuthenticated) {
                        FilterChip(
                            selected = f.showPast,
                            onClick = { appViewModel.updateFilters { it.copy(showPast = true) } },
                            label = { Text(s.past) },
                            colors = voiFilterChipColors()
                        )
                    }
                }
            }

            // Availability & Saved
            VoiCard {
                Text(s.availability, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                ToggleRow(
                    label = s.onlyShowAvailable,
                    checked = f.availableOnly,
                    onCheckedChange = { v -> appViewModel.updateFilters { it.copy(availableOnly = v) } }
                )
                if (state.isAuthenticated) {
                    HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.xs))
                    ToggleRow(
                        label = s.savedOnly,
                        checked = f.savedOnly,
                        onCheckedChange = { v -> appViewModel.updateFilters { it.copy(savedOnly = v) } }
                    )
                }
            }

            // Areas
            if (state.communityAreas.isNotEmpty()) {
                VoiCard {
                    Text(s.area, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                    ) {
                        FilterChip(
                            selected = f.selectedAreaCode == null,
                            onClick = { appViewModel.updateFilters { it.copy(selectedAreaCode = null) } },
                            label = { Text(s.allAreas) },
                            colors = voiFilterChipColors()
                        )
                        state.communityAreas.forEach { area ->
                            FilterChip(
                                selected = f.selectedAreaCode == area.code,
                                onClick = {
                                    appViewModel.updateFilters {
                                        it.copy(
                                            selectedAreaCode = if (it.selectedAreaCode == area.code) null else area.code
                                        )
                                    }
                                },
                                label = { Text(area.label) },
                                colors = voiFilterChipColors()
                            )
                        }
                    }
                }
            }

            // Skill Levels (all 9 values)
            VoiCard {
                Text(s.skillLevelTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                ) {
                    SkillLevel.allOrdered.forEach { skill ->
                        val selected = skill in f.selectedSkills
                        FilterChip(
                            selected = selected,
                            onClick = {
                                appViewModel.updateFilters {
                                    val next = if (selected) it.selectedSkills - skill else it.selectedSkills + skill
                                    it.copy(selectedSkills = next)
                                }
                            },
                            label = { Text(s.skillLabel(skill)) },
                            colors = voiFilterChipColors()
                        )
                    }
                }
            }

            // Venues
            val venues = state.availableVenueNames
            if (venues.isNotEmpty()) {
                VoiCard {
                    Text(s.venueTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                    ) {
                        venues.take(15).forEach { venue ->
                            val selected = venue in f.selectedVenues
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    appViewModel.updateFilters {
                                        val next = if (selected) it.selectedVenues - venue else it.selectedVenues + venue
                                        it.copy(selectedVenues = next)
                                    }
                                },
                                label = { Text(venue) },
                                colors = voiFilterChipColors()
                            )
                        }
                    }
                }
            }

            // Sort by
            VoiCard {
                Text(s.sortBy, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                    listOf(
                        SessionSortOrder.DATE to s.sortDate,
                        SessionSortOrder.PRICE to s.sortPrice,
                        SessionSortOrder.SPOTS to s.sortSpots
                    ).forEach { (order, label) ->
                        FilterChip(
                            selected = f.sortOrder == order,
                            onClick = { appViewModel.updateFilters { it.copy(sortOrder = order) } },
                            label = { Text(label) },
                            colors = voiFilterChipColors()
                        )
                    }
                }
            }

            if (f.hasActiveFilters) {
                VoiTintedButton(
                    text = s.clearFilters,
                    tint = colors.destructive,
                    onClick = {
                        appViewModel.clearFiltersAndReload()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.court
            )
        )
    }
}

@Composable
fun voiFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = LocalVoiColors.current.court.copy(alpha = 0.16f),
    selectedLabelColor = LocalVoiColors.current.court
)
