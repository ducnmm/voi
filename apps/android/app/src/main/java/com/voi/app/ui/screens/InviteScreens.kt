package com.voi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.InvitePreviewDto
import com.voi.app.core.model.RsvpStatus
import com.voi.app.core.model.VoiDeepLink
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteShareSheet(
    title: String,
    detail: String,
    url: String,
    onDismiss: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = VoiSpacing.xl)
                .padding(bottom = VoiSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.ink, textAlign = TextAlign.Center)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.muted, textAlign = TextAlign.Center)

            QrCodeCard(content = url)

            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.muted,
                textAlign = TextAlign.Center
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
            ) {
                VoiTintedButton(
                    text = if (copied) s.copied else s.copyLink,
                    icon = Icons.Outlined.ContentCopy,
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Voi Invite", url))
                        copied = true
                    },
                    modifier = Modifier.weight(1f)
                )
                VoiProminentButton(
                    text = s.share,
                    icon = Icons.Outlined.Share,
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, title)
                            putExtra(Intent.EXTRA_TEXT, "$title\n$url")
                        }
                        context.startActivity(Intent.createChooser(intent, title))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteLookupSheet(
    initialToken: String,
    appViewModel: AppViewModel,
    onDismiss: () -> Unit,
    onJoinedSession: (String) -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var tokenInput by remember(initialToken) { mutableStateOf(initialToken) }
    var preview by remember(initialToken) { mutableStateOf<InvitePreviewDto?>(null) }
    var loading by remember { mutableStateOf(false) }
    var accepting by remember { mutableStateOf(false) }
    var accepted by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun lookup(raw: String) {
        val token = VoiDeepLink.extractInviteToken(raw)
        if (token.isEmpty()) return
        loading = true
        error = null
        scope.launch {
            runCatching { appViewModel.api.getInvite(token) }
                .onSuccess {
                    preview = it
                    loading = false
                }
                .onFailure {
                    loading = false
                    error = it.message ?: s.somethingWentWrong
                }
        }
    }

    LaunchedEffect(initialToken) {
        if (initialToken.isNotBlank()) lookup(initialToken)
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.openInviteTitle, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                TextButton(onClick = onDismiss) { Text(s.close, color = colors.court) }
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.court)
                }
            } else if (preview == null) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(s.inviteTokenPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { VoiErrorBanner(message = it) }
                VoiProminentButton(
                    text = s.lookUpInvite,
                    enabled = tokenInput.trim().isNotEmpty(),
                    onClick = { lookup(tokenInput) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val invite = preview!!
                val sess = invite.session
                if (sess != null) {
                    SessionCoverImage(
                        url = sess.resolvedImageUrls.firstOrNull(),
                        fallbackIndex = sess.coverFallbackIndex,
                        contentDescription = sess.displayTitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(VoiRadius.card))
                    )
                    Text(s.invitedToSession, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    Text(sess.displayTitle, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                        CapsuleLabel(text = sess.venueName)
                        CapsuleLabel(text = s.formatSkillLevels(sess.parsedSkillLevels))
                    }
                    Text(
                        text = "${VoiFormatters.formatDateLabel(sess.startsAt, s.locale)} · ${VoiFormatters.formatTimeRange(sess.startsAt, sess.endsAt, s.isVi)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink
                    )
                    Text(
                        text = "${s.joinedSummary(sess.summary.joinedPlayerCount, sess.maxPlayers)} · ${VoiFormatters.formatVnd(sess.effectivePerPlayerVnd, s.isVi)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                } else {
                    VoiCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                        ) {
                            Icon(Icons.Outlined.Groups, null, tint = colors.court, modifier = Modifier.size(44.dp))
                            Text(s.invitedToGroup, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            Text(invite.group?.name.orEmpty(), style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                        }
                    }
                }

                error?.let { VoiErrorBanner(message = it) }

                VoiProminentButton(
                    text = when {
                        accepted && sess != null -> s.joined
                        accepted -> s.joinedGroup
                        sess != null -> s.join
                        else -> s.joinGroup
                    },
                    loading = accepting,
                    enabled = !accepted,
                    onClick = {
                        if (!state.isAuthenticated) {
                            error = s.signInToAcceptInvite
                            return@VoiProminentButton
                        }
                        accepting = true
                        error = null
                        scope.launch {
                            runCatching {
                                val res = appViewModel.api.acceptInvite(invite.token)
                                if (sess != null) {
                                    appViewModel.api.rsvp(sess.id, RsvpStatus.JOINED)
                                }
                                appViewModel.reloadAll()
                                res
                            }.onSuccess {
                                accepting = false
                                accepted = true
                                if (sess != null) onJoinedSession(sess.id)
                            }.onFailure { err ->
                                accepting = false
                                error = err.message ?: s.somethingWentWrong
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
