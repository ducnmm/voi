package com.voi.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

// ---------------------------------------------------------------------------
// Enums & Domain Helpers (1:1 parity with packages/shared & apps/ios)
// ---------------------------------------------------------------------------

@Serializable
enum class SkillLevel {
    OPEN,
    NEWBIE,
    YEU,
    TBY,
    TB_MINUS,
    TB,
    TB_PLUS,
    TBK,
    KHA;

    companion object {
        val ladder: List<SkillLevel> = listOf(
            NEWBIE, YEU, TBY, TB_MINUS, TB, TB_PLUS, TBK, KHA
        )

        val allOrdered: List<SkillLevel> = listOf(OPEN) + ladder

        fun fromWire(raw: String?): SkillLevel = when (raw?.trim()?.uppercase()) {
            "OPEN" -> OPEN
            "NEWBIE" -> NEWBIE
            "YEU", "BEGINNER" -> YEU
            "TBY" -> TBY
            "TB_MINUS" -> TB_MINUS
            "TB", "INTERMEDIATE" -> TB
            "TB_PLUS" -> TB_PLUS
            "TBK" -> TBK
            "KHA", "ADVANCED" -> KHA
            else -> OPEN
        }

        fun normalize(levels: Collection<SkillLevel>): List<SkillLevel> {
            if (levels.isEmpty() || OPEN in levels) return listOf(OPEN)
            val set = levels.toSet()
            val sorted = ladder.filter { it in set }
            return sorted.ifEmpty { listOf(OPEN) }
        }

        fun formatRange(levels: Collection<SkillLevel>, labelOf: (SkillLevel) -> String): String {
            val normalized = normalize(levels)
            if (normalized.size == 1) return labelOf(normalized.first())
            val indices = normalized.map { ladder.indexOf(it) }.filter { it >= 0 }
            if (indices.isEmpty()) return labelOf(OPEN)
            val contiguous = indices.zipWithNext().all { (a, b) -> b == a + 1 }
            return if (contiguous) {
                "${labelOf(normalized.first())} – ${labelOf(normalized.last())}"
            } else {
                normalized.joinToString(" · ") { labelOf(it) }
            }
        }
    }
}

@Serializable
enum class GroupRole { HOST, MEMBER }

@Serializable
enum class SessionVisibility { PRIVATE_LINK, GROUP_ONLY }

@Serializable
enum class SessionStatus { DRAFT, SCHEDULED, CANCELLED, COMPLETED }

@Serializable
enum class RsvpStatus { JOINED, MAYBE, DECLINED, WAITLISTED, CANCELLED }

@Serializable
enum class PaymentStatus { NOT_REQUIRED, UNPAID, PAID }

@Serializable
enum class NotificationType {
    SESSION_REMINDER,
    WAITLIST_PROMOTION,
    SESSION_CANCELLED,
    SESSION_CHANGED
}

@Serializable
enum class NotificationDeliveryStatus { PENDING, SENT, FAILED, CANCELLED }

@Serializable
enum class CommunityEffectiveStatus { OPEN, FULL, CANCELLED, EXPIRED, UNAVAILABLE }

@Serializable
enum class CommunityReportType { WRONG_INFO, FULL, CANCELLED, REMOVAL_REQUEST }

enum class SessionSortOrder(val apiValue: String) {
    DATE("date"),
    PRICE("price"),
    SPOTS("spots")
}

enum class SessionBadgeState {
    OPEN,
    SOON,
    FILLING_UP,
    FULL,
    ENDED,
    CANCELLED
}

// ---------------------------------------------------------------------------
// Deterministic 3-tier Court Cover Hash (FNV-1a 32-bit, shared with iOS & Web)
// ---------------------------------------------------------------------------

object CourtCoverResolver {
    /**
     * Computes 1..4 index identically to iOS `CourtCoverAsset.index(for:)` and
     * Web `community-listings.ts` using 32-bit unsigned FNV-1a over UTF-8 bytes.
     */
    fun fallbackIndex(seed: String?): Int {
        val trimmed = seed?.trim().orEmpty()
        if (trimmed.isEmpty()) return 1
        var hash: UInt = 2166136261u
        for (byte in trimmed.toByteArray(Charsets.UTF_8)) {
            hash = (hash xor byte.toUByte().toUInt()) * 16777619u
        }
        return (hash % 4u).toInt() + 1
    }
}

// ---------------------------------------------------------------------------
// Formatting & Validation Helpers
// ---------------------------------------------------------------------------

object VoiFormatters {
    private val vnNumberFormat: NumberFormat
        get() = NumberFormat.getIntegerInstance(Locale("vi", "VN"))

    fun formatVnd(amount: Int?, isVietnamese: Boolean): String {
        if (amount == null) return if (isVietnamese) "Thương lượng" else "Negotiable"
        if (amount == 0) return if (isVietnamese) "Miễn phí" else "Free"
        return "${vnNumberFormat.format(amount)} đ"
    }

    fun parseInstant(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso) }
            .recoverCatching { ZonedDateTime.parse(iso).toInstant() }
            .getOrNull()
    }

    fun formatIso(instant: Instant): String = instant.toString()

    fun formatDateLabel(iso: String, locale: Locale, timeZone: String? = null): String {
        val instant = parseInstant(iso) ?: return ""
        val zone = runCatching { ZoneId.of(timeZone ?: ZoneId.systemDefault().id) }
            .getOrDefault(ZoneId.systemDefault())
        val zdt = instant.atZone(zone)
        val pattern = if (locale.language == "vi") "EEE, d MMM" else "EEE, MMM d"
        return zdt.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun formatTimeRange(
        startsAtIso: String,
        endsAtIso: String?,
        isVietnamese: Boolean,
        timeZone: String? = null
    ): String {
        val start = parseInstant(startsAtIso) ?: return ""
        val zone = runCatching { ZoneId.of(timeZone ?: ZoneId.systemDefault().id) }
            .getOrDefault(ZoneId.systemDefault())
        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        val startText = start.atZone(zone).format(fmt)
        val end = parseInstant(endsAtIso)
        return if (end != null) {
            "$startText – ${end.atZone(zone).format(fmt)}"
        } else {
            if (isVietnamese) "Từ $startText" else "From $startText"
        }
    }

    fun formatRelativeTime(iso: String, isVietnamese: Boolean, now: Instant = Instant.now()): String {
        val target = parseInstant(iso) ?: return ""
        val diffSec = (now.epochSecond - target.epochSecond).coerceAtLeast(0)
        return when {
            diffSec < 60 -> if (isVietnamese) "Vừa xong" else "Just now"
            diffSec < 3600 -> {
                val m = diffSec / 60
                if (isVietnamese) "$m phút trước" else "${m}m ago"
            }
            diffSec < 86400 -> {
                val h = diffSec / 3600
                if (isVietnamese) "$h giờ trước" else "${h}h ago"
            }
            else -> {
                val d = diffSec / 86400
                if (isVietnamese) "$d ngày trước" else "${d}d ago"
            }
        }
    }

    fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    /** Matches packages/shared normalizeVnPhone + iOS phone validation. */
    fun normalizePhoneForCall(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(Regex("[\\s().\\-]"), "")
        return if (Regex("^\\+?\\d{8,15}$").matches(cleaned)) cleaned else null
    }

    fun zaloUrlForPhone(raw: String?): String? {
        val cleaned = normalizePhoneForCall(raw) ?: return null
        val digits = cleaned.removePrefix("+")
        val local = if (digits.startsWith("84") && digits.length in 10..11) {
            "0${digits.drop(2)}"
        } else {
            digits
        }
        return "https://zalo.me/$local"
    }

    /** Strict HTTPS allowlist for Facebook post URLs (matches iOS safeSourceURL). */
    fun safeFacebookUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val uri = URI(raw.trim())
            val host = uri.host?.lowercase() ?: return null
            val allowedHosts = setOf(
                "facebook.com",
                "www.facebook.com",
                "m.facebook.com",
                "mbasic.facebook.com"
            )
            if (uri.scheme?.lowercase() == "https" &&
                host in allowedHosts &&
                uri.userInfo == null &&
                uri.port == -1
            ) {
                uri.toString()
            } else null
        }.getOrNull()
    }

    fun safeHttpUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val uri = URI(raw.trim())
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()) {
                uri.toString()
            } else null
        }.getOrNull()
    }
}

// ---------------------------------------------------------------------------
// API Error Envelope
// ---------------------------------------------------------------------------

@Serializable
data class ApiErrorBody(
    val code: String = "UNKNOWN",
    val message: String = "Request failed"
)

@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorBody
)

// ---------------------------------------------------------------------------
// Auth & User DTOs
// ---------------------------------------------------------------------------

@Serializable
data class UserDto(
    val id: String,
    val email: String = "",
    val displayName: String,
    val avatarUrl: String? = null,
    val defaultSkillLevel: String = "OPEN"
) {
    val skillLevel: SkillLevel get() = SkillLevel.fromWire(defaultSkillLevel)
    val initials: String get() = VoiFormatters.initialsOf(displayName)
}

@Serializable
data class UserSummaryDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val defaultSkillLevel: String = "OPEN"
) {
    val skillLevel: SkillLevel get() = SkillLevel.fromWire(defaultSkillLevel)
    val initials: String get() = VoiFormatters.initialsOf(displayName)
}

@Serializable
data class DevLoginRequest(val email: String, val displayName: String? = null)

@Serializable
data class GoogleLoginRequest(val idToken: String)

@Serializable
data class RefreshTokenRequest(val refreshToken: String)

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val user: UserDto,
    val token: String? = null
)

@Serializable
data class RefreshResponse(
    val accessToken: String,
    val refreshToken: String
)

@Serializable
data class UserEnvelope(val user: UserDto)

@Serializable
data class OkResponse(val ok: Boolean = true)

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val service: String = "voi-api",
    val db: String = "ok"
)

@Serializable
data class UpdateProfileRequest(
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val defaultSkillLevel: String? = null
)

// ---------------------------------------------------------------------------
// Venue & Community Listings v3 DTOs
// ---------------------------------------------------------------------------

@Serializable
data class VenueDto(
    val id: String,
    val name: String,
    val address: String? = null,
    val district: String? = null,
    val areaCode: String? = null,
    val areaLabel: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapsUrl: String? = null,
    val imageUrl: String? = null,
    val locationVerified: Boolean = false,
    val status: String = "UNVERIFIED"
) {
    val verifiedLatLng: Pair<Double, Double>?
        get() = if (locationVerified && latitude != null && longitude != null) {
            latitude to longitude
        } else null

    val displayLocation: String?
        get() {
            val rawAddress = address?.trim().orEmpty()
            val lowerAddress = rawAddress.lowercase()
            val parts = mutableListOf<String>()
            if (rawAddress.isNotEmpty()) parts += rawAddress
            val dist = district?.trim().orEmpty()
            if (dist.isNotEmpty() && !lowerAddress.contains(dist.lowercase())) {
                parts += dist
            }
            val areaText = areaLabel?.trim()?.takeIf { it.isNotEmpty() } ?: areaCode?.trim().orEmpty()
            val hasCityInAddress = lowerAddress.contains("tp.hcm") ||
                lowerAddress.contains("hồ chí minh") ||
                lowerAddress.contains("hà nội") ||
                lowerAddress.contains("đà nẵng") ||
                (areaText.isNotEmpty() && lowerAddress.contains(areaText.lowercase()))
            if (areaText.isNotEmpty() && !hasCityInAddress && areaText !in parts) {
                parts += areaText
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
}

@Serializable
data class VenuesEnvelope(val venues: List<VenueDto> = emptyList())

@Serializable
data class CommunityAreaDto(val code: String, val label: String)

@Serializable
data class CommunityAreasEnvelope(val areas: List<CommunityAreaDto> = emptyList())

@Serializable
data class CommunitySourceDto(
    val id: String,
    val name: String,
    val platform: String = "FACEBOOK",
    val url: String = ""
)

@Serializable
data class CommunityListingDto(
    val id: String,
    val title: String,
    val description: String? = null,
    val startsAt: String,
    val endsAt: String? = null,
    val timeZone: String = "Asia/Ho_Chi_Minh",
    val venue: VenueDto,
    val skillLevels: List<String> = listOf("OPEN"),
    val feeVnd: Int? = null,
    val requestedPlayers: Int? = null,
    val organizerName: String? = null,
    val hostPhone: String? = null,
    val imageUrls: List<String> = emptyList(),
    val source: CommunitySourceDto,
    val sourceUrl: String,
    val sourcePostedAt: String? = null,
    val lastVerifiedAt: String = "",
    val effectiveStatus: String = "OPEN",
    val stale: Boolean = false
) {
    val parsedSkillLevels: List<SkillLevel>
        get() = SkillLevel.normalize(skillLevels.map { SkillLevel.fromWire(it) })

    val parsedStatus: CommunityEffectiveStatus
        get() = runCatching { CommunityEffectiveStatus.valueOf(effectiveStatus) }
            .getOrDefault(CommunityEffectiveStatus.UNAVAILABLE)

    val isOpen: Boolean get() = parsedStatus == CommunityEffectiveStatus.OPEN

    val displayHeadline: String
        get() = venue.name.trim().ifEmpty { title }

    /** 3-tier court covers: post images -> canonical venue image -> deterministic bundled cover. */
    val resolvedImageUrls: List<String>
        get() = when {
            imageUrls.isNotEmpty() -> imageUrls
            !venue.imageUrl.isNullOrBlank() -> listOf(venue.imageUrl)
            else -> emptyList()
        }

    val coverFallbackIndex: Int
        get() = CourtCoverResolver.fallbackIndex(venue.id)

    val verifiedLatLng: Pair<Double, Double>?
        get() = venue.verifiedLatLng
}

@Serializable
data class CommunityListingsEnvelope(
    val listings: List<CommunityListingDto> = emptyList(),
    val nextCursor: String? = null
)

@Serializable
data class CommunityListingDetailEnvelope(val listing: CommunityListingDto)

@Serializable
data class CommunityReportRequest(
    val type: String,
    val note: String? = null,
    val reporterContact: String? = null
)

@Serializable
data class CommunityReportResponse(val reportId: String, val status: String)

@Serializable
data class CommunityEventRequest(
    val type: String,
    val contactType: String? = null
)

// ---------------------------------------------------------------------------
// Groups & Invites DTOs
// ---------------------------------------------------------------------------

@Serializable
data class GroupSummaryDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val defaultVenueName: String? = null,
    val defaultVenueId: String? = null,
    val defaultSkillLevel: String = "OPEN",
    val currency: String = "VND",
    val memberCount: Int = 0,
    val upcomingSessionCount: Int = 0
)

@Serializable
data class GroupsEnvelope(val groups: List<GroupSummaryDto> = emptyList())

@Serializable
data class CreateGroupRequest(
    val name: String,
    val description: String? = null,
    val defaultVenueName: String? = null,
    val defaultVenueId: String? = null,
    val defaultSkillLevel: String = "OPEN"
)

@Serializable
data class GroupEnvelope(val group: GroupSummaryDto)

@Serializable
data class GroupMemberDto(
    val id: String,
    val role: String = "MEMBER",
    val user: UserSummaryDto
)

@Serializable
data class GroupSessionBriefDto(
    val id: String,
    val title: String? = null,
    val startsAt: String,
    val endsAt: String,
    val venueName: String,
    val courtCount: Int = 1,
    val maxPlayers: Int = 4,
    val status: String = "SCHEDULED"
)

@Serializable
data class GroupDetailDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val defaultVenueName: String? = null,
    val defaultVenueId: String? = null,
    val defaultSkillLevel: String = "OPEN",
    val currency: String = "VND",
    val members: List<GroupMemberDto> = emptyList(),
    val sessions: List<GroupSessionBriefDto> = emptyList()
)

@Serializable
data class GroupDetailEnvelope(val group: GroupDetailDto)

@Serializable
data class InviteCreatedDto(
    val id: String,
    val token: String,
    val expiresAt: String? = null,
    val inviteUrl: String
)

@Serializable
data class InviteCreatedEnvelope(val invite: InviteCreatedDto)

@Serializable
data class GroupRefDto(val id: String, val name: String)

@Serializable
data class InvitePreviewDto(
    val id: String,
    val token: String,
    val kind: String,
    val inviteUrl: String = "",
    val group: GroupRefDto? = null,
    val session: SessionDto? = null
)

@Serializable
data class InvitePreviewEnvelope(val invite: InvitePreviewDto)

@Serializable
data class InviteAcceptEnvelope(
    val group: GroupRefDto,
    val session: SessionDto? = null
)

// ---------------------------------------------------------------------------
// Sessions, RSVP, Lineup, Results DTOs
// ---------------------------------------------------------------------------

@Serializable
data class SessionSummaryDto(
    val joinedPlayerCount: Int = 0,
    val waitlistCount: Int = 0,
    val availableSlots: Int = 0,
    val totalCostVnd: Int = 0,
    val perPlayerCostVnd: Int? = null
)

@Serializable
data class SessionParticipantDto(
    val id: String,
    val userId: String,
    val rsvpStatus: String,
    val waitlistPosition: Int? = null,
    val paymentStatus: String = "NOT_REQUIRED",
    val joinedAt: String? = null,
    val checkedInAt: String? = null,
    val user: UserSummaryDto
) {
    val parsedRsvp: RsvpStatus
        get() = runCatching { RsvpStatus.valueOf(rsvpStatus) }.getOrDefault(RsvpStatus.DECLINED)

    val parsedPayment: PaymentStatus
        get() = runCatching { PaymentStatus.valueOf(paymentStatus) }.getOrDefault(PaymentStatus.NOT_REQUIRED)

    val isCheckedIn: Boolean get() = !checkedInAt.isNullOrBlank()
}

@Serializable
data class LineupSlotUserDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null
) {
    val initials: String get() = VoiFormatters.initialsOf(displayName)
}

@Serializable
data class LineupSlotDto(
    val id: String,
    val participantId: String,
    val slotOrder: Int,
    val user: LineupSlotUserDto
)

@Serializable
data class CourtDto(
    val id: String,
    val label: String,
    val sortOrder: Int,
    val lineupSlots: List<LineupSlotDto> = emptyList()
)

@Serializable
data class SessionDto(
    val id: String,
    val groupId: String,
    val hostUserId: String = "",
    val title: String? = null,
    val startsAt: String,
    val endsAt: String,
    val venueId: String? = null,
    val venue: VenueDto? = null,
    val venueName: String,
    val venueNote: String? = null,
    val courtCount: Int = 1,
    val maxPlayers: Int = 4,
    val feeTotalVnd: Int? = null,
    val shuttlecockCostVnd: Int? = null,
    val currency: String = "VND",
    val skillLevel: String = "OPEN",
    val skillLevels: List<String> = emptyList(),
    val visibility: String = "PRIVATE_LINK",
    val costTrackingEnabled: Boolean = false,
    val feePerPlayerVnd: Int? = null,
    val venueLat: Double? = null,
    val venueLng: Double? = null,
    val imageUrls: List<String> = emptyList(),
    val status: String = "SCHEDULED",
    val createdAt: String = "",
    val updatedAt: String = "",
    val group: GroupRefDto? = null,
    val inviteUrlToken: String? = null,
    val summary: SessionSummaryDto = SessionSummaryDto(),
    val participants: List<SessionParticipantDto> = emptyList(),
    val courts: List<CourtDto> = emptyList()
) {
    val displayTitle: String get() = title?.trim()?.takeIf { it.isNotEmpty() } ?: venueName

    val parsedStatus: SessionStatus
        get() = runCatching { SessionStatus.valueOf(status) }.getOrDefault(SessionStatus.SCHEDULED)

    val isCancelled: Boolean get() = parsedStatus == SessionStatus.CANCELLED

    val parsedSkillLevels: List<SkillLevel>
        get() = if (skillLevels.isNotEmpty()) {
            SkillLevel.normalize(skillLevels.map { SkillLevel.fromWire(it) })
        } else {
            listOf(SkillLevel.fromWire(skillLevel))
        }

    val resolvedImageUrls: List<String>
        get() = when {
            imageUrls.isNotEmpty() -> imageUrls
            !venue?.imageUrl.isNullOrBlank() -> listOf(venue!!.imageUrl!!)
            else -> emptyList()
        }

    val coverFallbackIndex: Int
        get() = CourtCoverResolver.fallbackIndex(venueId ?: venueName)

    /** Strict coordinate policy matching iOS: never show unverified venue coords. */
    val verifiedLatLng: Pair<Double, Double>?
        get() = if (venue != null) {
            venue.verifiedLatLng
        } else if (venueLat != null && venueLng != null) {
            venueLat to venueLng
        } else null

    val joinedParticipants: List<SessionParticipantDto>
        get() = participants.filter { it.parsedRsvp == RsvpStatus.JOINED }

    val waitlistedParticipants: List<SessionParticipantDto>
        get() = participants
            .filter { it.parsedRsvp == RsvpStatus.WAITLISTED }
            .sortedBy { it.waitlistPosition ?: Int.MAX_VALUE }

    val paidCount: Int
        get() = joinedParticipants.count { it.parsedPayment == PaymentStatus.PAID }

    val effectivePerPlayerVnd: Int?
        get() {
            if (summary.perPlayerCostVnd != null) return summary.perPlayerCostVnd
            if (feePerPlayerVnd != null) return feePerPlayerVnd
            val total = (feeTotalVnd ?: 0) + (shuttlecockCostVnd ?: 0)
            if (total <= 0) return null
            val denom = summary.joinedPlayerCount.coerceAtLeast(1)
            return ceil(total.toDouble() / denom.toDouble()).toInt()
        }

    fun badgeState(now: Instant = Instant.now()): SessionBadgeState {
        if (isCancelled) return SessionBadgeState.CANCELLED
        val end = VoiFormatters.parseInstant(endsAt)
        if (parsedStatus == SessionStatus.COMPLETED || (end != null && end.isBefore(now))) {
            return SessionBadgeState.ENDED
        }
        if (summary.availableSlots <= 0) return SessionBadgeState.FULL
        if (summary.availableSlots <= 2) return SessionBadgeState.FILLING_UP
        val start = VoiFormatters.parseInstant(startsAt)
        if (start != null && start.isAfter(now) && start.epochSecond - now.epochSecond <= 86_400) {
            return SessionBadgeState.SOON
        }
        return SessionBadgeState.OPEN
    }
}

@Serializable
data class SessionsEnvelope(
    val sessions: List<SessionDto> = emptyList(),
    val nextCursor: String? = null
)

@Serializable
data class SessionDetailEnvelope(
    val session: SessionDto,
    val inviteUrl: String? = null,
    val promotedParticipantId: String? = null
)

@Serializable
data class CreateSessionRequest(
    val title: String? = null,
    val startsAt: String,
    val endsAt: String,
    val venueName: String,
    val venueId: String? = null,
    val venueNote: String? = null,
    val courtCount: Int,
    val maxPlayers: Int,
    val feeTotalVnd: Int? = null,
    val shuttlecockCostVnd: Int? = null,
    val skillLevels: List<String>,
    val visibility: String = "PRIVATE_LINK",
    val costTrackingEnabled: Boolean = false,
    val feePerPlayerVnd: Int? = null,
    val venueLat: Double? = null,
    val venueLng: Double? = null,
    val imageUrls: List<String> = emptyList()
)

@Serializable
data class RsvpRequest(val status: String)

@Serializable
data class PaymentStatusRequest(val paymentStatus: String)

@Serializable
data class LineupAssignmentRequest(
    val courtId: String,
    val participantId: String,
    val slotOrder: Int
)

@Serializable
data class UpdateLineupRequest(val assignments: List<LineupAssignmentRequest>)

@Serializable
data class MatchResultDto(
    val id: String,
    val label: String,
    val scoreA: Int,
    val scoreB: Int,
    val createdAt: String = ""
)

@Serializable
data class MatchResultsEnvelope(val results: List<MatchResultDto> = emptyList())

@Serializable
data class MatchResultEnvelope(val result: MatchResultDto)

@Serializable
data class CreateMatchResultRequest(
    val label: String,
    val scoreA: Int,
    val scoreB: Int
)

// ---------------------------------------------------------------------------
// Chat, Notifications, Devices, People, Social & Uploads DTOs
// ---------------------------------------------------------------------------

@Serializable
data class ChatMessageDto(
    val id: String,
    val body: String,
    val createdAt: String,
    val author: UserSummaryDto
)

@Serializable
data class ChatMessagesEnvelope(
    val messages: List<ChatMessageDto> = emptyList(),
    val olderCursor: String? = null
)

@Serializable
data class ChatMessageEnvelope(val message: ChatMessageDto)

@Serializable
data class SendMessageRequest(val body: String)

@Serializable
data class WsFrameDto(
    val type: String,
    val message: ChatMessageDto? = null,
    val code: String? = null
)

@Serializable
data class NotificationSessionRefDto(
    val id: String,
    val title: String? = null,
    val startsAt: String? = null,
    val venueName: String? = null
)

@Serializable
data class NotificationDto(
    val id: String,
    val type: String,
    val deliveryStatus: String = "PENDING",
    val scheduledFor: String? = null,
    val sentAt: String? = null,
    val readAt: String? = null,
    val createdAt: String,
    val session: NotificationSessionRefDto? = null
) {
    val parsedType: NotificationType
        get() = runCatching { NotificationType.valueOf(type) }
            .getOrDefault(NotificationType.SESSION_REMINDER)

    val isRead: Boolean get() = !readAt.isNullOrBlank()
}

@Serializable
data class NotificationsEnvelope(val notifications: List<NotificationDto> = emptyList())

@Serializable
data class NotificationPreferenceDto(
    val remindersEnabled: Boolean = true,
    val statusChangesEnabled: Boolean = true,
    val waitlistEnabled: Boolean = true,
    val reminderLeadMinutes: Int = 120
)

@Serializable
data class NotificationPreferenceEnvelope(val preference: NotificationPreferenceDto)

@Serializable
data class UpdateNotificationPreferenceRequest(
    val remindersEnabled: Boolean,
    val statusChangesEnabled: Boolean,
    val waitlistEnabled: Boolean,
    val reminderLeadMinutes: Int
)

@Serializable
data class ChatBadgeDto(
    val room: String,
    val lastMessageAt: String
)

@Serializable
data class BadgesResponse(
    val alertsUnread: Int = 0,
    val chats: List<ChatBadgeDto> = emptyList()
)

@Serializable
data class RegisterPushDeviceRequest(
    val deviceToken: String,
    val platform: String = "ANDROID",
    val appVersion: String? = null
)

@Serializable
data class UnregisterPushDeviceRequest(val deviceToken: String)

@Serializable
data class PersonDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val defaultSkillLevel: String = "OPEN",
    val role: String = "player",
    val isHost: Boolean = false,
    val activityCount: Int = 0,
    val hostedCount: Int = 0,
    val averageRating: Double? = null,
    val reviewCount: Int = 0
) {
    val initials: String get() = VoiFormatters.initialsOf(displayName)
    val joinedCount: Int get() = (activityCount - hostedCount).coerceAtLeast(0)
}

@Serializable
data class PeopleEnvelope(val people: List<PersonDto> = emptyList())

@Serializable
data class UserProfileStatsDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val defaultSkillLevel: String = "OPEN",
    val hostedCount: Int = 0,
    val joinedCount: Int = 0,
    val averageRating: Double? = null,
    val reviewCount: Int = 0,
    val followerCount: Int = 0,
    val followingCount: Int = 0
) {
    val initials: String get() = VoiFormatters.initialsOf(displayName)
}

@Serializable
data class UserProfileEnvelope(val profile: UserProfileStatsDto)

@Serializable
data class FollowingEnvelope(val users: List<UserSummaryDto> = emptyList())

@Serializable
data class FollowResponse(val following: Boolean)

@Serializable
data class SaveSessionResponse(val saved: Boolean)

@Serializable
data class ReviewDto(
    val id: String,
    val rating: Int,
    val comment: String? = null,
    val sessionId: String? = null,
    val createdAt: String = "",
    val author: UserSummaryDto
)

@Serializable
data class ReviewsEnvelope(val reviews: List<ReviewDto> = emptyList())

@Serializable
data class ReviewEnvelope(val review: ReviewDto)

@Serializable
data class CreateReviewRequest(
    val subjectId: String,
    val rating: Int,
    val comment: String? = null
)

@Serializable
data class UploadResponse(val url: String)

// ---------------------------------------------------------------------------
// Unified Feed Wrapper (Native + Community)
// ---------------------------------------------------------------------------

sealed interface UnifiedFeedItem {
    val key: String
    val startsAtIso: String
    val sortPrice: Int
    val sortSpots: Int

    data class Native(val session: SessionDto) : UnifiedFeedItem {
        override val key: String get() = "native:${session.id}"
        override val startsAtIso: String get() = session.startsAt
        override val sortPrice: Int get() = session.effectivePerPlayerVnd ?: Int.MAX_VALUE
        override val sortSpots: Int get() = session.summary.availableSlots
    }

    data class Community(val listing: CommunityListingDto) : UnifiedFeedItem {
        override val key: String get() = "community:${listing.id}"
        override val startsAtIso: String get() = listing.startsAt
        override val sortPrice: Int get() = listing.feeVnd ?: Int.MAX_VALUE
        override val sortSpots: Int get() = listing.requestedPlayers ?: 0
    }
}

sealed interface ChatRoom {
    val roomId: String
    val title: String

    data class Session(val sessionId: String, override val title: String) : ChatRoom {
        override val roomId: String get() = "session:$sessionId"
    }

    data class Group(val groupId: String, override val title: String) : ChatRoom {
        override val roomId: String get() = "group:$groupId"
    }
}
