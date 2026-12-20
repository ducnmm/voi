package com.voi.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.CommunityEffectiveStatus
import com.voi.app.core.model.CommunityListingDto
import com.voi.app.core.model.CommunityReportType
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityDetailScreen(
    listingId: String,
    appViewModel: AppViewModel,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cached = remember(listingId, state.communityListings) {
        state.communityListings.firstOrNull { it.id == listingId }
    }
    var listing by remember(listingId) { mutableStateOf(cached) }
    var loading by remember(listingId) { mutableStateOf(cached == null) }
    var error by remember(listingId) { mutableStateOf<String?>(null) }
    var showReportSheet by remember { mutableStateOf(false) }

    LaunchedEffect(listingId) {
        scope.launch { appViewModel.api.recordCommunityEvent(listingId, "VIEW") }
        runCatching { appViewModel.api.getCommunityListing(listingId) }
            .onSuccess {
                listing = it
                loading = false
            }
            .onFailure { err ->
                loading = false
                if (listing == null) error = err.message ?: s.somethingWentWrong
            }
    }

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
                        text = listing?.displayHeadline ?: s.communitySessionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        maxLines = 1
                    )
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

            error != null && listing == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(VoiSpacing.lg)
            ) {
                VoiErrorBanner(message = error.orEmpty())
            }

            listing != null -> {
                val item = listing!!
                val photos = item.resolvedImageUrls
                val statusColor = when (item.parsedStatus) {
                    CommunityEffectiveStatus.OPEN -> colors.court
                    CommunityEffectiveStatus.FULL -> colors.accent
                    CommunityEffectiveStatus.CANCELLED -> colors.destructive
                    CommunityEffectiveStatus.EXPIRED, CommunityEffectiveStatus.UNAVAILABLE -> colors.muted
                }
                val phoneForCall = VoiFormatters.normalizePhoneForCall(item.hostPhone)
                val zaloUrl = VoiFormatters.zaloUrlForPhone(item.hostPhone)
                val facebookUrl = VoiFormatters.safeFacebookUrl(item.sourceUrl)
                val mapsUrl = VoiFormatters.safeHttpUrl(item.venue.mapsUrl)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                ) {
                    // 1. Cover carousel (3-tier covers, no lastVerifiedAt timestamp shown)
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
                                    contentDescription = item.displayHeadline,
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
                                            .background(
                                                if (pagerState.currentPage == idx) Color.White
                                                else Color.White.copy(alpha = 0.5f)
                                            )
                                    )
                                }
                            }
                        }
                    } else {
                        SessionCoverImage(
                            url = photos.firstOrNull(),
                            fallbackIndex = item.coverFallbackIndex,
                            contentDescription = item.displayHeadline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = VoiSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                    ) {
                        // 2. Header Card
                        VoiCard {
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
                                        imageVector = Icons.Outlined.Public,
                                        contentDescription = null,
                                        tint = colors.muted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = item.source.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                                StatusPill(
                                    text = s.communityStatusText(item.parsedStatus),
                                    color = statusColor
                                )
                            }
                            Spacer(Modifier.height(VoiSpacing.sm))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(VoiSpacing.md))
                            Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                                CapsuleLabel(text = s.formatSkillLevels(item.parsedSkillLevels))
                                item.requestedPlayers?.takeIf { it > 0 }?.let { n ->
                                    CapsuleLabel(
                                        text = s.lookingFor(n),
                                        icon = Icons.Outlined.Groups
                                    )
                                }
                            }
                        }

                        // 3. Stale Banner (only when stale == true; never shows raw lastVerifiedAt)
                        if (item.stale) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(VoiRadius.control))
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .padding(VoiSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = s.staleBannerBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.ink
                                )
                            }
                        }

                        // 4. Schedule & Venue Card
                        VoiCard {
                            Text(
                                text = s.scheduleAndVenue,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(VoiSpacing.md))
                            DetailIconRow(
                                icon = Icons.Outlined.AccessTime,
                                label = s.timeLabel,
                                value = "${VoiFormatters.formatDateLabel(item.startsAt, s.locale, item.timeZone)} · ${VoiFormatters.formatTimeRange(item.startsAt, item.endsAt, s.isVi, item.timeZone)}"
                            )
                            HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                            DetailIconRow(
                                icon = Icons.Outlined.Payments,
                                label = s.feeLabel,
                                value = VoiFormatters.formatVnd(item.feeVnd, s.isVi)
                            )
                            HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                            DetailIconRow(
                                icon = Icons.Outlined.LocationOn,
                                label = s.venueTitle,
                                value = listOfNotNull(item.displayHeadline, item.venue.displayLocation)
                                    .joinToString("\n")
                            )

                            val verifiedCoord = item.verifiedLatLng
                            if (verifiedCoord != null) {
                                Spacer(Modifier.height(VoiSpacing.md))
                                VerifiedVenueMap(
                                    pins = listOf(
                                        MapPinItem(
                                            id = item.venue.id,
                                            title = item.displayHeadline,
                                            subtitle = item.venue.displayLocation.orEmpty(),
                                            lat = verifiedCoord.first,
                                            lng = verifiedCoord.second,
                                            isCommunity = true
                                        )
                                    ),
                                    interactive = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                )
                            }

                            if (mapsUrl != null || verifiedCoord != null) {
                                Spacer(Modifier.height(VoiSpacing.md))
                                VoiTintedButton(
                                    text = if (verifiedCoord != null) s.directions else s.findVenue,
                                    icon = Icons.Outlined.Directions,
                                    onClick = {
                                        val target = mapsUrl ?: verifiedCoord?.let {
                                            "https://www.google.com/maps/search/?api=1&query=${it.first},${it.second}"
                                        }
                                        if (target != null) openExternalUrl(context, target)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // 5. Post Details
                        item.description?.trim()?.takeIf { it.isNotEmpty() }?.let { desc ->
                            VoiCard {
                                Text(
                                    text = s.postDetails,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.ink
                                )
                                Spacer(Modifier.height(VoiSpacing.sm))
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink
                                )
                            }
                        }

                        // 6. Contact Host Card
                        VoiCard {
                            Text(
                                text = s.contactHost,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(VoiSpacing.xs))
                            Text(
                                text = item.organizerName?.takeIf { it.isNotBlank() } ?: s.postOrganizer,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink
                            )
                            Text(
                                text = s.contactHostHelper,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                            Spacer(Modifier.height(VoiSpacing.md))

                            Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                                if (zaloUrl != null) {
                                    if (item.isOpen) {
                                        VoiProminentButton(
                                            text = s.messageOnZalo,
                                            icon = Icons.Outlined.ChatBubbleOutline,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "ZALO") }
                                                openExternalUrl(context, zaloUrl)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        VoiTintedButton(
                                            text = s.messageOnZalo,
                                            icon = Icons.Outlined.ChatBubbleOutline,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "ZALO") }
                                                openExternalUrl(context, zaloUrl)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                if (phoneForCall != null) {
                                    val prominent = item.isOpen && zaloUrl == null
                                    if (prominent) {
                                        VoiProminentButton(
                                            text = s.callPhone(phoneForCall),
                                            icon = Icons.Outlined.Call,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "PHONE") }
                                                openExternalUrl(context, "tel:$phoneForCall")
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        VoiTintedButton(
                                            text = s.callPhone(phoneForCall),
                                            icon = Icons.Outlined.Call,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "PHONE") }
                                                openExternalUrl(context, "tel:$phoneForCall")
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                if (facebookUrl != null) {
                                    val prominent = item.isOpen && phoneForCall == null
                                    if (prominent) {
                                        VoiProminentButton(
                                            text = s.openOriginalPost,
                                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "SOURCE") }
                                                openExternalUrl(context, facebookUrl)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        VoiTintedButton(
                                            text = s.openOriginalPost,
                                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                            onClick = {
                                                scope.launch { appViewModel.api.recordCommunityEvent(item.id, "CONTACT", "SOURCE") }
                                                openExternalUrl(context, facebookUrl)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // 7. Provenance & Report Card
                        VoiCard {
                            Text(
                                text = s.sourceLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(VoiSpacing.xs))
                            Text(
                                text = item.source.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted
                            )
                            Spacer(Modifier.height(VoiSpacing.md))
                            VoiTintedButton(
                                text = s.reportWrongInfo,
                                tint = colors.destructive,
                                icon = Icons.Outlined.Flag,
                                onClick = { showReportSheet = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReportSheet && listing != null) {
        CommunityReportSheet(
            listingId = listing!!.id,
            appViewModel = appViewModel,
            onDismiss = { showReportSheet = false }
        )
    }
}

@Composable
private fun DetailIconRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.court,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.muted)
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommunityReportSheet(
    listingId: String,
    appViewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var selectedType by remember { mutableStateOf(CommunityReportType.WRONG_INFO) }
    var note by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(s.reportTitle, style = MaterialTheme.typography.headlineSmall, color = colors.ink)

            VoiCard(contentPadding = PaddingValues(vertical = VoiSpacing.sm)) {
                CommunityReportType.entries.forEachIndexed { idx, type ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = VoiSpacing.md, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedType == type,
                            onClick = { selectedType = type }
                        )
                        Text(
                            text = s.reportReasonLabel(type),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }
                    if (idx < CommunityReportType.entries.lastIndex) {
                        HorizontalDivider(color = colors.line)
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(1000) },
                label = { Text(s.reportNotePlaceholder) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = contact,
                onValueChange = { contact = it.take(200) },
                label = { Text(s.reportContactPlaceholder) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = s.reportPrivacyNote,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted
            )

            error?.let { VoiErrorBanner(message = it) }

            VoiProminentButton(
                text = s.submit,
                loading = submitting,
                containerColor = colors.destructive,
                onClick = {
                    submitting = true
                    error = null
                    scope.launch {
                        runCatching {
                            appViewModel.api.reportCommunityListing(
                                id = listingId,
                                type = selectedType,
                                note = note,
                                reporterContact = contact
                            )
                        }.onSuccess {
                            submitting = false
                            showSuccess = true
                        }.onFailure { err ->
                            submitting = false
                            error = err.message ?: s.somethingWentWrong
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showSuccess) {
        AlertDialog(
            onDismissRequest = {
                showSuccess = false
                onDismiss()
            },
            title = { Text(s.reportReceived) },
            text = { Text(s.reportReceivedBody) },
            confirmButton = {
                TextButton(onClick = {
                    showSuccess = false
                    onDismiss()
                }) { Text(s.ok) }
            }
        )
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
