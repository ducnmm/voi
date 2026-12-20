package com.voi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowCircleUp
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.NotificationType
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    appViewModel: AppViewModel,
    onOpenSession: (String) -> Unit,
    onOpenInviteLookup: () -> Unit,
    onRequestSignIn: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(state.isAuthenticated) {
        if (state.isAuthenticated) appViewModel.refreshNotifications()
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = onOpenInviteLookup) {
                        Icon(Icons.Outlined.Drafts, contentDescription = s.openInviteTitle, tint = colors.court)
                    }
                },
                title = {
                    Text(s.tabAlerts, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                },
                actions = {
                    if (state.isAuthenticated && state.alertsUnread > 0) {
                        TextButton(onClick = { appViewModel.markAllNotificationsRead() }) {
                            Text(s.markAllRead, color = colors.court)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!state.isAuthenticated) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                VoiEmptyState(
                    icon = Icons.Outlined.NotificationsOff,
                    title = s.tabAlerts,
                    subtitle = s.signInToUnlock,
                    actionLabel = s.signIn,
                    onAction = onRequestSignIn
                )
            }
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                scope.launch {
                    appViewModel.refreshNotifications()
                    refreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("notifications_screen")
        ) {
            if (state.notifications.isEmpty()) {
                VoiEmptyState(
                    icon = Icons.Outlined.NotificationsOff,
                    title = s.allCaughtUp
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = VoiSpacing.lg, vertical = VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                ) {
                    items(state.notifications, key = { it.id }) { item ->
                        val type = item.parsedType
                        val (icon, tint) = when (type) {
                            NotificationType.WAITLIST_PROMOTION -> Icons.Outlined.ArrowCircleUp to colors.accent
                            NotificationType.SESSION_CANCELLED -> Icons.Outlined.Cancel to colors.destructive
                            NotificationType.SESSION_CHANGED, NotificationType.SESSION_REMINDER ->
                                Icons.Outlined.Schedule to colors.court
                        }
                        val sessionTitle = item.session?.title ?: item.session?.venueName

                        VoiCard(
                            contentPadding = PaddingValues(VoiSpacing.md),
                            onClick = {
                                appViewModel.markNotificationRead(item.id)
                                item.session?.id?.let(onOpenSession)
                            },
                            modifier = Modifier.alpha(if (item.isRead) 0.7f else 1f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = s.notificationTitle(type),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.ink
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = VoiFormatters.formatRelativeTime(item.createdAt, s.isVi),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.muted
                                            )
                                            if (!item.isRead) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.accent)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = s.notificationBody(type, sessionTitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.muted
                                    )
                                }
                                IconButton(
                                    onClick = { appViewModel.dismissNotificationLocal(item.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = null,
                                        tint = colors.muted,
                                        modifier = Modifier.size(16.dp)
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
