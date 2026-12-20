package com.voi.app.core.network

import com.voi.app.core.model.*
import com.voi.app.core.storage.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class VoiApiException(
    val statusCode: Int,
    val code: String,
    override val message: String
) : Exception(message)

class VoiApiClient(
    val baseUrl: String,
    val tokenStore: TokenStore,
    val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val onSessionInvalidated: (() -> Unit)? = null
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    private val refreshMutex = Mutex()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildUrl(path: String, query: Map<String, String?> = emptyMap()): String {
        val normalizedBase = baseUrl.trimEnd('/')
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        val builder = "$normalizedBase$normalizedPath".toHttpUrl().newBuilder()
        for ((k, v) in query) {
            if (!v.isNullOrBlank()) {
                builder.addQueryParameter(k, v)
            }
        }
        return builder.build().toString()
    }

    private suspend inline fun <reified T> request(
        method: String,
        path: String,
        query: Map<String, String?> = emptyMap(),
        bodyJson: String? = null,
        requiresAuth: Boolean = true
    ): T {
        val firstToken = if (requiresAuth) tokenStore.accessToken else null
        try {
            return executeOnce(method, path, query, bodyJson, firstToken)
        } catch (err: VoiApiException) {
            if (requiresAuth && (err.statusCode == 401 || err.code == "UNAUTHORIZED")) {
                val refreshed = refreshAccessToken(failedAccessToken = firstToken)
                if (refreshed != null) {
                    return executeOnce(method, path, query, bodyJson, refreshed)
                }
            }
            throw err
        }
    }

    private suspend inline fun <reified T> executeOnce(
        method: String,
        path: String,
        query: Map<String, String?>,
        bodyJson: String?,
        bearerToken: String?
    ): T = withContext(Dispatchers.IO) {
        val url = buildUrl(path, query)
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")

        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $bearerToken")
        }

        val requestBody = when {
            bodyJson != null -> bodyJson.toRequestBody(jsonMediaType)
            method == "POST" || method == "PUT" || method == "PATCH" ->
                ByteArray(0).toRequestBody(null)
            else -> null
        }

        builder.method(method, requestBody)
        val response = try {
            httpClient.newCall(builder.build()).execute()
        } catch (io: IOException) {
            throw VoiApiException(0, "NETWORK_ERROR", io.message ?: "Network error")
        }

        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val envelope = runCatching { json.decodeFromString<ApiErrorEnvelope>(raw) }.getOrNull()
                throw VoiApiException(
                    statusCode = res.code,
                    code = envelope?.error?.code ?: "HTTP_${res.code}",
                    message = envelope?.error?.message ?: "Request failed (${res.code})"
                )
            }
            if (T::class == Unit::class || res.code == 204 || raw.isBlank()) {
                @Suppress("UNCHECKED_CAST")
                return@withContext Unit as T
            }
            json.decodeFromString<T>(raw)
        }
    }

    /** Single-flight refresh token rotation; coalesces concurrent 401 retries. */
    suspend fun refreshAccessToken(failedAccessToken: String? = null): String? = refreshMutex.withLock {
        val currentAccess = tokenStore.accessToken
        if (failedAccessToken != null && currentAccess != null && currentAccess != failedAccessToken) {
            return@withLock currentAccess
        }
        val refreshToken = tokenStore.refreshToken ?: return@withLock null
        return@withLock try {
            val res: RefreshResponse = executeOnce(
                method = "POST",
                path = "/auth/refresh",
                query = emptyMap(),
                bodyJson = json.encodeToString(RefreshTokenRequest(refreshToken)),
                bearerToken = null
            )
            tokenStore.saveTokens(res.accessToken, res.refreshToken)
            res.accessToken
        } catch (_: Exception) {
            tokenStore.clear()
            onSessionInvalidated?.invoke()
            null
        }
    }

    // -----------------------------------------------------------------------
    // Public Health & Auth
    // -----------------------------------------------------------------------

    suspend fun health(): HealthResponse =
        request("GET", "/health", requiresAuth = false)

    suspend fun devLogin(email: String, displayName: String? = null): AuthResponse {
        val res: AuthResponse = request(
            method = "POST",
            path = "/auth/dev",
            bodyJson = json.encodeToString(DevLoginRequest(email.trim(), displayName?.trim()?.takeIf { it.isNotEmpty() })),
            requiresAuth = false
        )
        tokenStore.saveTokens(res.accessToken, res.refreshToken)
        return res
    }

    suspend fun googleLogin(idToken: String): AuthResponse {
        val res: AuthResponse = request(
            method = "POST",
            path = "/auth/google",
            bodyJson = json.encodeToString(GoogleLoginRequest(idToken)),
            requiresAuth = false
        )
        tokenStore.saveTokens(res.accessToken, res.refreshToken)
        return res
    }

    suspend fun logout(refreshToken: String) {
        request<OkResponse>(
            method = "POST",
            path = "/auth/logout",
            bodyJson = json.encodeToString(RefreshTokenRequest(refreshToken)),
            requiresAuth = false
        )
    }

    suspend fun me(): UserDto = request<UserEnvelope>("GET", "/me").user

    suspend fun updateProfile(
        displayName: String? = null,
        avatarUrl: String? = null,
        clearAvatar: Boolean = false,
        defaultSkillLevel: SkillLevel? = null
    ): UserDto {
        val payload = buildJsonObject {
            if (displayName != null) put("displayName", JsonPrimitive(displayName))
            if (clearAvatar) put("avatarUrl", JsonNull) else if (avatarUrl != null) put("avatarUrl", JsonPrimitive(avatarUrl))
            if (defaultSkillLevel != null) put("defaultSkillLevel", JsonPrimitive(defaultSkillLevel.name))
        }
        return request<UserEnvelope>("PATCH", "/me", bodyJson = payload.toString()).user
    }

    suspend fun deleteAccount(): OkResponse = request("DELETE", "/me")

    // -----------------------------------------------------------------------
    // Groups & Invites
    // -----------------------------------------------------------------------

    suspend fun listGroups(): List<GroupSummaryDto> =
        request<GroupsEnvelope>("GET", "/groups").groups

    suspend fun createGroup(
        name: String,
        description: String? = null,
        defaultVenueName: String? = null,
        defaultVenueId: String? = null,
        defaultSkillLevel: SkillLevel = SkillLevel.OPEN
    ): GroupSummaryDto = request<GroupEnvelope>(
        method = "POST",
        path = "/groups",
        bodyJson = json.encodeToString(
            CreateGroupRequest(
                name = name.trim(),
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                defaultVenueName = defaultVenueName?.trim()?.takeIf { it.isNotEmpty() },
                defaultVenueId = defaultVenueId,
                defaultSkillLevel = defaultSkillLevel.name
            )
        )
    ).group

    suspend fun getGroup(groupId: String): GroupDetailDto =
        request<GroupDetailEnvelope>("GET", "/groups/$groupId").group

    suspend fun createGroupInvite(groupId: String): InviteCreatedDto =
        request<InviteCreatedEnvelope>("POST", "/groups/$groupId/invites").invite

    suspend fun getInvite(token: String): InvitePreviewDto =
        request<InvitePreviewEnvelope>("GET", "/invites/$token", requiresAuth = false).invite

    suspend fun acceptInvite(token: String): InviteAcceptEnvelope =
        request("POST", "/invites/$token/accept")

    // -----------------------------------------------------------------------
    // Sessions, RSVP, Lineup, Payments, Check-in, Results
    // -----------------------------------------------------------------------

    suspend fun listSessions(
        scope: String = "upcoming",
        skill: SkillLevel? = null,
        venue: String? = null,
        venueId: String? = null,
        availableOnly: Boolean = false,
        savedOnly: Boolean = false,
        sort: SessionSortOrder = SessionSortOrder.DATE,
        limit: Int = 50,
        cursor: String? = null
    ): SessionsEnvelope = request(
        method = "GET",
        path = "/sessions",
        query = mapOf(
            "scope" to scope,
            "skill" to skill?.name,
            "venue" to venue,
            "venueId" to venueId,
            "availableOnly" to if (availableOnly) "true" else null,
            "savedOnly" to if (savedOnly) "true" else null,
            "sort" to sort.apiValue,
            "limit" to limit.toString(),
            "cursor" to cursor
        )
    )

    suspend fun createSession(groupId: String, body: CreateSessionRequest): SessionDetailEnvelope =
        request(
            method = "POST",
            path = "/groups/$groupId/sessions",
            bodyJson = json.encodeToString(body)
        )

    suspend fun getSession(sessionId: String): SessionDto =
        request<SessionDetailEnvelope>(
            method = "GET",
            path = "/sessions/$sessionId",
            requiresAuth = tokenStore.accessToken != null
        ).session

    suspend fun updateSession(sessionId: String, patch: JsonObject): SessionDto =
        request<SessionDetailEnvelope>(
            method = "PATCH",
            path = "/sessions/$sessionId",
            bodyJson = patch.toString()
        ).session

    suspend fun cancelSession(sessionId: String): SessionDto =
        request<SessionDetailEnvelope>("POST", "/sessions/$sessionId/cancel").session

    suspend fun rsvp(sessionId: String, status: RsvpStatus): SessionDetailEnvelope =
        request(
            method = "POST",
            path = "/sessions/$sessionId/rsvp",
            bodyJson = json.encodeToString(RsvpRequest(status.name))
        )

    suspend fun updatePayment(
        sessionId: String,
        participantId: String,
        paymentStatus: PaymentStatus
    ): SessionDto = request<SessionDetailEnvelope>(
        method = "PATCH",
        path = "/sessions/$sessionId/participants/$participantId/payment",
        bodyJson = json.encodeToString(PaymentStatusRequest(paymentStatus.name))
    ).session

    suspend fun updateLineup(
        sessionId: String,
        assignments: List<LineupAssignmentRequest>
    ): SessionDto = request<SessionDetailEnvelope>(
        method = "PUT",
        path = "/sessions/$sessionId/lineup",
        bodyJson = json.encodeToString(UpdateLineupRequest(assignments))
    ).session

    suspend fun checkIn(sessionId: String, participantId: String): SessionDto =
        request<SessionDetailEnvelope>(
            method = "POST",
            path = "/sessions/$sessionId/participants/$participantId/checkin"
        ).session

    suspend fun undoCheckIn(sessionId: String, participantId: String): SessionDto =
        request<SessionDetailEnvelope>(
            method = "DELETE",
            path = "/sessions/$sessionId/participants/$participantId/checkin"
        ).session

    suspend fun listResults(sessionId: String): List<MatchResultDto> =
        request<MatchResultsEnvelope>(
            method = "GET",
            path = "/sessions/$sessionId/results",
            requiresAuth = tokenStore.accessToken != null
        ).results

    suspend fun addResult(sessionId: String, label: String, scoreA: Int, scoreB: Int): MatchResultDto =
        request<MatchResultEnvelope>(
            method = "POST",
            path = "/sessions/$sessionId/results",
            bodyJson = json.encodeToString(CreateMatchResultRequest(label.trim(), scoreA, scoreB))
        ).result

    // -----------------------------------------------------------------------
    // Social, People, Reviews
    // -----------------------------------------------------------------------

    suspend fun saveSession(sessionId: String): Boolean =
        request<SaveSessionResponse>("PUT", "/sessions/$sessionId/save").saved

    suspend fun unsaveSession(sessionId: String): Boolean =
        request<SaveSessionResponse>("DELETE", "/sessions/$sessionId/save").saved

    suspend fun listSavedSessions(): List<SessionDto> =
        request<SessionsEnvelope>("GET", "/me/saved").sessions

    suspend fun listPeople(role: String? = null): List<PersonDto> =
        request<PeopleEnvelope>("GET", "/people", query = mapOf("role" to role)).people

    suspend fun getUserProfile(userId: String): UserProfileStatsDto =
        request<UserProfileEnvelope>("GET", "/users/$userId/profile").profile

    suspend fun listUserReviews(userId: String): List<ReviewDto> =
        request<ReviewsEnvelope>("GET", "/users/$userId/reviews").reviews

    suspend fun createReview(
        sessionId: String,
        subjectId: String,
        rating: Int,
        comment: String?
    ): ReviewDto = request<ReviewEnvelope>(
        method = "POST",
        path = "/sessions/$sessionId/reviews",
        bodyJson = json.encodeToString(
            CreateReviewRequest(subjectId, rating, comment?.trim()?.takeIf { it.isNotEmpty() })
        )
    ).review

    suspend fun followUser(userId: String): Boolean =
        request<FollowResponse>("PUT", "/users/$userId/follow").following

    suspend fun unfollowUser(userId: String): Boolean =
        request<FollowResponse>("DELETE", "/users/$userId/follow").following

    suspend fun listFollowing(): List<UserSummaryDto> =
        request<FollowingEnvelope>("GET", "/me/following").users

    // -----------------------------------------------------------------------
    // Chat REST
    // -----------------------------------------------------------------------

    suspend fun listMessages(
        room: ChatRoom,
        limit: Int = 30,
        before: String? = null
    ): ChatMessagesEnvelope {
        val path = when (room) {
            is ChatRoom.Session -> "/sessions/${room.sessionId}/messages"
            is ChatRoom.Group -> "/groups/${room.groupId}/messages"
        }
        return request("GET", path, query = mapOf("limit" to limit.toString(), "before" to before))
    }

    suspend fun sendMessage(room: ChatRoom, body: String): ChatMessageDto {
        val path = when (room) {
            is ChatRoom.Session -> "/sessions/${room.sessionId}/messages"
            is ChatRoom.Group -> "/groups/${room.groupId}/messages"
        }
        return request<ChatMessageEnvelope>(
            method = "POST",
            path = path,
            bodyJson = json.encodeToString(SendMessageRequest(body.trim()))
        ).message
    }

    // -----------------------------------------------------------------------
    // Notifications, Preferences, Badges & Push Devices
    // -----------------------------------------------------------------------

    suspend fun getBadges(): BadgesResponse = request("GET", "/me/badges")

    suspend fun listNotifications(): List<NotificationDto> =
        request<NotificationsEnvelope>("GET", "/notifications").notifications

    suspend fun markNotificationRead(id: String) {
        request<OkResponse>("POST", "/notifications/$id/read")
    }

    suspend fun markAllNotificationsRead() {
        request<OkResponse>("POST", "/notifications/read-all")
    }

    suspend fun getNotificationPreferences(): NotificationPreferenceDto =
        request<NotificationPreferenceEnvelope>("GET", "/notification-preferences").preference

    suspend fun updateNotificationPreferences(pref: NotificationPreferenceDto): NotificationPreferenceDto =
        request<NotificationPreferenceEnvelope>(
            method = "PUT",
            path = "/notification-preferences",
            bodyJson = json.encodeToString(
                UpdateNotificationPreferenceRequest(
                    remindersEnabled = pref.remindersEnabled,
                    statusChangesEnabled = pref.statusChangesEnabled,
                    waitlistEnabled = pref.waitlistEnabled,
                    reminderLeadMinutes = pref.reminderLeadMinutes
                )
            )
        ).preference

    suspend fun registerPushDevice(deviceToken: String, appVersion: String) {
        request<JsonObject>(
            method = "POST",
            path = "/devices",
            bodyJson = json.encodeToString(
                RegisterPushDeviceRequest(
                    deviceToken = deviceToken,
                    platform = "ANDROID",
                    appVersion = appVersion
                )
            )
        )
    }

    suspend fun unregisterPushDevice(deviceToken: String) {
        request<OkResponse>(
            method = "POST",
            path = "/devices/unregister",
            bodyJson = json.encodeToString(UnregisterPushDeviceRequest(deviceToken))
        )
    }

    // -----------------------------------------------------------------------
    // Public Community Listings v3 & Canonical Venues
    // -----------------------------------------------------------------------

    suspend fun searchVenues(
        query: String? = null,
        areaCode: String? = null,
        limit: Int = 20
    ): List<VenueDto> = request<VenuesEnvelope>(
        method = "GET",
        path = "/venues",
        query = mapOf("q" to query, "areaCode" to areaCode, "limit" to limit.toString()),
        requiresAuth = false
    ).venues

    suspend fun listCommunityAreas(): List<CommunityAreaDto> =
        request<CommunityAreasEnvelope>("GET", "/community-listings/areas", requiresAuth = false).areas

    suspend fun listCommunityListings(
        areaCode: String? = null,
        district: String? = null,
        venueId: String? = null,
        skill: SkillLevel? = null,
        date: String? = null,
        timeZone: String = TimeZone.getDefault().id,
        cursor: String? = null,
        limit: Int = 20
    ): CommunityListingsEnvelope = request(
        method = "GET",
        path = "/community-listings",
        query = mapOf(
            "areaCode" to areaCode,
            "district" to district,
            "venueId" to venueId,
            "skill" to skill?.takeIf { it != SkillLevel.OPEN }?.name,
            "date" to date,
            "timeZone" to timeZone,
            "cursor" to cursor,
            "limit" to limit.toString()
        ),
        requiresAuth = false
    )

    suspend fun getCommunityListing(id: String): CommunityListingDto =
        request<CommunityListingDetailEnvelope>(
            method = "GET",
            path = "/community-listings/$id",
            requiresAuth = false
        ).listing

    suspend fun reportCommunityListing(
        id: String,
        type: CommunityReportType,
        note: String?,
        reporterContact: String?
    ): CommunityReportResponse = request(
        method = "POST",
        path = "/community-listings/$id/reports",
        bodyJson = json.encodeToString(
            CommunityReportRequest(
                type = type.name,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                reporterContact = reporterContact?.trim()?.takeIf { it.isNotEmpty() }
            )
        ),
        requiresAuth = false
    )

    suspend fun recordCommunityEvent(id: String, type: String, contactType: String? = null) {
        runCatching {
            request<Unit>(
                method = "POST",
                path = "/community-listings/$id/events",
                bodyJson = json.encodeToString(CommunityEventRequest(type, contactType)),
                requiresAuth = false
            )
        }
    }

    // -----------------------------------------------------------------------
    // Multipart Image Upload (with automatic 401 refresh retry!)
    // -----------------------------------------------------------------------

    suspend fun uploadImage(
        bytes: ByteArray,
        mimeType: String = "image/jpeg",
        fileName: String = "photo.jpg"
    ): String {
        val firstToken = tokenStore.accessToken
        return try {
            uploadImageOnce(bytes, mimeType, fileName, firstToken)
        } catch (err: VoiApiException) {
            if (err.statusCode == 401 || err.code == "UNAUTHORIZED") {
                val refreshed = refreshAccessToken(failedAccessToken = firstToken)
                if (refreshed != null) {
                    return uploadImageOnce(bytes, mimeType, fileName, refreshed)
                }
            }
            throw err
        }
    }

    private suspend fun uploadImageOnce(
        bytes: ByteArray,
        mimeType: String,
        fileName: String,
        bearerToken: String?
    ): String = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url(buildUrl("/uploads"))
            .header("Accept", "application/json")
            .apply {
                if (!bearerToken.isNullOrBlank()) header("Authorization", "Bearer $bearerToken")
            }
            .post(body)
            .build()

        val response = try {
            httpClient.newCall(req).execute()
        } catch (io: IOException) {
            throw VoiApiException(0, "NETWORK_ERROR", io.message ?: "Upload failed")
        }

        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val envelope = runCatching { json.decodeFromString<ApiErrorEnvelope>(raw) }.getOrNull()
                throw VoiApiException(
                    statusCode = res.code,
                    code = envelope?.error?.code ?: "HTTP_${res.code}",
                    message = envelope?.error?.message ?: "Upload failed (${res.code})"
                )
            }
            json.decodeFromString<UploadResponse>(raw).url
        }
    }

    companion object {
        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()

        fun buildSessionPatchJson(
            title: String?,
            startsAt: String,
            endsAt: String,
            venueName: String,
            venueId: String?,
            courtCount: Int,
            maxPlayers: Int,
            skillLevels: List<SkillLevel>,
            costTrackingEnabled: Boolean,
            fixedPriceMode: Boolean,
            feePerPlayerVnd: Int?,
            feeTotalVnd: Int?,
            shuttlecockCostVnd: Int?,
            imageUrls: List<String>
        ): JsonObject = buildJsonObject {
            if (!title.isNullOrBlank()) put("title", JsonPrimitive(title.trim()))
            put("startsAt", JsonPrimitive(startsAt))
            put("endsAt", JsonPrimitive(endsAt))
            put("venueName", JsonPrimitive(venueName.trim()))
            if (venueId != null) put("venueId", JsonPrimitive(venueId)) else put("venueId", JsonNull)
            put("courtCount", JsonPrimitive(courtCount))
            put("maxPlayers", JsonPrimitive(maxPlayers))
            put(
                "skillLevels",
                buildJsonArray {
                    SkillLevel.normalize(skillLevels).forEach { add(JsonPrimitive(it.name)) }
                }
            )
            put("costTrackingEnabled", JsonPrimitive(costTrackingEnabled))
            if (fixedPriceMode) {
                if (feePerPlayerVnd != null) put("feePerPlayerVnd", JsonPrimitive(feePerPlayerVnd))
            } else {
                put("feePerPlayerVnd", JsonNull)
                if (feeTotalVnd != null) put("feeTotalVnd", JsonPrimitive(feeTotalVnd))
                if (shuttlecockCostVnd != null) put("shuttlecockCostVnd", JsonPrimitive(shuttlecockCostVnd))
            }
            put("imageUrls", buildJsonArray { imageUrls.forEach { add(JsonPrimitive(it)) } })
        }
    }
}
