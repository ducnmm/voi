package com.voi.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.CreateSessionRequest
import com.voi.app.core.model.SessionDto
import com.voi.app.core.model.SkillLevel
import com.voi.app.core.model.VenueDto
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.network.VoiApiClient
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class SessionFormMode { CREATE, EDIT, DUPLICATE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateSessionScreen(
    appViewModel: AppViewModel,
    mode: SessionFormMode = SessionFormMode.CREATE,
    sourceSession: SessionDto? = null,
    onDone: (SessionDto) -> Unit,
    onCancel: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()

    val defaultStart = remember(mode, sourceSession) {
        val base = sourceSession?.let { VoiFormatters.parseInstant(it.startsAt) }
        when (mode) {
            SessionFormMode.EDIT -> base ?: Instant.now().plus(24, ChronoUnit.HOURS)
            SessionFormMode.DUPLICATE -> (base ?: Instant.now().plus(24, ChronoUnit.HOURS)).plus(7, ChronoUnit.DAYS)
            SessionFormMode.CREATE -> Instant.now().plus(24, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS)
        }
    }
    val defaultEnd = remember(mode, sourceSession) {
        val base = sourceSession?.let { VoiFormatters.parseInstant(it.endsAt) }
        when (mode) {
            SessionFormMode.EDIT -> base ?: defaultStart.plus(2, ChronoUnit.HOURS)
            SessionFormMode.DUPLICATE -> (base ?: defaultStart.plus(2, ChronoUnit.HOURS)).plus(7, ChronoUnit.DAYS)
            SessionFormMode.CREATE -> defaultStart.plus(2, ChronoUnit.HOURS)
        }
    }

    var selectedGroupId by remember(state.groups, sourceSession) {
        mutableStateOf(sourceSession?.groupId ?: state.groups.firstOrNull()?.id.orEmpty())
    }
    var title by remember(sourceSession) { mutableStateOf(sourceSession?.title.orEmpty()) }
    var venueName by remember(sourceSession) { mutableStateOf(sourceSession?.venueName.orEmpty()) }
    var selectedVenue by remember(sourceSession) { mutableStateOf<VenueDto?>(sourceSession?.venue) }
    var venueSuggestions by remember { mutableStateOf<List<VenueDto>>(emptyList()) }
    var selectedSkills by remember(sourceSession) {
        mutableStateOf(
            sourceSession?.parsedSkillLevels?.toSet() ?: setOf(SkillLevel.TB)
        )
    }
    var imageUrls by remember(sourceSession) { mutableStateOf(sourceSession?.imageUrls ?: emptyList()) }
    var uploadingPhotos by remember { mutableStateOf(false) }

    var startsAt by remember { mutableStateOf(defaultStart) }
    var endsAt by remember { mutableStateOf(defaultEnd) }
    var repeatWeekly by remember { mutableStateOf(false) }

    var courtCount by remember(sourceSession) { mutableIntStateOf(sourceSession?.courtCount ?: 2) }
    var maxPlayers by remember(sourceSession) { mutableIntStateOf(sourceSession?.maxPlayers ?: 8) }

    var costTrackingEnabled by remember(sourceSession) {
        mutableStateOf(sourceSession?.costTrackingEnabled ?: true)
    }
    var fixedPriceMode by remember(sourceSession) {
        mutableStateOf(sourceSession == null || sourceSession.feePerPlayerVnd != null)
    }
    var feePerPlayerVnd by remember(sourceSession) {
        mutableIntStateOf(sourceSession?.feePerPlayerVnd ?: 80_000)
    }
    var feeTotalVnd by remember(sourceSession) {
        mutableIntStateOf(sourceSession?.feeTotalVnd ?: 240_000)
    }
    var shuttlecockCostVnd by remember(sourceSession) {
        mutableIntStateOf(sourceSession?.shuttlecockCostVnd ?: 60_000)
    }

    var submitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // 300ms debounced canonical venue search (matches iOS CreateSessionView)
    LaunchedEffect(venueName) {
        delay(300L)
        val q = venueName.trim().takeIf { it.isNotEmpty() }
        venueSuggestions = runCatching { appViewModel.api.searchVenues(query = q, limit = 20) }
            .getOrDefault(emptyList())
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uploadingPhotos = true
        errorMessage = null
        scope.launch {
            val uploaded = mutableListOf<String>()
            for (uri in uris.take(6)) {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull() ?: continue
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val ext = if (mime.contains("png")) "png" else "jpg"
                runCatching {
                    appViewModel.api.uploadImage(bytes, mime, "cover.$ext")
                }.onSuccess { uploaded += it }
                    .onFailure { errorMessage = it.message }
            }
            if (uploaded.isNotEmpty()) {
                imageUrls = uploaded.take(6)
            }
            uploadingPhotos = false
        }
    }

    val canSubmit = venueName.trim().isNotEmpty() &&
        startsAt.isBefore(endsAt) &&
        maxPlayers >= courtCount * 4 &&
        selectedGroupId.isNotEmpty() &&
        !submitting &&
        !uploadingPhotos

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = s.cancel,
                            tint = colors.ink
                        )
                    }
                },
                title = {
                    Text(
                        text = if (mode == SessionFormMode.EDIT) s.editSessionTitle else s.newSessionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink
                    )
                },
                actions = {
                    TextButton(
                        enabled = canSubmit,
                        onClick = {
                            submitting = true
                            errorMessage = null
                            scope.launch {
                                val normalizedSkills = SkillLevel.normalize(selectedSkills).map { it.name }
                                val result = if (mode == SessionFormMode.EDIT && sourceSession != null) {
                                    val patch = VoiApiClient.buildSessionPatchJson(
                                        title = title.trim().ifEmpty { venueName.trim() },
                                        startsAt = startsAt.toString(),
                                        endsAt = endsAt.toString(),
                                        venueName = venueName.trim(),
                                        venueId = selectedVenue?.id,
                                        courtCount = courtCount,
                                        maxPlayers = maxPlayers,
                                        skillLevels = SkillLevel.normalize(selectedSkills),
                                        costTrackingEnabled = costTrackingEnabled,
                                        fixedPriceMode = fixedPriceMode,
                                        feePerPlayerVnd = if (fixedPriceMode) feePerPlayerVnd else null,
                                        feeTotalVnd = if (!fixedPriceMode) feeTotalVnd else null,
                                        shuttlecockCostVnd = if (!fixedPriceMode) shuttlecockCostVnd else null,
                                        imageUrls = imageUrls
                                    )
                                    runCatching {
                                        val updated = appViewModel.api.updateSession(sourceSession.id, patch)
                                        appViewModel.upsertLocalSession(updated)
                                        updated
                                    }
                                } else {
                                    val req = CreateSessionRequest(
                                        title = title.trim().ifEmpty { venueName.trim() },
                                        startsAt = startsAt.toString(),
                                        endsAt = endsAt.toString(),
                                        venueName = venueName.trim(),
                                        venueId = selectedVenue?.id,
                                        courtCount = courtCount,
                                        maxPlayers = maxPlayers,
                                        feeTotalVnd = if (!fixedPriceMode) feeTotalVnd else null,
                                        shuttlecockCostVnd = if (!fixedPriceMode) shuttlecockCostVnd else null,
                                        skillLevels = normalizedSkills,
                                        costTrackingEnabled = costTrackingEnabled,
                                        feePerPlayerVnd = if (fixedPriceMode) feePerPlayerVnd else null,
                                        imageUrls = imageUrls
                                    )
                                    appViewModel.createSessionFlow(
                                        groupId = selectedGroupId,
                                        baseRequest = req,
                                        repeatWeekly = mode != SessionFormMode.EDIT && repeatWeekly
                                    )
                                }

                                result.onSuccess { created ->
                                    submitting = false
                                    onDone(created)
                                }.onFailure { err ->
                                    submitting = false
                                    errorMessage = err.message ?: s.somethingWentWrong
                                }
                            }
                        },
                        modifier = Modifier.testTag("create_session_submit")
                    ) {
                        if (submitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = if (mode == SessionFormMode.EDIT) s.save else s.create,
                                color = if (canSubmit) colors.court else colors.muted,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            errorMessage?.let { VoiErrorBanner(message = it) }

            // 1. Group picker (locked in Edit mode)
            if (state.groups.isNotEmpty()) {
                VoiCard {
                    Text(s.groupSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                    ) {
                        state.groups.forEach { group ->
                            FilterChip(
                                selected = selectedGroupId == group.id,
                                enabled = mode != SessionFormMode.EDIT,
                                onClick = { selectedGroupId = group.id },
                                label = { Text(group.name) },
                                colors = voiFilterChipColors()
                            )
                        }
                    }
                }
            }

            // 2. Session Info + Canonical Venue Picker + Multi-Skill
            VoiCard {
                Text(s.sessionSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text(s.titlePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_title_input")
                )
                Spacer(Modifier.height(VoiSpacing.sm))
                OutlinedTextField(
                    value = venueName,
                    onValueChange = {
                        venueName = it.take(120)
                        if (selectedVenue?.name != it) selectedVenue = null
                    },
                    label = { Text(s.venuePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_venue_input")
                )

                selectedVenue?.displayLocation?.let { addr ->
                    Spacer(Modifier.height(4.dp))
                    Text(text = addr, style = MaterialTheme.typography.bodySmall, color = colors.court)
                }

                if (venueSuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(VoiSpacing.md))
                    Text(s.venueBranchLabel, style = MaterialTheme.typography.labelMedium, color = colors.muted)
                    Spacer(Modifier.height(VoiSpacing.xs))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                    ) {
                        FilterChip(
                            selected = selectedVenue == null,
                            onClick = { selectedVenue = null },
                            label = { Text(s.useEnteredVenue) },
                            colors = voiFilterChipColors()
                        )
                        venueSuggestions.take(10).forEach { venue ->
                            val isSelected = selectedVenue?.id == venue.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedVenue = venue
                                    venueName = venue.name
                                },
                                label = {
                                    Text(
                                        text = listOfNotNull(venue.name, venue.district)
                                            .joinToString(" · ")
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                colors = voiFilterChipColors()
                            )
                        }
                    }
                }

                Spacer(Modifier.height(VoiSpacing.md))
                Text(s.levelLabel, style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Spacer(Modifier.height(VoiSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                ) {
                    SkillLevel.allOrdered.forEach { level ->
                        val active = level in selectedSkills
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedSkills = when {
                                    level == SkillLevel.OPEN -> setOf(SkillLevel.OPEN)
                                    active -> (selectedSkills - level).ifEmpty { setOf(SkillLevel.OPEN) }
                                    else -> (selectedSkills - SkillLevel.OPEN) + level
                                }
                            },
                            label = { Text(s.skillLabel(level)) },
                            colors = voiFilterChipColors()
                        )
                    }
                }
            }

            // 3. Photos (up to 6)
            VoiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.photosSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    if (uploadingPhotos) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(s.uploadingPhotos, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                    } else {
                        TextButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.addPhotos, color = colors.court)
                        }
                    }
                }
                if (imageUrls.isNotEmpty()) {
                    Spacer(Modifier.height(VoiSpacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                    ) {
                        imageUrls.forEachIndexed { idx, url ->
                            Box(modifier = Modifier.size(88.dp)) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(VoiRadius.control))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { imageUrls = imageUrls.filterIndexed { i, _ -> i != idx } },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Date & Time + Repeat Weekly (4 weeks)
            VoiCard {
                Text(s.timeSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                DateTimeRow(
                    label = s.startsLabel,
                    instant = startsAt,
                    zone = zone,
                    onPick = { newInstant ->
                        val duration = ChronoUnit.MINUTES.between(startsAt, endsAt).coerceAtLeast(60)
                        startsAt = newInstant
                        if (!endsAt.isAfter(newInstant)) {
                            endsAt = newInstant.plus(duration, ChronoUnit.MINUTES)
                        }
                    }
                )
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                DateTimeRow(
                    label = s.endsLabel,
                    instant = endsAt,
                    zone = zone,
                    onPick = { newInstant ->
                        if (newInstant.isAfter(startsAt)) {
                            endsAt = newInstant
                        }
                    }
                )
                if (mode != SessionFormMode.EDIT) {
                    HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.repeatWeekly, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        Switch(
                            checked = repeatWeekly,
                            onCheckedChange = { repeatWeekly = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.court
                            )
                        )
                    }
                }
            }

            // 5. Capacity
            VoiCard {
                Text(s.capacitySection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                StepperRow(
                    label = s.courtsLabel,
                    valueLabel = courtCount.toString(),
                    canDecrease = courtCount > 1,
                    canIncrease = courtCount < 8,
                    onDecrease = { courtCount -= 1 },
                    onIncrease = {
                        courtCount += 1
                        if (maxPlayers < courtCount * 4) maxPlayers = courtCount * 4
                    }
                )
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                StepperRow(
                    label = s.maxPlayersLabel,
                    valueLabel = maxPlayers.toString(),
                    canDecrease = maxPlayers > courtCount * 4,
                    canIncrease = maxPlayers < 80,
                    onDecrease = { maxPlayers -= 1 },
                    onIncrease = { maxPlayers += 1 }
                )
            }

            // 6. Cost (opt-in + fixed vs split)
            VoiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.costSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Switch(
                        checked = costTrackingEnabled,
                        onCheckedChange = { costTrackingEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.court
                        )
                    )
                }
                Text(s.trackCosts, style = MaterialTheme.typography.bodySmall, color = colors.muted)

                if (costTrackingEnabled) {
                    Spacer(Modifier.height(VoiSpacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                        FilterChip(
                            selected = fixedPriceMode,
                            onClick = { fixedPriceMode = true },
                            label = { Text(s.setPrice) },
                            colors = voiFilterChipColors()
                        )
                        FilterChip(
                            selected = !fixedPriceMode,
                            onClick = { fixedPriceMode = false },
                            label = { Text(s.splitCosts) },
                            colors = voiFilterChipColors()
                        )
                    }
                    Spacer(Modifier.height(VoiSpacing.sm))
                    if (fixedPriceMode) {
                        StepperRow(
                            label = s.pricePerPlayer,
                            valueLabel = VoiFormatters.formatVnd(feePerPlayerVnd, s.isVi),
                            canDecrease = feePerPlayerVnd >= 5_000,
                            canIncrease = feePerPlayerVnd <= 1_995_000,
                            onDecrease = { feePerPlayerVnd = (feePerPlayerVnd - 5_000).coerceAtLeast(0) },
                            onIncrease = { feePerPlayerVnd = (feePerPlayerVnd + 5_000).coerceAtMost(2_000_000) }
                        )
                    } else {
                        StepperRow(
                            label = s.courtFee,
                            valueLabel = VoiFormatters.formatVnd(feeTotalVnd, s.isVi),
                            canDecrease = feeTotalVnd >= 10_000,
                            canIncrease = feeTotalVnd <= 4_990_000,
                            onDecrease = { feeTotalVnd = (feeTotalVnd - 10_000).coerceAtLeast(0) },
                            onIncrease = { feeTotalVnd = (feeTotalVnd + 10_000).coerceAtMost(5_000_000) }
                        )
                        HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                        StepperRow(
                            label = s.shuttlecocks,
                            valueLabel = VoiFormatters.formatVnd(shuttlecockCostVnd, s.isVi),
                            canDecrease = shuttlecockCostVnd >= 10_000,
                            canIncrease = shuttlecockCostVnd <= 1_990_000,
                            onDecrease = { shuttlecockCostVnd = (shuttlecockCostVnd - 10_000).coerceAtLeast(0) },
                            onIncrease = { shuttlecockCostVnd = (shuttlecockCostVnd + 10_000).coerceAtMost(2_000_000) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateTimeRow(
    label: String,
    instant: Instant,
    zone: ZoneId,
    onPick: (Instant) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalVoiColors.current
    val zdt = instant.atZone(zone)
    val dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
            CapsuleLabel(
                text = zdt.format(dateFmt),
                modifier = Modifier.clickable {
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            val updated = ZonedDateTime.of(year, month + 1, day, zdt.hour, zdt.minute, 0, 0, zone)
                            onPick(updated.toInstant())
                        },
                        zdt.year,
                        zdt.monthValue - 1,
                        zdt.dayOfMonth
                    ).show()
                }
            )
            CapsuleLabel(
                text = zdt.format(timeFmt),
                modifier = Modifier.clickable {
                    TimePickerDialog(
                        context,
                        { _, hour, minute ->
                            val updated = zdt.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                            onPick(updated.toInstant())
                        },
                        zdt.hour,
                        zdt.minute,
                        true
                    ).show()
                }
            )
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueLabel: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            Text(
                valueLabel,
                style = MaterialTheme.typography.titleMedium,
                color = colors.court
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.fill)
            ) {
                Icon(
                    Icons.Rounded.Remove,
                    contentDescription = null,
                    tint = if (canDecrease) colors.ink else colors.muted
                )
            }
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.fill)
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = if (canIncrease) colors.ink else colors.muted
                )
            }
        }
    }
}
