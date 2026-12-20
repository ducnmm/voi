package com.voi.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.ChatMessageDto
import com.voi.app.core.model.ChatRoom
import com.voi.app.core.model.SessionBadgeState
import com.voi.app.core.model.UserSummaryDto
import com.voi.app.core.model.VoiFormatters
import com.voi.app.core.network.VoiChatSocket
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    appViewModel: AppViewModel,
    onOpenRoom: (ChatRoom) -> Unit,
    onRequestSignIn: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var showNewGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.isAuthenticated) {
        if (state.isAuthenticated) appViewModel.refreshBadges()
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                title = {
                    Text(s.tabMessages, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                },
                actions = {
                    if (state.isAuthenticated) {
                        IconButton(onClick = { showNewGroupDialog = true }) {
                            Icon(Icons.Rounded.AddCircle, contentDescription = s.createGroupTitle, tint = colors.court)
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
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = s.tabMessages,
                    subtitle = s.signInToUnlock,
                    actionLabel = s.signIn,
                    onAction = onRequestSignIn
                )
            }
            return@Scaffold
        }

        val combinedSessions = remember(state.nativeSessions, state.pastSessions) {
            val seen = mutableSetOf<String>()
            val upcoming = state.nativeSessions.filter { seen.add(it.id) }
            val past = state.pastSessions.filter { seen.add(it.id) }
            upcoming + past
        }
        val unreadRooms = state.unreadChatRooms

        PullToRefreshBox(
            isRefreshing = state.isRefreshingFeed,
            onRefresh = { scope.launch { appViewModel.reloadAll() } },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("messages_screen")
        ) {
            if (state.groups.isEmpty() && combinedSessions.isEmpty()) {
                VoiEmptyState(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = s.noChatsYet
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = VoiSpacing.lg, vertical = VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                ) {
                    if (state.groups.isNotEmpty()) {
                        item(key = "hdr-groups") {
                            Text(
                                text = s.groupsTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.muted,
                                modifier = Modifier.padding(top = VoiSpacing.xs, bottom = 2.dp)
                            )
                        }
                        items(state.groups, key = { "group:${it.id}" }) { group ->
                            val room = ChatRoom.Group(group.id, group.name)
                            val unread = room.roomId in unreadRooms
                            VoiCard(
                                contentPadding = PaddingValues(VoiSpacing.md),
                                onClick = { onOpenRoom(room) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(colors.court.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Groups, null, tint = colors.court)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = s.groupSubtitle(group.memberCount, group.upcomingSessionCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted
                                        )
                                    }
                                    if (unread) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (combinedSessions.isNotEmpty()) {
                        item(key = "hdr-sessions") {
                            Text(
                                text = s.tabSessions,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.muted,
                                modifier = Modifier.padding(top = VoiSpacing.md, bottom = 2.dp)
                            )
                        }
                        items(combinedSessions, key = { "session:${it.id}" }) { session ->
                            val room = ChatRoom.Session(session.id, session.displayTitle)
                            val unread = room.roomId in unreadRooms
                            val ended = session.badgeState() == SessionBadgeState.ENDED || session.isCancelled
                            VoiCard(
                                contentPadding = PaddingValues(VoiSpacing.md),
                                onClick = { onOpenRoom(room) },
                                modifier = Modifier.alpha(if (ended) 0.7f else 1f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(colors.fill),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.SportsTennis, null, tint = colors.court)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.displayTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${VoiFormatters.formatDateLabel(session.startsAt, s.locale)} · ${session.venueName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (unread) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent)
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

    if (showNewGroupDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var creating by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!creating) showNewGroupDialog = false },
            title = { Text(s.createGroupTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        label = { Text(s.groupNamePlaceholder) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it.take(280) },
                        label = { Text(s.groupDescPlaceholder) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty() && !creating,
                    onClick = {
                        creating = true
                        scope.launch {
                            appViewModel.createGroup(name, desc)
                            creating = false
                            showNewGroupDialog = false
                        }
                    }
                ) { Text(s.create, color = colors.court) }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    room: ChatRoom,
    appViewModel: AppViewModel,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember(room.roomId) { mutableStateOf<List<ChatMessageDto>>(emptyList()) }
    var olderCursor by remember(room.roomId) { mutableStateOf<String?>(null) }
    var loadingOlder by remember(room.roomId) { mutableStateOf(false) }
    var draft by remember(room.roomId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    var shareUrl by remember { mutableStateOf<String?>(null) }
    var shareError by remember { mutableStateOf<String?>(null) }
    var actionTarget by remember { mutableStateOf<ChatMessageDto?>(null) }
    var reportTarget by remember { mutableStateOf<ChatMessageDto?>(null) }
    var blockTarget by remember { mutableStateOf<UserSummaryDto?>(null) }
    var reportSubmitted by remember { mutableStateOf(false) }

    fun mergeMessages(incoming: List<ChatMessageDto>) {
        val byId = LinkedHashMap<String, ChatMessageDto>()
        (messages + incoming).forEach { byId[it.id] = it }
        messages = byId.values.sortedBy {
            VoiFormatters.parseInstant(it.createdAt)?.toEpochMilli() ?: 0L
        }
    }

    LaunchedEffect(room.roomId) {
        appViewModel.markChatRead(room.roomId)
        runCatching { appViewModel.api.listMessages(room, limit = 30) }
            .onSuccess { res ->
                mergeMessages(res.messages)
                olderCursor = res.olderCursor
            }
    }

    DisposableEffect(room.roomId) {
        val socket = VoiChatSocket(
            api = appViewModel.api,
            room = room,
            scope = scope,
            onMessage = { incoming ->
                scope.launch {
                    mergeMessages(listOf(incoming))
                    appViewModel.markChatRead(room.roomId)
                }
            },
            onReconnected = {
                scope.launch {
                    runCatching { appViewModel.api.listMessages(room, limit = 30) }
                        .onSuccess { mergeMessages(it.messages) }
                }
            }
        )
        socket.start()
        onDispose { socket.stop() }
    }

    val visibleMessages = remember(messages, state.prefs.blockedUserIds, state.prefs.reportedMessageIds) {
        messages.filter { msg ->
            msg.author.id !in state.prefs.blockedUserIds && msg.id !in state.prefs.reportedMessageIds
        }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    val myId = state.currentUser?.id.orEmpty()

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
                        text = room.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (room is ChatRoom.Group) {
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { appViewModel.api.createGroupInvite(room.groupId) }
                                    .onSuccess { shareUrl = it.inviteUrl }
                                    .onFailure { shareError = it.message ?: s.hostOnlyInviteError }
                            }
                        }) {
                            Icon(Icons.Outlined.IosShare, contentDescription = s.share, tint = colors.court)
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
                .navigationBarsPadding()
                .testTag("chat_screen")
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(VoiSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
            ) {
                if (olderCursor != null) {
                    item(key = "load-older") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (loadingOlder) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = {
                                    val cursor = olderCursor ?: return@TextButton
                                    loadingOlder = true
                                    scope.launch {
                                        runCatching { appViewModel.api.listMessages(room, limit = 30, before = cursor) }
                                            .onSuccess { res ->
                                                mergeMessages(res.messages)
                                                olderCursor = res.olderCursor
                                            }
                                        loadingOlder = false
                                    }
                                }) {
                                    Text(s.loadOlderMessages, color = colors.court)
                                }
                            }
                        }
                    }
                }

                items(visibleMessages, key = { it.id }) { msg ->
                    val isMine = msg.author.id == myId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { if (!isMine) actionTarget = msg }
                            ),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!isMine) {
                            AvatarView(msg.author.avatarUrl, msg.author.initials, size = 34.dp)
                            Spacer(Modifier.width(VoiSpacing.sm))
                        }
                        Column(
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            if (!isMine) {
                                Text(
                                    text = msg.author.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.muted,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VoiRadius.message))
                                    .background(if (isMine) colors.court else colors.surface)
                                    .padding(horizontal = VoiSpacing.md, vertical = 10.dp)
                            ) {
                                Text(
                                    text = msg.body,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isMine) Color.White else colors.ink
                                )
                            }
                        }
                    }
                }
            }

            // Input bar
            Surface(color = colors.surface, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VoiSpacing.md, vertical = VoiSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
                ) {
                    TextField(
                        value = draft,
                        onValueChange = { draft = it.take(2000) },
                        placeholder = { Text(s.messagePlaceholder, color = colors.muted) },
                        maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colors.background,
                            unfocusedContainerColor = colors.background,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .border(0.5.dp, colors.line, RoundedCornerShape(24.dp))
                            .testTag("chat_input")
                    )
                    val canSend = draft.trim().isNotEmpty() && !sending
                    IconButton(
                        enabled = canSend,
                        onClick = {
                            val text = draft.trim()
                            sending = true
                            scope.launch {
                                runCatching { appViewModel.api.sendMessage(room, text) }
                                    .onSuccess { sent ->
                                        draft = ""
                                        mergeMessages(listOf(sent))
                                        appViewModel.markChatRead(room.roomId)
                                    }
                                sending = false
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.court else colors.fill)
                            .testTag("chat_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = if (canSend) Color.White else colors.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    shareUrl?.let { url ->
        InviteShareSheet(
            title = s.joinNamed(room.title),
            detail = s.shareInviteDetail,
            url = url,
            onDismiss = { shareUrl = null }
        )
    }

    shareError?.let { msg ->
        AlertDialog(
            onDismissRequest = { shareError = null },
            title = { Text(s.somethingWentWrong) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { shareError = null }) { Text(s.ok) } }
        )
    }

    actionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text(target.author.displayName) },
            text = { Text(target.body, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    actionTarget = null
                    reportTarget = target
                }) { Text(s.reportMessage, color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = {
                    actionTarget = null
                    blockTarget = target.author
                }) { Text(s.blockUser, color = colors.destructive) }
            }
        )
    }

    reportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text(s.reportMessage) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)) {
                    listOf(s.spamOrScam, s.harassment, s.inappropriate).forEach { reason ->
                        TextButton(
                            onClick = {
                                appViewModel.reportMessage(target.id)
                                reportTarget = null
                                reportSubmitted = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(reason, color = colors.destructive)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reportTarget = null }) { Text(s.cancel) } }
        )
    }

    blockTarget?.let { user ->
        AlertDialog(
            onDismissRequest = { blockTarget = null },
            title = { Text("${s.blockUser}?") },
            text = { Text(s.blockConfirmBody) },
            confirmButton = {
                TextButton(onClick = {
                    appViewModel.blockUser(user.id)
                    blockTarget = null
                }) { Text(s.blockUser, color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { blockTarget = null }) { Text(s.cancel) } }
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
