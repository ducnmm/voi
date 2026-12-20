package com.voi.app.ui.screens

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.*
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionDetailScreen(
    sessionId: String,
    appViewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenChat: (ChatRoom) -> Unit,
    onOpenLineup: (SessionDto) -> Unit,
    onOpenEdit: (SessionDto) -> Unit,
    onOpenDuplicate: (SessionDto) -> Unit,
    onOpenPerson: (String) -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cached = remember(sessionId, state.nativeSessions, state.pastSessions) {
        state.nativeSessions.firstOrNull { it.id == sessionId }
            ?: state.pastSessions.firstOrNull { it.id == sessionId }
    }
    var session by remember(sessionId) { mutableStateOf(cached) }
    var results by remember(sessionId) { mutableStateOf<List<MatchResultDto>>(emptyList()) }
    var loading by remember(sessionId) { mutableStateOf(cached == null) }
    var mutating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showMenu by remember { mutableStateOf(false) }
    var showCancelConfirm by remember { mutableStateOf(false) }
    var showQrShare by remember { mutableStateOf(false) }
    var showAddScore by remember { mutableStateOf(false) }
    var reviewSubject by remember { mutableStateOf<UserSummaryDto?>(null) }

    fun reload() {
        scope.launch {
            runCatching { appViewModel.api.getSession(sessionId) }
                .onSuccess {
                    session = it
                    appViewModel.upsertLocalSession(it)
                    loading = false
                }
                .onFailure {
                    loading = false
                    if (session == null) errorMessage = it.message ?: s.somethingWentWrong
                }
            runCatching { appViewModel.api.listResults(sessionId) }
                .onSuccess { results = it }
        }
    }

    LaunchedEffect(sessionId) { reload() }

    val currentUserId = state.currentUser?.id.orEmpty()
    val isSaved = sessionId in state.savedSessionIds
    val item = session
    val isHost = item != null && currentUserId.isNotEmpty() && item.hostUserId == currentUserId
    val myParticipant = item?.participants?.firstOrNull { it.userId == currentUserId }
    val isCheckedInAttendee = myParticipant?.isCheckedIn == true
    val inviteUrl = item?.inviteUrlToken?.takeIf { it.isNotBlank() }?.let { "voi://join/session/$it" }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = s.close,
                            tint = colors.ink
                        )
                    }
                },
                title = {
                    Text(
                        text = item?.displayTitle ?: s.tabSessions,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (item != null && state.isAuthenticated) {
                        IconButton(onClick = { appViewModel.toggleSavedSession(item.id) }) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = s.savedOnly,
                                tint = if (isSaved) colors.court else colors.ink
                            )
                        }
                        IconButton(
                            onClick = { onOpenChat(ChatRoom.Session(item.id, item.displayTitle)) },
                            modifier = Modifier.testTag("session_detail_chat_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = s.tabMessages,
                                tint = colors.ink
                            )
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = null, tint = colors.ink)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                if (inviteUrl != null) {
                                    DropdownMenuItem(
                                        text = { Text(s.qrJoinSession) },
                                        leadingIcon = { Icon(Icons.Outlined.QrCode2, null) },
                                        onClick = {
                                            showMenu = false
                                            showQrShare = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(s.addToCalendar) },
                                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                                    onClick = {
                                        showMenu = false
                                        val startMs = VoiFormatters.parseInstant(item.startsAt)?.toEpochMilli()
                                        val endMs = VoiFormatters.parseInstant(item.endsAt)?.toEpochMilli()
                                        val calIntent = Intent(Intent.ACTION_INSERT).apply {
                                            data = CalendarContract.Events.CONTENT_URI
                                            putExtra(CalendarContract.Events.TITLE, item.displayTitle)
                                            putExtra(CalendarContract.Events.EVENT_LOCATION, item.venueName)
                                            if (startMs != null) putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                                            if (endMs != null) putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
                                        }
                                        runCatching { context.startActivity(calIntent) }
                                    }
                                )
                                if (isHost) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(s.edit) },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                        onClick = {
                                            showMenu = false
                                            onOpenEdit(item)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(s.duplicateNextWeek) },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                        onClick = {
                                            showMenu = false
                                            onOpenDuplicate(item)
                                        }
                                    )
                                    if (!item.isCancelled) {
                                        DropdownMenuItem(
                                            text = { Text(s.cancelSession, color = colors.destructive) },
                                            leadingIcon = { Icon(Icons.Outlined.Cancel, null, tint = colors.destructive) },
                                            onClick = {
                                                showMenu = false
                                                showCancelConfirm = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.court)
            }

            item == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(VoiSpacing.lg)
            ) {
                VoiErrorBanner(message = errorMessage ?: s.somethingWentWrong, onRetry = { reload() }, retryLabel = s.retry)
            }

            else -> {
                val photos = item.resolvedImageUrls
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 36.dp)
                        .testTag("session_detail_screen"),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                ) {
                    // 1. Cancelled Banner
                    if (item.isCancelled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = VoiSpacing.lg)
                                .clip(RoundedCornerShape(VoiRadius.control))
                                .background(colors.destructive.copy(alpha = 0.14f))
                                .padding(VoiSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                        ) {
                            Icon(Icons.Outlined.Cancel, null, tint = colors.destructive)
                            Text(s.sessionCancelledBanner, color = colors.destructive, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // 2. Gallery / 3-tier Cover
                    if (photos.size > 1) {
                        val pagerState = rememberPagerState(pageCount = { photos.size })
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        ) {
                            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                                SessionCoverImage(
                                    url = photos[page],
                                    fallbackIndex = item.coverFallbackIndex,
                                    contentDescription = item.displayTitle,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repeat(photos.size) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .size(if (pagerState.currentPage == idx) 8.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(if (pagerState.currentPage == idx) Color.White else Color.White.copy(alpha = 0.5f))
                                    )
                                }
                            }
                        }
                    } else {
                        SessionCoverImage(
                            url = photos.firstOrNull(),
                            fallbackIndex = item.coverFallbackIndex,
                            contentDescription = item.displayTitle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(205.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = VoiSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                    ) {
                        // 3. Summary Card
                        VoiCard {
                            Text(
                                text = item.venueName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.ink
                            )
                            item.group?.name?.let { gName ->
                                Text(text = gName, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            }
                            Spacer(Modifier.height(VoiSpacing.md))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                            ) {
                                CapsuleLabel(text = s.joinedSummary(item.summary.joinedPlayerCount, item.maxPlayers))
                                CapsuleLabel(text = s.waitingSummary(item.summary.waitlistCount))
                                CapsuleLabel(text = s.formatSkillLevels(item.parsedSkillLevels))
                            }
                            Spacer(Modifier.height(VoiSpacing.md))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.AccessTime, null, tint = colors.court, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${VoiFormatters.formatDateLabel(item.startsAt, s.locale)} · ${VoiFormatters.formatTimeRange(item.startsAt, item.endsAt, s.isVi)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink
                                )
                            }
                        }

                        // 4. Venue Map Card
                        VoiCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.venueTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                    Text(
                                        text = item.venue?.displayLocation ?: item.venueName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                                val coord = item.verifiedLatLng
                                TextButton(
                                    onClick = {
                                        val url = item.venue?.mapsUrl
                                            ?: coord?.let { "https://www.google.com/maps/dir/?api=1&destination=${it.first},${it.second}" }
                                            ?: "https://www.google.com/maps/search/?api=1&query=${URLEncoder.encode(item.venueName, "UTF-8")}"
                                        openExternalUrl(context, url)
                                    }
                                ) {
                                    Icon(Icons.Outlined.Directions, null, tint = colors.court, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (coord != null) s.directions else s.findVenue,
                                        color = colors.court
                                    )
                                }
                            }
                            val coord = item.verifiedLatLng
                            if (coord != null) {
                                Spacer(Modifier.height(VoiSpacing.sm))
                                VerifiedVenueMap(
                                    pins = listOf(
                                        MapPinItem(
                                            id = item.id,
                                            title = item.venueName,
                                            subtitle = item.displayTitle,
                                            lat = coord.first,
                                            lng = coord.second,
                                            isCommunity = false
                                        )
                                    ),
                                    interactive = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                )
                            } else {
                                Spacer(Modifier.height(VoiSpacing.xs))
                                Text(
                                    text = s.unverifiedCoordsNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted
                                )
                            }
                        }

                        // 5. RSVP Controls Card
                        if (state.isAuthenticated) {
                            VoiCard {
                                Text(s.yourRsvp, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(Modifier.height(VoiSpacing.sm))
                                val statusBanner = when {
                                    item.isCancelled -> s.sessionCancelledBanner
                                    myParticipant?.parsedRsvp == RsvpStatus.JOINED -> s.rsvpStatusJoined
                                    myParticipant?.parsedRsvp == RsvpStatus.WAITLISTED ->
                                        s.waitlistPositionText(myParticipant.waitlistPosition ?: 1)
                                    myParticipant?.parsedRsvp == RsvpStatus.MAYBE -> s.rsvpStatusMaybe
                                    myParticipant?.parsedRsvp == RsvpStatus.DECLINED -> s.rsvpStatusDeclined
                                    item.summary.availableSlots <= 0 -> s.rsvpStatusFull
                                    else -> s.rsvpStatusOpen
                                }
                                Text(
                                    text = statusBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted
                                )
                                Spacer(Modifier.height(VoiSpacing.md))

                                val isJoinedOrWaitlist =
                                    myParticipant?.parsedRsvp == RsvpStatus.JOINED ||
                                        myParticipant?.parsedRsvp == RsvpStatus.WAITLISTED
                                val joinLabel = when {
                                    myParticipant?.parsedRsvp == RsvpStatus.JOINED -> s.joined
                                    myParticipant?.parsedRsvp == RsvpStatus.WAITLISTED -> s.onWaitlist
                                    item.summary.availableSlots <= 0 -> s.joinWaitlist
                                    else -> s.join
                                }

                                fun submitRsvp(status: RsvpStatus) {
                                    mutating = true
                                    scope.launch {
                                        runCatching { appViewModel.api.rsvp(item.id, status).session }
                                            .onSuccess { updated ->
                                                session = updated
                                                appViewModel.upsertLocalSession(updated)
                                            }
                                            .onFailure { errorMessage = it.message ?: s.somethingWentWrong }
                                        mutating = false
                                    }
                                }

                                VoiProminentButton(
                                    text = joinLabel,
                                    loading = mutating,
                                    enabled = !item.isCancelled && !isJoinedOrWaitlist,
                                    onClick = { submitRsvp(RsvpStatus.JOINED) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("rsvp_join_btn")
                                )
                                Spacer(Modifier.height(VoiSpacing.sm))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                ) {
                                    VoiTintedButton(
                                        text = s.maybe,
                                        enabled = !item.isCancelled && !mutating,
                                        tint = if (myParticipant?.parsedRsvp == RsvpStatus.MAYBE) colors.accent else colors.court,
                                        onClick = { submitRsvp(RsvpStatus.MAYBE) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    VoiTintedButton(
                                        text = s.cantGo,
                                        enabled = !item.isCancelled && !mutating,
                                        tint = colors.destructive,
                                        onClick = { submitRsvp(RsvpStatus.DECLINED) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 6. Cost Split Card (strictly gated on costTrackingEnabled)
                        if (item.costTrackingEnabled) {
                            VoiCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(s.costSplitTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                    Text(
                                        text = s.paidFraction(item.paidCount, item.summary.joinedPlayerCount),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.court
                                    )
                                }
                                Spacer(Modifier.height(VoiSpacing.md))

                                if (item.feePerPlayerVnd == null) {
                                    CostRow(s.courtFee, VoiFormatters.formatVnd(item.feeTotalVnd ?: 0, s.isVi))
                                    CostRow(s.shuttlecocks, VoiFormatters.formatVnd(item.shuttlecockCostVnd ?: 0, s.isVi))
                                    HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.xs))
                                    CostRow(s.total, VoiFormatters.formatVnd(item.summary.totalCostVnd, s.isVi), bold = true)
                                }
                                CostRow(
                                    s.perPlayer,
                                    VoiFormatters.formatVnd(item.effectivePerPlayerVnd, s.isVi),
                                    bold = true,
                                    highlight = true
                                )

                                if (myParticipant?.parsedRsvp == RsvpStatus.JOINED &&
                                    myParticipant.parsedPayment != PaymentStatus.PAID &&
                                    item.effectivePerPlayerVnd != null
                                ) {
                                    Spacer(Modifier.height(VoiSpacing.sm))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(VoiRadius.compact))
                                            .background(colors.fill)
                                            .padding(VoiSpacing.md)
                                    ) {
                                        Text(
                                            text = s.unpaidShareNote(VoiFormatters.formatVnd(item.effectivePerPlayerVnd, s.isVi)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted
                                        )
                                    }
                                }

                                if (item.joinedParticipants.isNotEmpty()) {
                                    Spacer(Modifier.height(VoiSpacing.md))
                                    HorizontalDivider(color = colors.line)
                                    Spacer(Modifier.height(VoiSpacing.sm))
                                    item.joinedParticipants.forEach { p ->
                                        val isPaid = p.parsedPayment == PaymentStatus.PAID
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(VoiRadius.compact))
                                                .then(
                                                    if (isHost) Modifier.clickable {
                                                        val next = if (isPaid) PaymentStatus.UNPAID else PaymentStatus.PAID
                                                        scope.launch {
                                                            runCatching { appViewModel.api.updatePayment(item.id, p.id, next) }
                                                                .onSuccess {
                                                                    session = it
                                                                    appViewModel.upsertLocalSession(it)
                                                                }
                                                                .onFailure { errorMessage = it.message }
                                                        }
                                                    } else Modifier
                                                )
                                                .padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                            ) {
                                                AvatarView(p.user.avatarUrl, p.user.initials, size = 32.dp)
                                                Text(p.user.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isPaid) s.paid else s.unpaid,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (isPaid) colors.success else colors.muted
                                                )
                                                Icon(
                                                    imageVector = if (isPaid) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                                    contentDescription = null,
                                                    tint = if (isPaid) colors.success else colors.muted,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 7. Lineup Preview Card
                        VoiCard {
                            VoiSectionHeader(
                                title = s.lineupTitle,
                                trailing = if (isHost) {
                                    {
                                        TextButton(
                                            onClick = { onOpenLineup(item) },
                                            modifier = Modifier.testTag("lineup_edit_btn")
                                        ) {
                                            Text(s.edit, color = colors.court)
                                        }
                                    }
                                } else null
                            )
                            Spacer(Modifier.height(VoiSpacing.sm))

                            val assignedIds = item.courts.flatMap { c -> c.lineupSlots.map { it.participantId } }.toSet()
                            val benchPlayers = item.joinedParticipants.filter { it.id !in assignedIds }

                            item.courts.sortedBy { it.sortOrder }.forEach { court ->
                                Text(
                                    text = "${court.label} (${court.lineupSlots.size}/4)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.muted,
                                    modifier = Modifier.padding(top = VoiSpacing.sm, bottom = VoiSpacing.xs)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                ) {
                                    court.lineupSlots.sortedBy { it.slotOrder }.forEach { slot ->
                                        PlayerChip(
                                            avatarUrl = slot.user.avatarUrl,
                                            initials = slot.user.initials,
                                            name = slot.user.displayName,
                                            onClick = { onOpenPerson(slot.user.id) }
                                        )
                                    }
                                }
                            }

                            if (benchPlayers.isNotEmpty()) {
                                Text(
                                    text = s.notAssigned,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.muted,
                                    modifier = Modifier.padding(top = VoiSpacing.md, bottom = VoiSpacing.xs)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                ) {
                                    benchPlayers.forEach { p ->
                                        PlayerChip(
                                            avatarUrl = p.user.avatarUrl,
                                            initials = p.user.initials,
                                            name = p.user.displayName,
                                            onClick = { onOpenPerson(p.user.id) }
                                        )
                                    }
                                }
                            }
                        }

                        // 8. Host Attendance / Check-in Card
                        if (isHost && item.joinedParticipants.isNotEmpty()) {
                            VoiCard {
                                Text(s.attendanceTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(Modifier.height(VoiSpacing.sm))
                                item.joinedParticipants.forEach { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                scope.launch {
                                                    runCatching {
                                                        if (p.isCheckedIn) {
                                                            appViewModel.api.undoCheckIn(item.id, p.id)
                                                        } else {
                                                            appViewModel.api.checkIn(item.id, p.id)
                                                        }
                                                    }.onSuccess {
                                                        session = it
                                                        appViewModel.upsertLocalSession(it)
                                                    }.onFailure { errorMessage = it.message }
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                        ) {
                                            AvatarView(p.user.avatarUrl, p.user.initials, size = 32.dp)
                                            Text(p.user.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                        }
                                        StatusPill(
                                            text = if (p.isCheckedIn) s.checkedIn else s.markPresent,
                                            color = if (p.isCheckedIn) colors.success else colors.court
                                        )
                                    }
                                }
                            }
                        }

                        // 9. Match Results Card
                        VoiCard {
                            VoiSectionHeader(
                                title = s.matchResultsTitle,
                                trailing = if (isHost || myParticipant?.parsedRsvp == RsvpStatus.JOINED) {
                                    {
                                        TextButton(onClick = { showAddScore = true }) {
                                            Text(s.add, color = colors.court)
                                        }
                                    }
                                } else null
                            )
                            Spacer(Modifier.height(VoiSpacing.sm))
                            if (results.isEmpty()) {
                                Text(s.noResultsYet, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            } else {
                                results.forEachIndexed { idx, res ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(res.label, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                        Text(
                                            text = "${res.scoreA} – ${res.scoreB}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.court
                                        )
                                    }
                                    if (idx < results.lastIndex) HorizontalDivider(color = colors.line)
                                }
                            }
                        }

                        // 10. Rate Players (strictly gated on attendee check-in)
                        val coPlayers = item.joinedParticipants.filter { it.userId != currentUserId }
                        if (isCheckedInAttendee && coPlayers.isNotEmpty()) {
                            VoiCard {
                                Text(s.ratePlayersTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(Modifier.height(VoiSpacing.sm))
                                coPlayers.forEach { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                        ) {
                                            AvatarView(p.user.avatarUrl, p.user.initials, size = 34.dp)
                                            Text(p.user.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                        }
                                        VoiTintedButton(
                                            text = s.rate,
                                            onClick = { reviewSubject = p.user }
                                        )
                                    }
                                }
                            }
                        }

                        // 11. Waitlist Card
                        if (item.waitlistedParticipants.isNotEmpty()) {
                            VoiCard {
                                Text(s.waitlistTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(Modifier.height(VoiSpacing.sm))
                                item.waitlistedParticipants.forEachIndexed { index, p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                                    ) {
                                        StatusPill(text = "#${p.waitlistPosition ?: (index + 1)}", color = colors.accent)
                                        Text(
                                            text = p.user.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.ink,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = s.skillLabel(p.user.skillLevel),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.muted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCancelConfirm && item != null) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text(s.cancelSession) },
            text = { Text(s.cancelSessionConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        scope.launch {
                            runCatching { appViewModel.api.cancelSession(item.id) }
                                .onSuccess {
                                    session = it
                                    appViewModel.upsertLocalSession(it)
                                }
                                .onFailure { errorMessage = it.message }
                        }
                    }
                ) { Text(s.cancelSession, color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) { Text(s.cancel) }
            }
        )
    }

    if (showQrShare && item != null && inviteUrl != null) {
        InviteShareSheet(
            title = s.joinNamed(item.displayTitle),
            detail = s.shareInviteDetail,
            url = inviteUrl,
            onDismiss = { showQrShare = false }
        )
    }

    if (showAddScore && item != null) {
        AddScoreDialog(
            onSubmit = { label, scoreA, scoreB ->
                showAddScore = false
                scope.launch {
                    runCatching { appViewModel.api.addResult(item.id, label, scoreA, scoreB) }
                        .onSuccess { results = results + it }
                        .onFailure { errorMessage = it.message }
                }
            },
            onDismiss = { showAddScore = false }
        )
    }

    reviewSubject?.let { subject ->
        if (item != null) {
            WriteReviewDialog(
                subjectName = subject.displayName,
                onSubmit = { rating, comment ->
                    reviewSubject = null
                    scope.launch {
                        runCatching {
                            appViewModel.api.createReview(item.id, subject.id, rating, comment)
                        }.onFailure { errorMessage = it.message }
                    }
                },
                onDismiss = { reviewSubject = null }
            )
        }
    }

    if (errorMessage != null && item != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text(s.somethingWentWrong) },
            text = { Text(errorMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) { Text(s.ok) }
            }
        )
    }
}

@Composable
private fun CostRow(
    label: String,
    value: String,
    bold: Boolean = false,
    highlight: Boolean = false
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (bold) colors.ink else colors.muted
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (highlight) colors.court else colors.ink
        )
    }
}

@Composable
private fun PlayerChip(
    avatarUrl: String?,
    initials: String,
    name: String,
    onClick: () -> Unit
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(VoiRadius.compact))
            .background(colors.fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AvatarView(avatarUrl, initials, size = 26.dp)
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddScoreDialog(
    onSubmit: (String, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    var label by remember { mutableStateOf("Court 1") }
    var scoreA by remember { mutableIntStateOf(21) }
    var scoreB by remember { mutableIntStateOf(15) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.addScoreTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text(s.matchLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ScoreStepper(s.teamA, scoreA, { scoreA = (scoreA - 1).coerceAtLeast(0) }, { scoreA = (scoreA + 1).coerceAtMost(30) })
                ScoreStepper(s.teamB, scoreB, { scoreB = (scoreB - 1).coerceAtLeast(0) }, { scoreB = (scoreB + 1).coerceAtMost(30) })
            }
        },
        confirmButton = {
            TextButton(
                enabled = label.trim().isNotEmpty(),
                onClick = { onSubmit(label.trim(), scoreA, scoreB) }
            ) { Text(s.save, color = colors.court) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
private fun ScoreStepper(
    label: String,
    score: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
        ) {
            IconButton(onClick = onMinus) { Icon(Icons.Rounded.Remove, null) }
            Text(score.toString(), style = MaterialTheme.typography.titleMedium, color = colors.court)
            IconButton(onClick = onPlus) { Icon(Icons.Rounded.Add, null) }
        }
    }
}

@Composable
private fun WriteReviewDialog(
    subjectName: String,
    onSubmit: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${s.writeReviewTitle} · $subjectName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    for (star in 1..5) {
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(500) },
                    placeholder = { Text(s.reviewPlaceholder) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = comment.trim().isNotEmpty(),
                onClick = { onSubmit(rating, comment.trim()) }
            ) { Text(s.submit, color = colors.court) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}
