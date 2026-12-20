package com.voi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.CourtDto
import com.voi.app.core.model.LineupAssignmentRequest
import com.voi.app.core.model.SessionDto
import com.voi.app.core.model.SessionParticipantDto
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LineupBoardScreen(
    sessionId: String,
    appViewModel: AppViewModel,
    onBack: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var session by remember(sessionId) { mutableStateOf<SessionDto?>(null) }
    var assignments by remember(sessionId) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sessionId) {
        runCatching { appViewModel.api.getSession(sessionId) }
            .onSuccess { loaded ->
                session = loaded
                assignments = loaded.courts.associate { court ->
                    court.id to court.lineupSlots.sortedBy { it.slotOrder }.map { it.participantId }
                }
            }
            .onFailure { error = it.message }
    }

    fun persist(nextMap: Map<String, List<String>>) {
        val current = session ?: return
        val previous = assignments
        assignments = nextMap
        error = null

        val payload = nextMap.flatMap { (courtId, participantIds) ->
            participantIds.take(4).mapIndexed { idx, pid ->
                LineupAssignmentRequest(
                    courtId = courtId,
                    participantId = pid,
                    slotOrder = idx + 1
                )
            }
        }
        scope.launch {
            runCatching { appViewModel.api.updateLineup(current.id, payload) }
                .onSuccess { updated ->
                    session = updated
                    appViewModel.upsertLocalSession(updated)
                }
                .onFailure { err ->
                    assignments = previous
                    error = err.message ?: s.somethingWentWrong
                }
        }
    }

    fun moveParticipant(participantId: String, targetCourtId: String?) {
        val next = assignments.mapValues { (_, list) -> list.filterNot { it == participantId } }.toMutableMap()
        if (targetCourtId != null) {
            val currentList = next[targetCourtId].orEmpty()
            if (currentList.size < 4) {
                next[targetCourtId] = currentList + participantId
            }
        }
        persist(next)
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.done, tint = colors.ink)
                    }
                },
                title = { Text(s.lineupTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
            )
        }
    ) { innerPadding ->
        val item = session
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            Text(s.lineupHint, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            error?.let { VoiErrorBanner(message = it) }

            if (item != null) {
                val participantById = item.joinedParticipants.associateBy { it.id }
                val courts = item.courts.sortedBy { it.sortOrder }
                val assignedIds = assignments.values.flatten().toSet()
                val bench = item.joinedParticipants.filter { it.id !in assignedIds }

                courts.forEach { court ->
                    val courtMembers = assignments[court.id].orEmpty().mapNotNull { participantById[it] }
                    VoiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(court.label, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Text(
                                text = "${courtMembers.size}/4",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (courtMembers.size >= 4) colors.accent else colors.court
                            )
                        }
                        Spacer(Modifier.height(VoiSpacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                        ) {
                            courtMembers.forEach { p ->
                                MovablePlayerChip(
                                    participant = p,
                                    currentCourtId = court.id,
                                    courts = courts,
                                    assignments = assignments,
                                    onMove = { dest -> moveParticipant(p.id, dest) }
                                )
                            }
                        }
                    }
                }

                VoiCard {
                    Text("${s.bench} (${bench.size})", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                    ) {
                        bench.forEach { p ->
                            MovablePlayerChip(
                                participant = p,
                                currentCourtId = null,
                                courts = courts,
                                assignments = assignments,
                                onMove = { dest -> moveParticipant(p.id, dest) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovablePlayerChip(
    participant: SessionParticipantDto,
    currentCourtId: String?,
    courts: List<CourtDto>,
    assignments: Map<String, List<String>>,
    onMove: (String?) -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(VoiRadius.compact))
                .background(colors.fill)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AvatarView(participant.user.avatarUrl, participant.user.initials, size = 28.dp)
            Text(
                text = participant.user.displayName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.ink
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            courts.filter { it.id != currentCourtId }.forEach { target ->
                val full = assignments[target.id].orEmpty().size >= 4
                DropdownMenuItem(
                    enabled = !full,
                    text = {
                        Text(
                            if (currentCourtId == null) s.assignTo(target.label) else s.moveTo(target.label)
                        )
                    },
                    onClick = {
                        expanded = false
                        onMove(target.id)
                    }
                )
            }
            if (currentCourtId != null) {
                DropdownMenuItem(
                    text = { Text(s.sendToBench, color = colors.destructive) },
                    onClick = {
                        expanded = false
                        onMove(null)
                    }
                )
            }
        }
    }
}
