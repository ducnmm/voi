package com.voi.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapBrowseScreen(
    appViewModel: AppViewModel,
    onOpenSession: (String) -> Unit,
    onOpenCommunity: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

    val pins = remember(state.nativeSessions, state.communityListings) {
        val nativePins = state.nativeSessions.mapNotNull { session ->
            val coord = session.verifiedLatLng ?: return@mapNotNull null
            MapPinItem(
                id = session.id,
                title = session.displayTitle,
                subtitle = session.venueName,
                lat = coord.first,
                lng = coord.second,
                isCommunity = false
            )
        }
        val communityPins = state.communityListings.mapNotNull { listing ->
            val coord = listing.verifiedLatLng ?: return@mapNotNull null
            MapPinItem(
                id = listing.id,
                title = listing.displayHeadline,
                subtitle = listing.venue.displayLocation ?: listing.source.name,
                lat = coord.first,
                lng = coord.second,
                isCommunity = true
            )
        }
        nativePins + communityPins
    }

    var selectedPin by remember(pins) { mutableStateOf(pins.firstOrNull()) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = s.done,
                            tint = colors.ink
                        )
                    }
                },
                title = { Text(s.nearbyTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (pins.isEmpty()) {
                VoiEmptyState(
                    icon = Icons.Outlined.LocationOff,
                    title = s.noVenueLocations,
                    subtitle = s.noVenueLocationsBody,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                VerifiedVenueMap(
                    pins = pins,
                    interactive = true,
                    onPinSelected = { selectedPin = it },
                    modifier = Modifier.fillMaxSize()
                )

                selectedPin?.let { pin ->
                    VoiCard(
                        elevated = true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(VoiSpacing.lg)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(
                                    text = if (pin.isCommunity) s.communitySessionTitle else s.tabSessions,
                                    color = if (pin.isCommunity) colors.accent else colors.court
                                )
                                Spacer(Modifier.height(VoiSpacing.xs))
                                Text(
                                    text = pin.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.ink
                                )
                                if (pin.subtitle.isNotBlank()) {
                                    Text(
                                        text = pin.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                            }
                            VoiTintedButton(
                                text = s.openDetails,
                                onClick = {
                                    if (pin.isCommunity) onOpenCommunity(pin.id) else onOpenSession(pin.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
