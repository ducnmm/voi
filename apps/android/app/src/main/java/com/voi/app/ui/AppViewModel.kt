package com.voi.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voi.app.BuildConfig
import com.voi.app.core.i18n.AppLanguage
import com.voi.app.core.model.*
import com.voi.app.core.network.AuthManager
import com.voi.app.core.network.GoogleSignInOutcome
import com.voi.app.core.network.VoiApiClient
import com.voi.app.core.network.VoiApiException
import com.voi.app.core.storage.EncryptedTokenStore
import com.voi.app.core.storage.LocalPreferencesSnapshot
import com.voi.app.core.storage.PreferencesStore
import com.voi.app.core.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit

data class FeedFilters(
    val searchQuery: String = "",
    val showPast: Boolean = false,
    val availableOnly: Boolean = false,
    val savedOnly: Boolean = false,
    val selectedAreaCode: String? = null,
    val selectedSkills: Set<SkillLevel> = emptySet(),
    val selectedVenues: Set<String> = emptySet(),
    val sortOrder: SessionSortOrder = SessionSortOrder.DATE
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            showPast ||
            availableOnly ||
            savedOnly ||
            selectedAreaCode != null ||
            selectedSkills.isNotEmpty() ||
            selectedVenues.isNotEmpty() ||
            sortOrder != SessionSortOrder.DATE
}

data class AppUiState(
    val bootstrapped: Boolean = false,
    val currentUser: UserDto? = null,
    val guestMode: Boolean = false,
    val prefs: LocalPreferencesSnapshot = LocalPreferencesSnapshot(),
    val groups: List<GroupSummaryDto> = emptyList(),
    val nativeSessions: List<SessionDto> = emptyList(),
    val pastSessions: List<SessionDto> = emptyList(),
    val communityListings: List<CommunityListingDto> = emptyList(),
    val communityAreas: List<CommunityAreaDto> = emptyList(),
    val communityNextCursor: String? = null,
    val loadingMoreCommunity: Boolean = false,
    val filters: FeedFilters = FeedFilters(),
    val isRefreshingFeed: Boolean = false,
    val feedError: String? = null,
    val savedSessionIds: Set<String> = emptySet(),
    val people: List<PersonDto> = emptyList(),
    val followingUserIds: Set<String> = emptySet(),
    val notifications: List<NotificationDto> = emptyList(),
    val alertsUnread: Int = 0,
    val chatBadges: List<ChatBadgeDto> = emptyList(),
    val pendingInviteToken: String? = null,
    val openCreateSession: Boolean = false,
    val createAfterLogin: Boolean = false,
    val lastFeedSyncEpochMs: Long = 0L
) {
    val isAuthenticated: Boolean get() = currentUser != null

    val unreadChatCount: Int
        get() = chatBadges.count { badge ->
            val lastMsg = VoiFormatters.parseInstant(badge.lastMessageAt)?.toEpochMilli() ?: 0L
            val lastRead = prefs.chatLastRead[badge.room] ?: 0L
            lastMsg > lastRead
        }

    val unreadChatRooms: Set<String>
        get() = chatBadges.filter { badge ->
            val lastMsg = VoiFormatters.parseInstant(badge.lastMessageAt)?.toEpochMilli() ?: 0L
            val lastRead = prefs.chatLastRead[badge.room] ?: 0L
            lastMsg > lastRead
        }.map { it.room }.toSet()

    val availableVenueNames: List<String>
        get() = (nativeSessions.map { it.venueName } + communityListings.map { it.displayHeadline })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

    val unifiedFeed: List<UnifiedFeedItem>
        get() {
            val q = filters.searchQuery.trim().lowercase()
            val nativeFiltered = nativeSessions
                .filter { s ->
                    if (filters.availableOnly && s.summary.availableSlots <= 0) return@filter false
                    if (filters.savedOnly && s.id !in savedSessionIds) return@filter false
                    if (filters.selectedSkills.isNotEmpty()) {
                        val sLevels = s.parsedSkillLevels
                        if (SkillLevel.OPEN !in sLevels && sLevels.none { it in filters.selectedSkills }) {
                            return@filter false
                        }
                    }
                    if (filters.selectedVenues.isNotEmpty() && s.venueName !in filters.selectedVenues) {
                        return@filter false
                    }
                    if (q.isNotEmpty()) {
                        val hay = "${s.displayTitle} ${s.venueName} ${s.group?.name.orEmpty()}".lowercase()
                        if (!hay.contains(q)) return@filter false
                    }
                    true
                }
                .map { UnifiedFeedItem.Native(it) }

            val includeCommunity = !filters.showPast && !filters.savedOnly
            val communityFiltered = if (includeCommunity) {
                communityListings
                    .filter { c ->
                        if (filters.availableOnly && !c.isOpen) return@filter false
                        if (filters.selectedAreaCode != null && c.venue.areaCode != filters.selectedAreaCode) {
                            return@filter false
                        }
                        if (filters.selectedSkills.isNotEmpty()) {
                            val cLevels = c.parsedSkillLevels
                            if (SkillLevel.OPEN !in cLevels && cLevels.none { it in filters.selectedSkills }) {
                                return@filter false
                            }
                        }
                        if (filters.selectedVenues.isNotEmpty() && c.displayHeadline !in filters.selectedVenues) {
                            return@filter false
                        }
                        if (q.isNotEmpty()) {
                            val hay = "${c.title} ${c.venue.name} ${c.venue.address.orEmpty()} ${c.venue.district.orEmpty()} ${c.organizerName.orEmpty()}".lowercase()
                            if (!hay.contains(q)) return@filter false
                        }
                        true
                    }
                    .map { UnifiedFeedItem.Community(it) }
            } else {
                emptyList()
            }

            val merged = nativeFiltered + communityFiltered
            return when (filters.sortOrder) {
                SessionSortOrder.DATE -> merged.sortedBy {
                    VoiFormatters.parseInstant(it.startsAtIso)?.toEpochMilli() ?: Long.MAX_VALUE
                }
                SessionSortOrder.PRICE -> merged.sortedWith(
                    compareBy<UnifiedFeedItem> { it.sortPrice }
                        .thenBy { VoiFormatters.parseInstant(it.startsAtIso)?.toEpochMilli() ?: Long.MAX_VALUE }
                )
                SessionSortOrder.SPOTS -> merged.sortedWith(
                    compareByDescending<UnifiedFeedItem> { it.sortSpots }
                        .thenBy { VoiFormatters.parseInstant(it.startsAtIso)?.toEpochMilli() ?: Long.MAX_VALUE }
                )
            }
        }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val tokenStore = EncryptedTokenStore(application)
    val prefsStore = PreferencesStore(application)
    val api: VoiApiClient = VoiApiClient(
        baseUrl = BuildConfig.API_BASE_URL,
        tokenStore = tokenStore,
        onSessionInvalidated = {
            _uiState.update {
                it.copy(currentUser = null, alertsUnread = 0, chatBadges = emptyList())
            }
        }
    )
    val authManager = AuthManager(api, tokenStore, prefsStore)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var badgePollingJob: Job? = null

    init {
        viewModelScope.launch {
            prefsStore.snapshotFlow.collect { snapshot ->
                _uiState.update { it.copy(prefs = snapshot) }
            }
        }
        viewModelScope.launch {
            val user = authManager.restoreSession()
            _uiState.update { it.copy(bootstrapped = true, currentUser = user) }
            if (user != null) {
                onSignedIn(user)
            } else {
                loadCommunityOnly()
            }
        }
    }

    fun handleDeepLink(rawUri: String?) {
        val link = VoiDeepLink.parse(rawUri) ?: return
        when (link) {
            VoiDeepLink.CreateSession -> {
                if (_uiState.value.isAuthenticated) {
                    _uiState.update { it.copy(openCreateSession = true) }
                } else {
                    _uiState.update { it.copy(createAfterLogin = true) }
                }
            }
            is VoiDeepLink.JoinSession -> _uiState.update { it.copy(pendingInviteToken = link.token) }
            is VoiDeepLink.JoinGroup -> _uiState.update { it.copy(pendingInviteToken = link.token) }
        }
    }

    fun dismissPendingInvite() {
        _uiState.update { it.copy(pendingInviteToken = null) }
    }

    fun openInviteLookup() {
        _uiState.update { it.copy(pendingInviteToken = "") }
    }

    fun requestCreateSession() {
        _uiState.update { it.copy(openCreateSession = true) }
    }

    fun consumeCreateSession() {
        _uiState.update { it.copy(openCreateSession = false) }
    }

    fun enterGuestMode() {
        _uiState.update { it.copy(guestMode = true) }
        viewModelScope.launch { loadCommunityOnly() }
    }

    fun exitGuestModeToLogin() {
        _uiState.update { it.copy(guestMode = false) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefsStore.setDidOnboard(true) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsStore.setLanguage(language) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInOutcome {
        val outcome = authManager.signInWithGoogle(activityContext)
        if (outcome is GoogleSignInOutcome.Success) {
            onSignedIn(outcome.user)
        }
        return outcome
    }

    suspend fun signInDev(email: String, displayName: String?): Result<UserDto> = runCatching {
        val user = authManager.signInDev(email, displayName)
        onSignedIn(user)
        user
    }

    private fun onSignedIn(user: UserDto) {
        val shouldOpenCreate = _uiState.value.createAfterLogin
        _uiState.update {
            it.copy(
                currentUser = user,
                guestMode = false,
                openCreateSession = shouldOpenCreate || it.openCreateSession,
                createAfterLogin = false
            )
        }
        startBadgePolling()
        viewModelScope.launch {
            reloadAll()
        }
    }

    fun signOut() {
        badgePollingJob?.cancel()
        viewModelScope.launch {
            authManager.signOut()
            _uiState.update {
                it.copy(
                    currentUser = null,
                    guestMode = false,
                    groups = emptyList(),
                    nativeSessions = emptyList(),
                    pastSessions = emptyList(),
                    savedSessionIds = emptySet(),
                    people = emptyList(),
                    followingUserIds = emptySet(),
                    notifications = emptyList(),
                    alertsUnread = 0,
                    chatBadges = emptyList()
                )
            }
            loadCommunityOnly()
        }
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        authManager.deleteAccount()
        badgePollingJob?.cancel()
        _uiState.update {
            it.copy(
                currentUser = null,
                guestMode = false,
                groups = emptyList(),
                nativeSessions = emptyList(),
                pastSessions = emptyList(),
                savedSessionIds = emptySet(),
                people = emptyList(),
                followingUserIds = emptySet(),
                notifications = emptyList(),
                alertsUnread = 0,
                chatBadges = emptyList()
            )
        }
    }

    fun onForegroundResumed() {
        val now = System.currentTimeMillis()
        if (now - _uiState.value.lastFeedSyncEpochMs > 45_000L) {
            viewModelScope.launch {
                if (_uiState.value.isAuthenticated) reloadAll() else loadCommunityOnly()
            }
        }
    }

    private fun startBadgePolling() {
        badgePollingJob?.cancel()
        badgePollingJob = viewModelScope.launch {
            while (isActive) {
                refreshBadges()
                delay(30_000L)
            }
        }
    }

    suspend fun refreshBadges() {
        if (!_uiState.value.isAuthenticated) return
        runCatching { api.getBadges() }.onSuccess { badges ->
            _uiState.update {
                it.copy(alertsUnread = badges.alertsUnread, chatBadges = badges.chats)
            }
        }
    }

    suspend fun loadCommunityOnly() {
        _uiState.update { it.copy(isRefreshingFeed = true, feedError = null) }
        val filters = _uiState.value.filters
        val singleSkill = filters.selectedSkills.singleOrNull()
        try {
            coroutineScope {
                val areasDeferred = async { runCatching { api.listCommunityAreas() }.getOrDefault(emptyList()) }
                val listingsDeferred = async {
                    api.listCommunityListings(
                        areaCode = filters.selectedAreaCode,
                        skill = singleSkill,
                        limit = 20
                    )
                }
                val areas = areasDeferred.await()
                val res = listingsDeferred.await()
                _uiState.update {
                    it.copy(
                        communityAreas = if (areas.isNotEmpty()) areas else it.communityAreas,
                        communityListings = res.listings,
                        communityNextCursor = res.nextCursor,
                        isRefreshingFeed = false,
                        lastFeedSyncEpochMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (err: Exception) {
            _uiState.update {
                it.copy(isRefreshingFeed = false, feedError = err.message ?: "Failed to load listings")
            }
        }
    }

    suspend fun reloadAll() {
        if (!_uiState.value.isAuthenticated) {
            loadCommunityOnly()
            return
        }
        _uiState.update { it.copy(isRefreshingFeed = true, feedError = null) }
        val filters = _uiState.value.filters
        val singleSkill = filters.selectedSkills.singleOrNull()

        try {
            coroutineScope {
                val groupsDef = async {
                    val list = api.listGroups()
                    if (list.isEmpty()) {
                        listOf(api.createGroup(name = "My Badminton Group"))
                    } else list
                }
                val sessionsDef = async {
                    api.listSessions(
                        scope = if (filters.showPast) "past" else "upcoming",
                        skill = singleSkill,
                        availableOnly = filters.availableOnly,
                        savedOnly = filters.savedOnly,
                        sort = filters.sortOrder,
                        limit = 50
                    ).sessions
                }
                val pastDef = async {
                    runCatching { api.listSessions(scope = "past", limit = 20).sessions }.getOrDefault(emptyList())
                }
                val areasDef = async {
                    runCatching { api.listCommunityAreas() }.getOrDefault(emptyList())
                }
                val communityDef = async {
                    runCatching {
                        api.listCommunityListings(
                            areaCode = filters.selectedAreaCode,
                            skill = singleSkill,
                            limit = 20
                        )
                    }.getOrNull()
                }
                val savedDef = async {
                    runCatching { api.listSavedSessions().map { it.id }.toSet() }.getOrDefault(emptySet())
                }
                val peopleDef = async {
                    runCatching { api.listPeople() }.getOrDefault(emptyList())
                }
                val followingDef = async {
                    runCatching { api.listFollowing().map { it.id }.toSet() }.getOrDefault(emptySet())
                }
                val notifDef = async {
                    runCatching { api.listNotifications() }.getOrDefault(emptyList())
                }
                val badgesDef = async {
                    runCatching { api.getBadges() }.getOrNull()
                }

                val groups = groupsDef.await()
                val sessions = sessionsDef.await()
                val past = pastDef.await()
                val areas = areasDef.await()
                val community = communityDef.await()
                val saved = savedDef.await()
                val people = peopleDef.await()
                val following = followingDef.await()
                val notifications = notifDef.await()
                val badges = badgesDef.await()

                _uiState.update { state ->
                    state.copy(
                        groups = groups,
                        nativeSessions = sessions,
                        pastSessions = past,
                        communityAreas = if (areas.isNotEmpty()) areas else state.communityAreas,
                        communityListings = community?.listings ?: state.communityListings,
                        communityNextCursor = community?.nextCursor,
                        savedSessionIds = saved,
                        people = people,
                        followingUserIds = following,
                        notifications = notifications,
                        alertsUnread = badges?.alertsUnread ?: notifications.count { !it.isRead },
                        chatBadges = badges?.chats ?: state.chatBadges,
                        isRefreshingFeed = false,
                        feedError = null,
                        lastFeedSyncEpochMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (err: Exception) {
            _uiState.update {
                it.copy(isRefreshingFeed = false, feedError = err.message ?: "Could not load sessions")
            }
        }
    }

    fun loadMoreCommunity() {
        val state = _uiState.value
        val cursor = state.communityNextCursor ?: return
        if (state.loadingMoreCommunity) return
        _uiState.update { it.copy(loadingMoreCommunity = true) }
        viewModelScope.launch {
            val singleSkill = state.filters.selectedSkills.singleOrNull()
            runCatching {
                api.listCommunityListings(
                    areaCode = state.filters.selectedAreaCode,
                    skill = singleSkill,
                    cursor = cursor,
                    limit = 20
                )
            }.onSuccess { res ->
                _uiState.update { curr ->
                    val existingIds = curr.communityListings.map { it.id }.toSet()
                    val appended = res.listings.filter { it.id !in existingIds }
                    curr.copy(
                        communityListings = curr.communityListings + appended,
                        communityNextCursor = res.nextCursor,
                        loadingMoreCommunity = false
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(loadingMoreCommunity = false) }
            }
        }
    }

    fun updateFilters(transform: (FeedFilters) -> FeedFilters) {
        _uiState.update { it.copy(filters = transform(it.filters)) }
    }

    fun applyFiltersAndReload() {
        viewModelScope.launch { reloadAll() }
    }

    fun clearFiltersAndReload() {
        _uiState.update { it.copy(filters = FeedFilters()) }
        viewModelScope.launch { reloadAll() }
    }

    // -----------------------------------------------------------------------
    // Mutations shared across screens
    // -----------------------------------------------------------------------

    suspend fun createSessionFlow(
        groupId: String,
        baseRequest: CreateSessionRequest,
        repeatWeekly: Boolean
    ): Result<SessionDto> = runCatching {
        val first = api.createSession(groupId, baseRequest).session
        if (repeatWeekly) {
            val baseStart = VoiFormatters.parseInstant(baseRequest.startsAt)
            val baseEnd = VoiFormatters.parseInstant(baseRequest.endsAt)
            if (baseStart != null && baseEnd != null) {
                for (week in 1..3) {
                    val shifted = baseRequest.copy(
                        startsAt = baseStart.plus(week * 7L, ChronoUnit.DAYS).toString(),
                        endsAt = baseEnd.plus(week * 7L, ChronoUnit.DAYS).toString()
                    )
                    api.createSession(groupId, shifted)
                }
            }
        }
        reloadAll()
        first
    }

    suspend fun createGroup(name: String, description: String?): Result<GroupSummaryDto> = runCatching {
        val created = api.createGroup(name = name, description = description)
        _uiState.update { it.copy(groups = listOf(created) + it.groups) }
        created
    }

    fun toggleSavedSession(sessionId: String) {
        if (!_uiState.value.isAuthenticated) return
        val wasSaved = sessionId in _uiState.value.savedSessionIds
        _uiState.update {
            it.copy(
                savedSessionIds = if (wasSaved) it.savedSessionIds - sessionId else it.savedSessionIds + sessionId
            )
        }
        viewModelScope.launch {
            runCatching {
                if (wasSaved) api.unsaveSession(sessionId) else api.saveSession(sessionId)
            }.onFailure {
                _uiState.update {
                    it.copy(
                        savedSessionIds = if (wasSaved) it.savedSessionIds + sessionId else it.savedSessionIds - sessionId
                    )
                }
            }
        }
    }

    fun toggleFollowUser(userId: String) {
        if (!_uiState.value.isAuthenticated) return
        val wasFollowing = userId in _uiState.value.followingUserIds
        _uiState.update {
            it.copy(
                followingUserIds = if (wasFollowing) it.followingUserIds - userId else it.followingUserIds + userId
            )
        }
        viewModelScope.launch {
            runCatching {
                if (wasFollowing) api.unfollowUser(userId) else api.followUser(userId)
            }.onFailure {
                _uiState.update {
                    it.copy(
                        followingUserIds = if (wasFollowing) it.followingUserIds + userId else it.followingUserIds - userId
                    )
                }
            }
        }
    }

    suspend fun refreshNotifications() {
        if (!_uiState.value.isAuthenticated) return
        runCatching { api.listNotifications() }.onSuccess { list ->
            _uiState.update {
                it.copy(notifications = list, alertsUnread = list.count { n -> !n.isRead })
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        val nowIso = Instant.now().toString()
        _uiState.update { state ->
            val updated = state.notifications.map {
                if (it.id == notificationId && !it.isRead) it.copy(readAt = nowIso) else it
            }
            state.copy(notifications = updated, alertsUnread = updated.count { !it.isRead })
        }
        viewModelScope.launch {
            runCatching { api.markNotificationRead(notificationId) }
            refreshBadges()
        }
    }

    fun markAllNotificationsRead() {
        val nowIso = Instant.now().toString()
        _uiState.update { state ->
            val updated = state.notifications.map { if (!it.isRead) it.copy(readAt = nowIso) else it }
            state.copy(notifications = updated, alertsUnread = 0)
        }
        viewModelScope.launch {
            runCatching { api.markAllNotificationsRead() }
            refreshBadges()
        }
    }

    fun dismissNotificationLocal(notificationId: String) {
        _uiState.update { state ->
            val updated = state.notifications.filterNot { it.id == notificationId }
            state.copy(notifications = updated, alertsUnread = updated.count { !it.isRead })
        }
    }

    fun markChatRead(roomId: String) {
        viewModelScope.launch {
            prefsStore.markChatRead(roomId)
            refreshBadges()
        }
    }

    fun blockUser(userId: String) {
        viewModelScope.launch { prefsStore.blockUser(userId) }
    }

    fun unblockUser(userId: String) {
        viewModelScope.launch { prefsStore.unblockUser(userId) }
    }

    fun reportMessage(messageId: String) {
        viewModelScope.launch { prefsStore.reportMessage(messageId) }
    }

    fun reportReview(reviewId: String) {
        viewModelScope.launch { prefsStore.reportReview(reviewId) }
    }

    suspend fun updateCurrentUserProfile(
        displayName: String? = null,
        avatarUrl: String? = null,
        defaultSkillLevel: SkillLevel? = null
    ): Result<UserDto> = runCatching {
        val updated = api.updateProfile(
            displayName = displayName,
            avatarUrl = avatarUrl,
            defaultSkillLevel = defaultSkillLevel
        )
        _uiState.update { it.copy(currentUser = updated) }
        updated
    }

    fun upsertLocalSession(session: SessionDto) {
        _uiState.update { state ->
            val exists = state.nativeSessions.any { it.id == session.id }
            val updated = if (exists) {
                state.nativeSessions.map { if (it.id == session.id) session else it }
            } else {
                listOf(session) + state.nativeSessions
            }
            state.copy(nativeSessions = updated)
        }
    }
}
