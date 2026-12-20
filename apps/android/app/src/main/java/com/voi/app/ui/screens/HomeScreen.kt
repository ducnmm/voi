package com.voi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.CommunityEffectiveStatus
import com.voi.app.core.model.CommunityListingDto
import com.voi.app.core.model.SessionDto
import com.voi.app.core.model.UnifiedFeedItem
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    appViewModel: AppViewModel,
    onOpenSession: (String) -> Unit,
    onOpenCommunity: (String) -> Unit,
    onOpenCreate: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPeople: (Boolean) -> Unit,
    onRequestSignIn: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var showFilterSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                title = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.isAuthenticated) {
                            TextButton(
                                onClick = { onOpenPeople(true) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(s.hosts, color = colors.court, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(
                                onClick = { onOpenPeople(false) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(s.players, color = colors.court, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Text(
                                text = s.tabSessions,
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.ink
                            )
                        }
                    }
                },
                actions = {
                    if (state.isAuthenticated) {
                        IconButton(
                            onClick = onOpenCreate,
                            modifier = Modifier.testTag("home_create_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddCircle,
                                contentDescription = s.newSessionTitle,
                                tint = colors.court
                            )
                        }
                    }
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("home_filter_btn")
                    ) {
                        Box {
                            Icon(
                                imageVector = if (state.filters.hasActiveFilters) Icons.Rounded.FilterList else Icons.Outlined.FilterList,
                                contentDescription = s.filtersTitle,
                                tint = if (state.filters.hasActiveFilters) colors.court else colors.ink
                            )
                            if (state.filters.hasActiveFilters) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenMap,
                        modifier = Modifier.testTag("home_map_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Map,
                            contentDescription = s.nearbyTitle,
                            tint = colors.ink
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshingFeed,
            onRefresh = { scope.launch { appViewModel.reloadAll() } },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val items = state.unifiedFeed
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_feed"),
                contentPadding = PaddingValues(
                    start = VoiSpacing.lg,
                    end = VoiSpacing.lg,
                    top = VoiSpacing.xs,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
            ) {
                if (!state.isAuthenticated) {
                    item(key = "guest-banner") {
                        VoiCard(contentPadding = PaddingValues(VoiSpacing.md)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = s.signInToUnlock,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(VoiSpacing.sm))
                                VoiTintedButton(text = s.signIn, onClick = onRequestSignIn)
                            }
                        }
                    }
                }

                if (state.filters.hasActiveFilters) {
                    item(key = "filter-summary") {
                        FilterSummaryBar(
                            appViewModel = appViewModel,
                            onOpenFilter = { showFilterSheet = true }
                        )
                    }
                }

                state.feedError?.let { err ->
                    item(key = "feed-error") {
                        VoiErrorBanner(
                            message = err,
                            onRetry = { scope.launch { appViewModel.reloadAll() } },
                            retryLabel = s.retry
                        )
                    }
                }

                if (items.isEmpty() && state.isRefreshingFeed) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.court)
                        }
                    }
                } else if (items.isEmpty()) {
                    item(key = "empty") {
                        when {
                            state.filters.searchQuery.isNotBlank() -> VoiEmptyState(
                                icon = Icons.Outlined.Search,
                                title = s.noResults,
                                actionLabel = s.clearFilters,
                                onAction = { appViewModel.clearFiltersAndReload() }
                            )
                            state.filters.hasActiveFilters -> VoiEmptyState(
                                icon = Icons.Outlined.FilterList,
                                title = s.noMatchesTitle,
                                subtitle = s.noMatchesBody,
                                actionLabel = s.clearFilters,
                                onAction = { appViewModel.clearFiltersAndReload() }
                            )
                            state.filters.showPast -> VoiEmptyState(
                                icon = Icons.Outlined.CalendarToday,
                                title = s.noPastSessions
                            )
                            else -> VoiEmptyState(
                                icon = Icons.Outlined.SportsTennis,
                                title = s.noSessionsYet,
                                subtitle = if (state.isAuthenticated) s.noSessionsHint else null,
                                actionLabel = if (state.isAuthenticated) s.newSessionTitle else null,
                                onAction = if (state.isAuthenticated) onOpenCreate else null
                            )
                        }
                    }
                } else {
                    items(items = items, key = { it.key }) { item ->
                        when (item) {
                            is UnifiedFeedItem.Native -> NativeSessionCard(
                                session = item.session,
                                onClick = { onOpenSession(item.session.id) }
                            )
                            is UnifiedFeedItem.Community -> CommunityListingCard(
                                listing = item.listing,
                                onClick = { onOpenCommunity(item.listing.id) }
                            )
                        }
                    }

                    if (!state.filters.showPast && !state.filters.savedOnly && state.communityNextCursor != null) {
                        item(key = "load-more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = VoiSpacing.sm),
                                contentAlignment = Alignment.Center
                            ) {
                                if (state.loadingMoreCommunity) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = colors.court
                                    )
                                } else {
                                    VoiTintedButton(
                                        text = s.loadMoreSessions,
                                        onClick = { appViewModel.loadMoreCommunity() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        SessionFilterSheet(
            appViewModel = appViewModel,
            onDismiss = {
                showFilterSheet = false
                appViewModel.applyFiltersAndReload()
            }
        )
    }
}

@Composable
private fun FilterSummaryBar(
    appViewModel: AppViewModel,
    onOpenFilter: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val f = state.filters

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (f.showPast) {
            CapsuleLabel(text = s.past, modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        if (f.availableOnly) {
            CapsuleLabel(text = s.availableChip, modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        if (f.savedOnly) {
            CapsuleLabel(text = s.savedOnly, modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        f.selectedAreaCode?.let { code ->
            val label = state.communityAreas.firstOrNull { it.code == code }?.label ?: code
            CapsuleLabel(text = label, modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        f.selectedSkills.forEach { skill ->
            CapsuleLabel(text = s.skillLabel(skill), modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        f.selectedVenues.forEach { venue ->
            CapsuleLabel(text = venue, modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        if (f.searchQuery.isNotBlank()) {
            CapsuleLabel(text = "\"${f.searchQuery.trim()}\"", modifier = Modifier.clickable(onClick = onOpenFilter))
        }
        IconButton(
            onClick = { appViewModel.clearFiltersAndReload() },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = s.clearFilters,
                tint = colors.muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun NativeSessionCard(
    session: SessionDto,
    onClick: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val badge = session.badgeState()
    val badgeText = s.sessionBadgeText(badge)
    val photos = session.resolvedImageUrls

    VoiCard(
        elevated = true,
        contentPadding = PaddingValues(0.dp),
        onClick = onClick,
        modifier = Modifier.testTag("session_card_${session.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
        ) {
            SessionCoverImage(
                url = photos.firstOrNull(),
                fallbackIndex = session.coverFallbackIndex,
                contentDescription = session.displayTitle,
                modifier = Modifier.fillMaxSize()
            )
            if (photos.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(VoiSpacing.md)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = photos.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(VoiSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.displayTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = session.venueName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(VoiSpacing.sm))
                Text(
                    text = "${session.summary.joinedPlayerCount}/${session.maxPlayers}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.court
                )
            }

            if (badgeText != null) {
                StatusPill(text = badgeText, color = statusColorFor(badge))
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
            ) {
                CapsuleLabel(
                    text = s.courtsCount(session.courtCount),
                    icon = Icons.Outlined.SportsTennis
                )
                CapsuleLabel(text = s.formatSkillLevels(session.parsedSkillLevels))
                CapsuleLabel(
                    text = VoiFormatters.formatDateLabel(session.startsAt, s.locale),
                    icon = Icons.Outlined.CalendarToday
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = VoiFormatters.formatTimeRange(session.startsAt, session.endsAt, s.isVi),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink
                    )
                }
                Text(
                    text = VoiFormatters.formatVnd(session.effectivePerPlayerVnd, s.isVi),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
            }

            HorizontalDivider(color = colors.line)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val joinedUsers = session.joinedParticipants.map { it.user }
                if (joinedUsers.isNotEmpty()) {
                    AvatarStack(players = joinedUsers)
                } else {
                    Text(
                        text = session.group?.name.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                val slotsLeft = session.summary.availableSlots
                Text(
                    text = s.slotsLeft(slotsLeft),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (slotsLeft <= 0) colors.accent else colors.court
                )
            }
        }
    }
}

/**
 * Community drop-in card with 3-tier court covers and strictly hidden `lastVerifiedAt` timestamp
 * (matching commit `95c6f4e` on iOS & Web).
 */
@Composable
fun CommunityListingCard(
    listing: CommunityListingDto,
    onClick: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val photos = listing.resolvedImageUrls
    val statusColor = when (listing.parsedStatus) {
        CommunityEffectiveStatus.OPEN -> colors.court
        CommunityEffectiveStatus.FULL -> colors.accent
        CommunityEffectiveStatus.CANCELLED -> colors.destructive
        CommunityEffectiveStatus.EXPIRED, CommunityEffectiveStatus.UNAVAILABLE -> colors.muted
    }

    VoiCard(
        elevated = true,
        contentPadding = PaddingValues(0.dp),
        onClick = onClick,
        modifier = Modifier.testTag("community_card_${listing.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
        ) {
            SessionCoverImage(
                url = photos.firstOrNull(),
                fallbackIndex = listing.coverFallbackIndex,
                contentDescription = listing.displayHeadline,
                modifier = Modifier.fillMaxSize()
            )
            // Top/bottom gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.32f)
                            )
                        )
                    )
            )
            // Top-left source chip
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(VoiSpacing.md)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = listing.source.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Top-right status pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(VoiSpacing.md)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.92f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = s.communityStatusText(listing.parsedStatus),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
            if (photos.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(VoiSpacing.md)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = photos.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(VoiSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
        ) {
            Text(
                text = listing.displayHeadline,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            listing.organizerName?.takeIf { it.isNotBlank() }?.let { host ->
                Text(
                    text = s.hostPrefix(host),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
            ) {
                CapsuleLabel(
                    text = VoiFormatters.formatTimeRange(
                        listing.startsAt,
                        listing.endsAt,
                        s.isVi,
                        listing.timeZone
                    ),
                    icon = Icons.Outlined.AccessTime
                )
                CapsuleLabel(
                    text = VoiFormatters.formatDateLabel(listing.startsAt, s.locale, listing.timeZone),
                    icon = Icons.Outlined.CalendarToday
                )
                CapsuleLabel(text = s.formatSkillLevels(listing.parsedSkillLevels))
            }

            listing.venue.displayLocation?.let { loc ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp)
                    )
                    Text(
                        text = loc,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = colors.line)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = VoiFormatters.formatVnd(listing.feeVnd, s.isVi),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
                listing.requestedPlayers?.takeIf { it > 0 }?.let { count ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = colors.court,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = s.lookingFor(count),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.court
                        )
                    }
                }
            }

            if (listing.stale) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = s.notRecentlyVerified,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                }
            }
        }
    }
}
