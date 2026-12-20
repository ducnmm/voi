package com.voi.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.voi.app.BuildConfig
import com.voi.app.core.i18n.AppLanguage
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.NotificationPreferenceDto
import com.voi.app.core.model.SkillLevel
import com.voi.app.core.theme.*
import com.voi.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    appViewModel: AppViewModel,
    onOpenSelfProfile: (String) -> Unit,
    onOpenCreate: () -> Unit,
    onOpenManageEvents: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestSignIn: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val user = state.currentUser
    var displayName by remember(user?.displayName) { mutableStateOf(user?.displayName.orEmpty()) }
    var defaultSkill by remember(user?.defaultSkillLevel) { mutableStateOf(user?.skillLevel ?: SkillLevel.OPEN) }
    var saving by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploadingAvatar = true
        scope.launch {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read image")
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val ext = if (mime.contains("png")) "png" else "jpg"
                val url = appViewModel.api.uploadImage(bytes, mime, "avatar.$ext")
                appViewModel.updateCurrentUserProfile(avatarUrl = url).getOrThrow()
            }.onFailure { statusMessage = it.message ?: s.somethingWentWrong }
            uploadingAvatar = false
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                title = {
                    Text(s.tabProfile, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                },
                actions = {
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("profile_settings_btn")) {
                        Icon(Icons.Outlined.Settings, contentDescription = s.settings, tint = colors.ink)
                    }
                }
            )
        }
    ) { innerPadding ->
        if (user == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(VoiSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
            ) {
                VoiEmptyState(
                    icon = Icons.Outlined.PersonOutline,
                    title = s.tabProfile,
                    subtitle = s.signInToUnlock,
                    actionLabel = s.signIn,
                    onAction = onRequestSignIn
                )
                VoiCard(onClick = onOpenSettings) {
                    SettingsNavRow(Icons.Outlined.Settings, s.settings)
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = 32.dp)
                .testTag("profile_screen"),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            // 1. User Header Card
            VoiCard(onClick = { onOpenSelfProfile(user.id) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clickable {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                    ) {
                        AvatarView(user.avatarUrl, user.initials, size = 56.dp)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.court),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uploadingAvatar) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = Color.White)
                            } else {
                                Icon(Icons.Outlined.CameraAlt, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.muted)
                }
            }

            // 2. Events Card
            VoiCard {
                Text(s.eventsSection, style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Spacer(Modifier.height(VoiSpacing.sm))
                SettingsNavRow(
                    icon = Icons.Outlined.AddCircleOutline,
                    label = s.createEvent,
                    onClick = onOpenCreate
                )
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                SettingsNavRow(
                    icon = Icons.Outlined.CalendarMonth,
                    label = s.manageEvents,
                    onClick = onOpenManageEvents
                )
            }

            // 3. Edit Profile Card
            VoiCard {
                Text(s.profileSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(80) },
                    label = { Text(s.displayNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(VoiSpacing.md))
                Text(s.defaultSkill, style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Spacer(Modifier.height(VoiSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VoiSpacing.xs)
                ) {
                    SkillLevel.allOrdered.forEach { level ->
                        FilterChip(
                            selected = defaultSkill == level,
                            onClick = { defaultSkill = level },
                            label = { Text(s.skillLabel(level)) },
                            colors = voiFilterChipColors()
                        )
                    }
                }
                Spacer(Modifier.height(VoiSpacing.md))
                VoiProminentButton(
                    text = s.saveChanges,
                    loading = saving,
                    enabled = displayName.trim().isNotEmpty(),
                    onClick = {
                        saving = true
                        scope.launch {
                            appViewModel.updateCurrentUserProfile(
                                displayName = displayName.trim(),
                                defaultSkillLevel = defaultSkill
                            ).onSuccess { statusMessage = s.profileSaved }
                                .onFailure { statusMessage = it.message ?: s.somethingWentWrong }
                            saving = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 4. Settings Entry
            VoiCard(onClick = onOpenSettings) {
                SettingsNavRow(Icons.Outlined.Settings, s.settings)
            }
        }
    }

    statusMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { statusMessage = null },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { statusMessage = null }) { Text(s.ok) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageEventsScreen(
    appViewModel: AppViewModel,
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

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
                title = { Text(s.manageEvents, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
            )
        }
    ) { innerPadding ->
        if (state.nativeSessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                VoiEmptyState(icon = Icons.Outlined.SportsTennis, title = s.noSessionsYet)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(VoiSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
            ) {
                items(state.nativeSessions, key = { it.id }) { session ->
                    NativeSessionCard(session = session, onClick = { onOpenSession(session.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    appViewModel: AppViewModel,
    onOpenBlockedUsers: () -> Unit,
    onOpenLegal: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    val scope = rememberCoroutineScope()

    var notifPref by remember { mutableStateOf(NotificationPreferenceDto()) }
    var loadingPrefs by remember { mutableStateOf(state.isAuthenticated) }
    var prefError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.isAuthenticated) {
        if (state.isAuthenticated) {
            loadingPrefs = true
            runCatching { appViewModel.api.getNotificationPreferences() }
                .onSuccess {
                    notifPref = it
                    prefError = null
                }
                .onFailure { prefError = it.message }
            loadingPrefs = false
        }
    }

    fun updatePref(next: NotificationPreferenceDto) {
        notifPref = next
        if (!state.isAuthenticated) return
        scope.launch {
            runCatching { appViewModel.api.updateNotificationPreferences(next) }
                .onSuccess {
                    notifPref = it
                    prefError = null
                }
                .onFailure { prefError = it.message }
        }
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
                title = { Text(s.settings, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VoiSpacing.lg)
                .padding(bottom = 36.dp)
                .testTag("settings_screen"),
            verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)
        ) {
            // 1. Notification Preferences (synced)
            if (state.isAuthenticated) {
                VoiCard {
                    Text(s.notificationsSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.sm))
                    SettingSwitchRow(
                        label = s.remindersToggle,
                        checked = notifPref.remindersEnabled,
                        enabled = !loadingPrefs,
                        onCheckedChange = { updatePref(notifPref.copy(remindersEnabled = it)) }
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSwitchRow(
                        label = s.statusChangesToggle,
                        checked = notifPref.statusChangesEnabled,
                        enabled = !loadingPrefs,
                        onCheckedChange = { updatePref(notifPref.copy(statusChangesEnabled = it)) }
                    )
                    HorizontalDivider(color = colors.line)
                    SettingSwitchRow(
                        label = s.waitlistToggle,
                        checked = notifPref.waitlistEnabled,
                        enabled = !loadingPrefs,
                        onCheckedChange = { updatePref(notifPref.copy(waitlistEnabled = it)) }
                    )
                    Spacer(Modifier.height(VoiSpacing.xs))
                    Text(
                        text = prefError ?: if (loadingPrefs) s.loading else s.syncedWithAccount,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (prefError != null) colors.destructive else colors.muted
                    )
                }
            }

            // 2. Appearance
            VoiCard {
                Text(s.appearanceSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                    listOf(
                        AppThemeMode.SYSTEM to s.themeSystem,
                        AppThemeMode.LIGHT to s.themeLight,
                        AppThemeMode.DARK to s.themeDark
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = state.prefs.themeMode == mode,
                            onClick = { appViewModel.setThemeMode(mode) },
                            label = { Text(label) },
                            colors = voiFilterChipColors(),
                            modifier = Modifier.testTag("theme_${mode.wireValue}")
                        )
                    }
                }
            }

            // 3. Language
            VoiCard {
                Text(s.languageSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = state.prefs.language == lang,
                            onClick = { appViewModel.setLanguage(lang) },
                            label = { Text(lang.nativeLabel) },
                            colors = voiFilterChipColors(),
                            modifier = Modifier.testTag("lang_${lang.wireCode}")
                        )
                    }
                }
            }

            // 4. Safety (Blocked users)
            if (state.prefs.blockedUserIds.isNotEmpty()) {
                VoiCard(onClick = onOpenBlockedUsers) {
                    SettingsNavRow(
                        icon = Icons.Outlined.Block,
                        label = "${s.blockedUsers} (${state.prefs.blockedUserIds.size})"
                    )
                }
            }

            // 5. About
            VoiCard {
                Text(s.aboutSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.sm))
                SettingsNavRow(Icons.Outlined.PrivacyTip, s.privacyPolicy, onClick = { onOpenLegal(true) })
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                SettingsNavRow(Icons.Outlined.Description, s.termsOfUse, onClick = { onOpenLegal(false) })
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = VoiSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(s.versionLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                    Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
            }

            // 6. Account
            if (state.isAuthenticated) {
                VoiCard {
                    Text(s.accountSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(VoiSpacing.md))
                    VoiTintedButton(
                        text = s.signOut,
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        tint = colors.destructive,
                        onClick = { appViewModel.signOut() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_btn")
                    )
                    Spacer(Modifier.height(VoiSpacing.sm))
                    VoiTintedButton(
                        text = s.deleteAccount,
                        icon = Icons.Outlined.DeleteOutline,
                        tint = colors.destructive,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.deleteAccountTitle) },
            text = { Text(s.deleteAccountBody) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    scope.launch {
                        appViewModel.deleteAccount()
                            .onFailure { deleteError = it.message ?: s.somethingWentWrong }
                    }
                }) { Text(s.deleteAccount, color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) } }
        )
    }

    deleteError?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteError = null },
            title = { Text(s.somethingWentWrong) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { deleteError = null }) { Text(s.ok) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersScreen(
    appViewModel: AppViewModel,
    onBack: () -> Unit
) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

    val blockedIds = state.prefs.blockedUserIds.toList()
    val peopleMap = state.people.associateBy { it.id }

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
                title = { Text(s.blockedUsers, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
            )
        }
    ) { innerPadding ->
        if (blockedIds.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                VoiEmptyState(icon = Icons.Outlined.Block, title = s.noBlockedUsers)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(VoiSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
            ) {
                items(blockedIds, key = { it }) { id ->
                    val name = peopleMap[id]?.displayName ?: id
                    VoiCard(contentPadding = PaddingValues(VoiSpacing.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(name, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            VoiTintedButton(text = s.unblockUser, onClick = { appViewModel.unblockUser(id) })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentScreen(
    isPrivacy: Boolean,
    onBack: () -> Unit
) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current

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
                        text = if (isPrivacy) s.privacyPolicy else s.termsOfUse,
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
                .verticalScroll(rememberScrollState())
                .padding(VoiSpacing.lg)
        ) {
            LegalDocumentContent(isPrivacy = isPrivacy)
        }
    }
}

@Composable
fun LegalDocumentContent(isPrivacy: Boolean) {
    val colors = LocalVoiColors.current
    val s = LocalVoiStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(VoiSpacing.md)) {
        s.legalSections(isPrivacy).forEach { (heading, body) ->
            VoiCard {
                Text(heading, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(VoiSpacing.xs))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    label: String,
    onClick: (() -> Unit)? = null
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.md)
    ) {
        Icon(icon, null, tint = colors.court, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.muted)
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.court
            )
        )
    }
}
