package com.voi.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.ReviewDto
import com.voi.app.core.model.UserProfileStatsDto
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    initialHosts: Boolean,
    appViewModel: AppViewModel,
    onOpenPerson: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

    var showHosts by remember(initialHosts) { mutableStateOf(initialHosts) }
    val myId = state.currentUser?.id.orEmpty()

    val filtered = remember(state.people, showHosts, myId) {
        val base = if (showHosts) {
            state.people.filter { it.isHost || it.role.equals("host", ignoreCase = true) }
        } else {
            state.people
        }
        base.sortedWith(
            compareByDescending<com.voi.app.core.model.PersonDto> { it.id == myId }
                .thenBy { it.displayName.lowercase() }
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.close, tint = colors.ink)
                    }
                },
                title = {
                    Text(
                        text = if (showHosts) s.hosts else s.players,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VoiSpacing.lg, vertical = VoiSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
            ) {
                FilterChip(
                    selected = showHosts,
                    onClick = { showHosts = true },
                    label = { Text(s.hosts) },
                    colors = voiFilterChipColors()
                )
                FilterChip(
                    selected = !showHosts,
                    onClick = { showHosts = false },
                    label = { Text(s.players) },
                    colors = voiFilterChipColors()
                )
            }

            if (filtered.isEmpty()) {
                VoiEmptyState(
                    icon = Icons.Outlined.Groups,
                    title = if (showHosts) s.hosts else s.players,
                    subtitle = s.noResults
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = VoiSpacing.lg, vertical = VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                ) {
                    items(filtered, key = { it.id }) { person ->
                        VoiCard(
                            contentPadding = PaddingValues(VoiSpacing.md),
                            onClick = { onOpenPerson(person.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                            ) {
                                AvatarView(person.avatarUrl, person.initials, size = 48.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = person.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.ink
                                        )
                                        if (person.id == myId) {
                                            StatusPill(text = s.youBadge, color = colors.court)
                                        }
                                    }
                                    Text(
                                        text = s.activitySummary(person.hostedCount, person.joinedCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                                if (person.reviewCount > 0 && person.averageRating != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.Star, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = String.format(Locale.US, "%.1f (%d)", person.averageRating, person.reviewCount),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.ink
                                        )
                                    }
                                } else {
                                    StatusPill(text = s.newBadge, color = colors.court)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PersonDetailScreen(
    userId: String,
    appViewModel: AppViewModel,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

    var profile by remember(userId) { mutableStateOf<UserProfileStatsDto?>(null) }
    var reviews by remember(userId) { mutableStateOf<List<ReviewDto>>(emptyList()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var showReportUser by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var reportReviewTarget by remember { mutableStateOf<ReviewDto?>(null) }
    var reportSubmitted by remember { mutableStateOf(false) }

    LaunchedEffect(userId) {
        loading = true
        runCatching { appViewModel.api.getUserProfile(userId) }.onSuccess { profile = it }
        runCatching { appViewModel.api.listUserReviews(userId) }.onSuccess { reviews = it }
        loading = false
    }

    val isSelf = userId == state.currentUser?.id
    val isFollowing = userId in state.followingUserIds
    val isBlocked = userId in state.prefs.blockedUserIds

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.close, tint = colors.ink)
                    }
                },
                title = {
                    Text(profile?.displayName ?: s.tabProfile, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                },
                actions = {
                    if (!isSelf) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, null, tint = colors.ink)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(s.reportUser, color = colors.destructive) },
                                    onClick = {
                                        showMenu = false
                                        showReportUser = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBlocked) s.unblockUser else s.blockUser, color = colors.destructive) },
                                    onClick = {
                                        showMenu = false
                                        if (isBlocked) appViewModel.unblockUser(userId) else showBlockConfirm = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (loading && profile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.court)
            }
            return@Scaffold
        }

        val p = profile
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            if (p != null) {
                VoiCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                    ) {
                        AvatarView(p.avatarUrl, p.initials, size = 64.dp)
                        Text(p.displayName, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                        val roleText = when {
                            p.hostedCount > 0 && p.joinedCount > 0 -> "${s.hosts} · ${s.players}"
                            p.hostedCount > 0 -> s.hosts
                            else -> s.players
                        }
                        Text(roleText, style = MaterialTheme.typography.bodySmall, color = colors.muted)

                        if (!isSelf) {
                            if (isFollowing) {
                                VoiTintedButton(
                                    text = s.following,
                                    onClick = { appViewModel.toggleFollowUser(userId) }
                                )
                            } else {
                                VoiProminentButton(
                                    text = s.follow,
                                    onClick = { appViewModel.toggleFollowUser(userId) }
                                )
                            }
                        }

                        Spacer(Modifier.height(VoiSpacing.xs))
                        HorizontalDivider(color = colors.line)
                        Spacer(Modifier.height(VoiSpacing.xs))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatColumn(p.hostedCount.toString(), s.hostedStat)
                            StatColumn(p.joinedCount.toString(), s.joinedStat)
                            StatColumn(
                                p.averageRating?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                s.ratingStat
                            )
                            StatColumn(p.reviewCount.toString(), s.reviewsStat)
                        }
                    }
                }
            }

            if (isBlocked) {
                VoiCard {
                    Text(s.userBlockedBanner, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    VoiTintedButton(text = s.unblockUser, onClick = { appViewModel.unblockUser(userId) })
                }
            } else {
                Text(s.reviewsStat, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                val visibleReviews = reviews.filter { r ->
                    r.author.id !in state.prefs.blockedUserIds && r.id !in state.prefs.reportedReviewIds
                }
                if (visibleReviews.isEmpty()) {
                    VoiCard {
                        Text(s.noReviewsYet, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    }
                } else {
                    visibleReviews.forEach { review ->
                        VoiCard(
                            modifier = Modifier.combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    if (review.author.id != state.currentUser?.id) {
                                        reportReviewTarget = review
                                    }
                                }
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                            ) {
                                AvatarView(review.author.avatarUrl, review.author.initials, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(review.author.displayName, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                    Text(
                                        text = VoiFormatters.formatDateLabel(review.createdAt, s.locale),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.muted
                                    )
                                }
                                Row {
                                    repeat(review.rating.coerceIn(1, 5)) {
                                        Icon(Icons.Rounded.Star, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            review.comment?.takeIf { it.isNotBlank() }?.let { comment ->
                                Spacer(Modifier.height(VoiSpacing.sm))
                                Text(comment, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportUser) {
        AlertDialog(
            onDismissRequest = { showReportUser = false },
            title = { Text(s.reportUser) },
            text = {
                Column {
                    listOf(s.spamOrScam, s.harassment, s.inappropriate).forEach { reason ->
                        TextButton(
                            onClick = {
                                showReportUser = false
                                reportSubmitted = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(reason, color = colors.destructive) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReportUser = false }) { Text(s.cancel) } }
        )
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("${s.blockUser}?") },
            text = { Text(s.blockConfirmBody) },
            confirmButton = {
                TextButton(onClick = {
                    appViewModel.blockUser(userId)
                    showBlockConfirm = false
                }) { Text(s.blockUser, color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { showBlockConfirm = false }) { Text(s.cancel) } }
        )
    }

    reportReviewTarget?.let { review ->
        AlertDialog(
            onDismissRequest = { reportReviewTarget = null },
            title = { Text(s.reportReview) },
            text = { Text(review.comment.orEmpty()) },
            confirmButton = {
                TextButton(onClick = {
                    appViewModel.reportReview(review.id)
                    reportReviewTarget = null
                    reportSubmitted = true
                }) { Text(s.reportReview, color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = {
                    appViewModel.blockUser(review.author.id)
                    reportReviewTarget = null
                }) { Text(s.blockUser, color = colors.destructive) }
            }
        )
    }

    if (reportSubmitted) {
        AlertDialog(
            onDismissRequest = { reportSubmitted = false },
            title = { Text(s.reportSubmittedTitle) },
            text = { Text(s.reportSubmittedBody) },
            confirmButton = { TextButton(onClick = { reportSubmitted = false }) { Text(s.ok) } }
        )
    }
}

@Composable
private fun StatColumn(value: String, label: String) {
    val colors = LocalVoiColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.muted)
    }
}
