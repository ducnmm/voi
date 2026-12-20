package com.voi.app.core.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.voi.app.core.model.CommunityEffectiveStatus
import com.voi.app.core.model.CommunityReportType
import com.voi.app.core.model.NotificationType
import com.voi.app.core.model.SessionBadgeState
import com.voi.app.core.model.SkillLevel
import java.util.Locale

enum class AppLanguage(val wireCode: String, val nativeLabel: String, val locale: Locale) {
    VIETNAMESE("vi", "Tiếng Việt", Locale("vi", "VN")),
    ENGLISH("en", "English", Locale.US);

    val isVietnamese: Boolean get() = this == VIETNAMESE

    companion object {
        fun fromWire(value: String?): AppLanguage =
            entries.firstOrNull { it.wireCode == value } ?: VIETNAMESE
    }
}

@Immutable
class VoiStrings(val language: AppLanguage) {
    val isVi: Boolean get() = language == AppLanguage.VIETNAMESE
    val locale: Locale get() = language.locale

    private fun t(en: String, vi: String): String = if (isVi) vi else en

    // Tabs & top nav
    val tabSessions get() = t("Sessions", "Buổi tập")
    val tabMessages get() = t("Messages", "Tin nhắn")
    val tabAlerts get() = t("Alerts", "Thông báo")
    val tabProfile get() = t("Profile", "Hồ sơ")
    val hosts get() = t("Hosts", "Host")
    val players get() = t("Players", "Bạn sân")

    // Onboarding
    val onboardTitle1 get() = t("Find a game", "Tìm kèo nhanh")
    val onboardBody1 get() = t(
        "Browse upcoming badminton sessions and grab a spot in seconds.",
        "Xem các kèo cầu lông sắp diễn ra và giữ chỗ chỉ trong vài giây."
    )
    val onboardTitle2 get() = t("Play together", "Chơi cùng nhau")
    val onboardBody2 get() = t(
        "See who's in, hop on the waitlist, and split the cost fairly.",
        "Biết rõ ai tham gia, xếp hàng chờ tự động và chia tiền sân minh bạch."
    )
    val onboardTitle3 get() = t("Build your rep", "Xây dựng uy tín")
    val onboardBody3 get() = t(
        "Rate hosts and players and grow your badminton reputation.",
        "Đánh giá host và bạn sân sau mỗi buổi đánh để cộng đồng chất lượng hơn."
    )
    val next get() = t("Next", "Tiếp tục")
    val getStarted get() = t("Get started", "Bắt đầu")

    // Login
    val loginTagline get() = t(
        "Organize casual badminton sessions with your group.",
        "Tìm kèo cầu lông, rủ bạn ra sân và cùng nhau chơi."
    )
    val continueWithGoogle get() = t("Continue with Google", "Tiếp tục với Google")
    val devSignInTitle get() = t("Quick dev sign-in (Debug)", "Đăng nhập nhanh (Debug)")
    val devSignInButton get() = t("Sign in with dev account", "Đăng nhập tài khoản dev")
    val browseCommunityGuest get() = t("Browse community games", "Xem kèo cộng đồng (không cần đăng nhập)")
    val emailLabel get() = t("Email", "Email")
    val displayNameLabel get() = t("Display name", "Tên hiển thị")
    val signInFailed get() = t("Sign-in failed", "Đăng nhập thất bại")
    val legalPrefix get() = t("By continuing, you agree to our", "Khi tiếp tục, bạn đồng ý với")
    val termsOfUse get() = t("Terms of Use", "Điều khoản sử dụng")
    val privacyPolicy get() = t("Privacy Policy", "Chính sách bảo mật")
    val signInToUnlock get() = t("Sign in to join, chat, or host sessions.", "Đăng nhập để tham gia kèo, nhắn tin hoặc tạo buổi tập.")
    val signIn get() = t("Sign in", "Đăng nhập")

    // Common buttons & states
    val done get() = t("Done", "Xong")
    val cancel get() = t("Cancel", "Hủy")
    val save get() = t("Save", "Lưu")
    val create get() = t("Create", "Tạo")
    val edit get() = t("Edit", "Sửa")
    val close get() = t("Close", "Đóng")
    val ok get() = t("OK", "OK")
    val retry get() = t("Retry", "Thử lại")
    val submit get() = t("Submit", "Gửi")
    val add get() = t("Add", "Thêm")
    val share get() = t("Share", "Chia sẻ")
    val copyLink get() = t("Copy link", "Sao chép link")
    val copied get() = t("Copied", "Đã sao chép")
    val clearFilters get() = t("Clear filters", "Xóa bộ lọc")
    val loading get() = t("Loading…", "Đang tải…")
    val somethingWentWrong get() = t("Something went wrong", "Đã có lỗi xảy ra")

    // Skill labels
    fun skillLabel(level: SkillLevel): String = when (level) {
        SkillLevel.OPEN -> t("Open", "Mọi trình độ")
        SkillLevel.NEWBIE -> t("Newbie", "Mới chơi")
        SkillLevel.YEU -> t("Weak", "Yếu")
        SkillLevel.TBY -> "TBY"
        SkillLevel.TB_MINUS -> "TB-"
        SkillLevel.TB -> "TB"
        SkillLevel.TB_PLUS -> "TB+"
        SkillLevel.TBK -> "TBK"
        SkillLevel.KHA -> t("Strong", "Khá")
    }

    fun formatSkillLevels(levels: Collection<SkillLevel>): String =
        SkillLevel.formatRange(levels) { skillLabel(it) }

    // Status badges
    fun sessionBadgeText(state: SessionBadgeState): String? = when (state) {
        SessionBadgeState.OPEN -> null
        SessionBadgeState.SOON -> t("Starting soon", "Sắp bắt đầu")
        SessionBadgeState.FILLING_UP -> t("Few spots left", "Sắp hết chỗ")
        SessionBadgeState.FULL -> t("Full", "Đủ người")
        SessionBadgeState.ENDED -> t("Ended", "Đã kết thúc")
        SessionBadgeState.CANCELLED -> t("Cancelled", "Đã hủy")
    }

    fun communityStatusText(status: CommunityEffectiveStatus): String = when (status) {
        CommunityEffectiveStatus.OPEN -> t("Contact to confirm", "Liên hệ xác nhận")
        CommunityEffectiveStatus.FULL -> t("Full", "Đủ người")
        CommunityEffectiveStatus.CANCELLED -> t("Cancelled", "Đã hủy")
        CommunityEffectiveStatus.EXPIRED -> t("Started", "Đã diễn ra")
        CommunityEffectiveStatus.UNAVAILABLE -> t("Unavailable", "Không khả dụng")
    }

    // Feed & Filters
    val searchSessions get() = t("Search sessions", "Tìm kèo, tên sân…")
    val filtersTitle get() = t("Filters", "Bộ lọc")
    val filterShow get() = t("Show", "Hiển thị")
    val upcoming get() = t("Upcoming", "Sắp tới")
    val past get() = t("Past", "Đã qua")
    val availability get() = t("Availability", "Chỗ trống")
    val onlyShowAvailable get() = t("Only show available", "Chỉ hiện kèo còn chỗ")
    val savedOnly get() = t("Saved only", "Chỉ hiện đã lưu")
    val area get() = t("Area", "Khu vực")
    val allAreas get() = t("All areas", "Tất cả khu vực")
    val skillLevelTitle get() = t("Skill level", "Trình độ")
    val venueTitle get() = t("Venue", "Sân cầu lông")
    val sortBy get() = t("Sort by", "Sắp xếp")
    val sortDate get() = t("Date", "Thời gian")
    val sortPrice get() = t("Price", "Chi phí")
    val sortSpots get() = t("Open spots", "Chỗ trống")
    val availableChip get() = t("Available", "Còn chỗ")
    val loadMoreSessions get() = t("Load more sessions", "Tải thêm kèo")
    val noResults get() = t("No results", "Không có kết quả")
    val noMatchesTitle get() = t("No matching sessions", "Không có kèo phù hợp")
    val noMatchesBody get() = t("Try broadening your filters or area.", "Thử mở rộng bộ lọc hoặc khu vực tìm kiếm.")
    val noPastSessions get() = t("No past sessions", "Chưa có buổi tập đã qua")
    val noSessionsYet get() = t("No sessions yet", "Chưa có buổi tập nào")
    val noSessionsHint get() = t("Tap + to schedule your next badminton game.", "Nhấn + để tạo buổi đánh cầu tiếp theo.")
    fun courtsCount(n: Int) = if (isVi) "$n sân" else if (n == 1) "1 court" else "$n courts"
    fun slotsLeft(n: Int) = if (n <= 0) t("Full", "Đủ người") else if (isVi) "Còn $n chỗ" else "$n slots left"
    fun lookingFor(n: Int) = if (isVi) "Tuyển $n người" else "Looking for $n"
    fun hostPrefix(name: String) = if (isVi) "Chủ kèo: $name" else "Host: $name"

    // Community Detail & Report
    val communitySessionTitle get() = t("Community game", "Kèo cộng đồng")
    val notRecentlyVerified get() = t("Not recently verified", "Chưa xác minh gần đây")
    val staleBannerBody get() = t(
        "Information has not been verified recently. Confirm with the host before heading out.",
        "Thông tin chưa được xác minh gần đây. Hãy nhắn xác nhận với chủ kèo trước khi ra sân."
    )
    val scheduleAndVenue get() = t("Schedule & venue", "Lịch & địa điểm")
    val timeLabel get() = t("Time", "Thời gian")
    val feeLabel get() = t("Fee", "Chi phí")
    val directions get() = t("Directions", "Chỉ đường")
    val findVenue get() = t("Find venue", "Tìm sân")
    val postDetails get() = t("Post details", "Nội dung bài gốc")
    val contactHost get() = t("Contact host", "Liên hệ chủ kèo")
    val postOrganizer get() = t("Post organizer", "Chủ kèo bài đăng")
    val contactHostHelper get() = t(
        "Community games are confirmed directly with the host outside Voi.",
        "Kèo cộng đồng được xác nhận trực tiếp với chủ kèo ngoài Voi."
    )
    val messageOnZalo get() = t("Message on Zalo", "Nhắn Zalo")
    fun callPhone(phone: String) = if (isVi) "Gọi $phone" else "Call $phone"
    val openOriginalPost get() = t("Open original post", "Mở bài gốc Facebook")
    val sourceLabel get() = t("Source", "Nguồn bài đăng")
    val reportWrongInfo get() = t("Report wrong info or request removal", "Báo sai thông tin / yêu cầu gỡ")
    val reportTitle get() = t("Report listing", "Báo cáo kèo")
    fun reportReasonLabel(type: CommunityReportType): String = when (type) {
        CommunityReportType.WRONG_INFO -> t("Wrong information", "Thông tin sai lệch")
        CommunityReportType.FULL -> t("Already full", "Kèo đã đủ người")
        CommunityReportType.CANCELLED -> t("Session cancelled", "Kèo đã hủy")
        CommunityReportType.REMOVAL_REQUEST -> t("Request removal", "Yêu cầu gỡ bài")
    }
    val reportNotePlaceholder get() = t("Details (optional)", "Chi tiết bổ sung (không bắt buộc)")
    val reportContactPlaceholder get() = t("Your contact (optional)", "Liên hệ của bạn (không bắt buộc)")
    val reportPrivacyNote get() = t(
        "Only used by moderators to review this listing.",
        "Chỉ dùng cho quản trị viên xác minh và xử lý bài đăng này."
    )
    val reportReceived get() = t("Report received", "Đã tiếp nhận báo cáo")
    val reportReceivedBody get() = t(
        "Thanks for letting us know. We'll review this listing shortly.",
        "Cảm ơn bạn đã báo tin. Chúng mình sẽ kiểm tra bài đăng này sớm."
    )

    // Map
    val nearbyTitle get() = t("Nearby", "Sân quanh đây")
    val noVenueLocations get() = t("No venue locations", "Chưa có tọa độ sân")
    val noVenueLocationsBody get() = t(
        "Venue coordinates have not been verified.",
        "Tọa độ các sân hiện chưa được xác minh."
    )
    val unverifiedCoordsNote get() = t(
        "Venue coordinates have not been verified.",
        "Tọa độ sân này chưa được xác minh."
    )
    val openDetails get() = t("Open details", "Xem chi tiết")

    // Create / Edit / Duplicate Session
    val newSessionTitle get() = t("New Session", "Tạo buổi tập")
    val editSessionTitle get() = t("Edit session", "Chỉnh sửa buổi tập")
    val groupSection get() = t("Group", "Nhóm")
    val sessionSection get() = t("Session", "Thông tin buổi tập")
    val titlePlaceholder get() = t("Title (optional)", "Tiêu đề (không bắt buộc)")
    val venuePlaceholder get() = t("Venue name", "Tên sân cầu lông")
    val venueBranchLabel get() = t("Venue branch", "Chọn sân chuẩn")
    val useEnteredVenue get() = t("Use entered venue name", "Dùng tên sân tự nhập")
    val levelLabel get() = t("Level", "Trình độ")
    val photosSection get() = t("Photos (up to 6)", "Ảnh sân (tối đa 6 ảnh)")
    val addPhotos get() = t("Add photos", "Thêm ảnh")
    val uploadingPhotos get() = t("Uploading…", "Đang tải ảnh…")
    val timeSection get() = t("Time", "Thời gian")
    val startsLabel get() = t("Starts", "Bắt đầu")
    val endsLabel get() = t("Ends", "Kết thúc")
    val repeatWeekly get() = t("Repeat weekly (4 weeks)", "Lặp hàng tuần (4 tuần)")
    val capacitySection get() = t("Capacity", "Số lượng")
    val courtsLabel get() = t("Courts", "Số sân")
    val maxPlayersLabel get() = t("Max players", "Số người tối đa")
    val costSection get() = t("Cost", "Chi phí")
    val trackCosts get() = t("Track cost & payments", "Theo dõi chia tiền & thanh toán")
    val setPrice get() = t("Set price", "Giá cố định")
    val splitCosts get() = t("Split costs", "Chia đều chi phí")
    val pricePerPlayer get() = t("Price per player", "Phí mỗi người")
    val courtFee get() = t("Court fee", "Tiền sân")
    val shuttlecocks get() = t("Shuttlecocks", "Tiền cầu")
    val total get() = t("Total", "Tổng cộng")
    val perPlayer get() = t("Per player", "Mỗi người")

    // Session Detail
    val sessionCancelledBanner get() = t("This session was cancelled.", "Buổi tập này đã bị hủy.")
    fun joinedSummary(joined: Int, max: Int) = if (isVi) "$joined/$max tham gia" else "$joined/$max joined"
    fun waitingSummary(count: Int) = if (isVi) "$count chờ" else "$count waiting"
    val yourRsvp get() = t("Your RSVP", "Tham gia buổi tập")
    val join get() = t("Join", "Tham gia")
    val joined get() = t("Joined", "Đã tham gia")
    val joinWaitlist get() = t("Join waitlist", "Vào hàng chờ")
    val onWaitlist get() = t("On waitlist", "Đang ở hàng chờ")
    val maybe get() = t("Maybe", "Có thể")
    val cantGo get() = t("Can't go", "Không đi được")
    fun waitlistPositionText(pos: Int) = if (isVi) "Bạn đang xếp thứ #$pos trong hàng chờ." else "You're #$pos on the waitlist."
    val rsvpStatusJoined get() = t("You're in for this session.", "Bạn đã có chỗ trong buổi tập này.")
    val rsvpStatusMaybe get() = t("Marked as maybe.", "Bạn đã đánh dấu Có thể.")
    val rsvpStatusDeclined get() = t("Marked as not going.", "Bạn đã báo không tham gia.")
    val rsvpStatusFull get() = t("Session is full. Join the waitlist to be promoted automatically.", "Đã đủ người. Vào hàng chờ để tự động đôn lên khi có chỗ trống.")
    val rsvpStatusOpen get() = t("Spots are open — grab yours now.", "Vẫn còn chỗ trống — tham gia ngay.")
    val costSplitTitle get() = t("Cost split", "Chia tiền sân")
    fun paidFraction(paid: Int, total: Int) = if (isVi) "$paid/$total đã đóng" else "$paid/$total paid"
    fun unpaidShareNote(formatted: String) = if (isVi) {
        "Phần của bạn là $formatted. Thanh toán trực tiếp cho chủ sân tại buổi tập."
    } else {
        "Your share is $formatted. Settle directly with the host at the court."
    }
    val paid get() = t("Paid", "Đã đóng")
    val unpaid get() = t("Unpaid", "Chưa đóng")
    val lineupTitle get() = t("Lineup", "Xếp sân")
    val notAssigned get() = t("Not assigned", "Chưa xếp sân")
    val bench get() = t("Bench", "Dự bị")
    val attendanceTitle get() = t("Check-in", "Điểm danh")
    val checkedIn get() = t("Checked in", "Đã có mặt")
    val markPresent get() = t("Check in", "Điểm danh")
    val matchResultsTitle get() = t("Match results", "Tỉ số trận đấu")
    val noResultsYet get() = t("No results yet.", "Chưa có kết quả trận đấu.")
    val ratePlayersTitle get() = t("Rate players", "Đánh giá bạn sân")
    val rate get() = t("Rate", "Đánh giá")
    val waitlistTitle get() = t("Waitlist", "Danh sách chờ")
    val qrJoinSession get() = t("QR: join session", "Mã QR mời vào kèo")
    val addToCalendar get() = t("Add to Calendar", "Thêm vào Lịch")
    val duplicateNextWeek get() = t("Duplicate next week", "Nhân bản tuần sau")
    val cancelSession get() = t("Cancel session", "Hủy buổi tập")
    val cancelSessionConfirm get() = t("Cancel this session? Participants will be notified.", "Hủy buổi tập này? Người tham gia sẽ nhận được thông báo.")

    // Lineup, Scores, Reviews
    val lineupHint get() = t(
        "Tap a player to move them between courts or the bench.",
        "Chạm vào người chơi để chuyển giữa các sân hoặc hàng dự bị."
    )
    fun moveTo(court: String) = if (isVi) "Chuyển sang $court" else "Move to $court"
    fun assignTo(court: String) = if (isVi) "Xếp vào $court" else "Assign to $court"
    val sendToBench get() = t("Send to bench", "Chuyển ra dự bị")
    val addScoreTitle get() = t("Add score", "Thêm tỉ số")
    val matchLabel get() = t("Match", "Trận / Sân")
    val teamA get() = t("Team A", "Đội A")
    val teamB get() = t("Team B", "Đội B")
    val writeReviewTitle get() = t("Write review", "Viết đánh giá")
    val reviewPlaceholder get() = t("Share how it went…", "Chia sẻ cảm nhận về buổi đánh…")

    // Invites
    val openInviteTitle get() = t("Open invite", "Mở lời mời")
    val inviteTokenPlaceholder get() = t("Paste invite link or token", "Dán link hoặc mã lời mời")
    val lookUpInvite get() = t("Look up invite", "Tìm lời mời")
    val invitedToSession get() = t("You're invited to", "Bạn được mời tham gia")
    val invitedToGroup get() = t("You're invited to the group", "Bạn được mời vào nhóm")
    val joinGroup get() = t("Join group", "Tham gia nhóm")
    val joinedGroup get() = t("Joined group", "Đã vào nhóm")
    val signInToAcceptInvite get() = t("Sign in to accept this invite.", "Đăng nhập để chấp nhận lời mời này.")
    fun joinNamed(name: String) = if (isVi) "Tham gia $name" else "Join $name"
    val shareInviteDetail get() = t(
        "Scan or tap the link to join.",
        "Quét mã QR hoặc mở link để tham gia."
    )
    val hostOnlyInviteError get() = t(
        "Only a group host can share this invite.",
        "Chỉ quản trị viên nhóm mới có thể tạo link mời."
    )

    // Messages & Chat
    val groupsTitle get() = t("Groups", "Nhóm")
    val createGroupTitle get() = t("New group", "Tạo nhóm mới")
    val groupNamePlaceholder get() = t("Group name", "Tên nhóm")
    val groupDescPlaceholder get() = t("Description (optional)", "Mô tả (không bắt buộc)")
    fun groupSubtitle(members: Int, upcoming: Int): String = if (isVi) {
        if (upcoming > 0) "$members thành viên · $upcoming sắp tới" else "$members thành viên"
    } else {
        val m = if (members == 1) "1 member" else "$members members"
        if (upcoming > 0) "$m · $upcoming upcoming" else m
    }
    val noChatsYet get() = t("No chats yet", "Chưa có cuộc trò chuyện nào")
    val messagePlaceholder get() = t("Message", "Nhắn tin…")
    val loadOlderMessages get() = t("Load older messages", "Tải tin nhắn cũ hơn")
    val reportMessage get() = t("Report message", "Báo cáo tin nhắn")
    val reportReview get() = t("Report review", "Báo cáo đánh giá")
    val reportUser get() = t("Report user", "Báo cáo người dùng")
    val blockUser get() = t("Block user", "Chặn người dùng")
    val unblockUser get() = t("Unblock user", "Bỏ chặn")
    val spamOrScam get() = t("Spam or scam", "Spam hoặc lừa đảo")
    val harassment get() = t("Harassment or abuse", "Quấy rối hoặc xúc phạm")
    val inappropriate get() = t("Inappropriate content", "Nội dung không phù hợp")
    val blockConfirmBody get() = t(
        "You will no longer see messages or reviews from this user. You can unblock them anytime in Settings.",
        "Bạn sẽ không còn thấy tin nhắn hoặc đánh giá từ người dùng này. Có thể bỏ chặn bất cứ lúc nào trong Cài đặt."
    )
    val reportSubmittedTitle get() = t("Report submitted", "Đã gửi báo cáo")
    val reportSubmittedBody get() = t(
        "Thanks for helping keep the community safe. This content has been hidden.",
        "Cảm ơn bạn đã giữ cộng đồng an toàn. Nội dung này đã được ẩn."
    )

    // Alerts
    val markAllRead get() = t("Mark all read", "Đọc tất cả")
    val allCaughtUp get() = t("You're all caught up.", "Bạn đã xem hết thông báo.")
    fun notificationTitle(type: NotificationType): String = when (type) {
        NotificationType.WAITLIST_PROMOTION -> t("You're in!", "Bạn đã có chỗ!")
        NotificationType.SESSION_CANCELLED -> t("Session cancelled", "Buổi tập đã hủy")
        NotificationType.SESSION_CHANGED -> t("Session updated", "Buổi tập đã cập nhật")
        NotificationType.SESSION_REMINDER -> t("Session reminder", "Nhắc lịch ra sân")
    }
    fun notificationBody(type: NotificationType, sessionName: String?): String {
        val name = sessionName?.takeIf { it.isNotBlank() } ?: t("your session", "buổi tập của bạn")
        return when (type) {
            NotificationType.WAITLIST_PROMOTION -> t("A spot opened up in $name.", "Có chỗ trống mới ở $name.")
            NotificationType.SESSION_CANCELLED -> t("$name was cancelled.", "$name đã bị hủy.")
            NotificationType.SESSION_CHANGED -> t("$name was updated.", "$name vừa có thay đổi.")
            NotificationType.SESSION_REMINDER -> t("$name is coming up.", "$name sắp diễn ra.")
        }
    }

    // People & Profile
    val youBadge get() = t("You", "Bạn")
    val newBadge get() = t("New", "Mới")
    val follow get() = t("Follow", "Theo dõi")
    val following get() = t("Following", "Đang theo dõi")
    val hostedStat get() = t("Hosted", "Tổ chức")
    val joinedStat get() = t("Joined", "Tham gia")
    val ratingStat get() = t("Rating", "Đánh giá")
    val reviewsStat get() = t("Reviews", "Nhận xét")
    val noReviewsYet get() = t("No reviews yet.", "Chưa có đánh giá nào.")
    val userBlockedBanner get() = t("You have blocked this user.", "Bạn đã chặn người dùng này.")
    fun activitySummary(hosted: Int, joined: Int): String = if (isVi) {
        when {
            hosted > 0 && joined > 0 -> "$hosted tổ chức · $joined tham gia"
            hosted > 0 -> "$hosted buổi tổ chức"
            else -> "$joined buổi tham gia"
        }
    } else {
        when {
            hosted > 0 && joined > 0 -> "$hosted hosted · $joined joined"
            hosted > 0 -> "$hosted hosted"
            else -> "$joined joined"
        }
    }
    val eventsSection get() = t("Events", "Sự kiện")
    val createEvent get() = t("Create event", "Tạo buổi tập")
    val manageEvents get() = t("Manage events", "Quản lý buổi tập")
    val profileSection get() = t("Profile", "Hồ sơ cá nhân")
    val defaultSkill get() = t("Default skill", "Trình độ mặc định")
    val saveChanges get() = t("Save changes", "Lưu thay đổi")
    val profileSaved get() = t("Profile updated.", "Đã cập nhật hồ sơ.")
    val settings get() = t("Settings", "Cài đặt")

    // Settings
    val notificationsSection get() = t("Notifications", "Thông báo")
    val remindersToggle get() = t("Reminders", "Nhắc lịch trước giờ chơi")
    val statusChangesToggle get() = t("Status changes", "Thay đổi & hủy buổi tập")
    val waitlistToggle get() = t("Waitlist updates", "Cập nhật hàng chờ")
    val syncedWithAccount get() = t("Synced with your account when online.", "Tự động đồng bộ với tài khoản của bạn.")
    val appearanceSection get() = t("Appearance", "Giao diện")
    val themeSystem get() = t("System", "Hệ thống")
    val themeLight get() = t("Light", "Sáng")
    val themeDark get() = t("Dark", "Tối")
    val languageSection get() = t("Language", "Ngôn ngữ")
    val safetySection get() = t("Safety", "An toàn")
    val blockedUsers get() = t("Blocked users", "Người dùng đã chặn")
    val noBlockedUsers get() = t("No blocked users.", "Chưa chặn người dùng nào.")
    val aboutSection get() = t("About", "Thông tin")
    val versionLabel get() = t("Version", "Phiên bản")
    val accountSection get() = t("Account", "Tài khoản")
    val signOut get() = t("Sign out", "Đăng xuất")
    val deleteAccount get() = t("Delete account", "Xóa tài khoản")
    val deleteAccountTitle get() = t("Delete account?", "Xóa tài khoản?")
    val deleteAccountBody get() = t(
        "This permanently deletes your Voi account and profile. Cancel hosted sessions and remove other members from groups you created first.",
        "Hành động này sẽ xóa vĩnh viễn tài khoản và hồ sơ Voi của bạn. Hãy hủy các buổi tập đang tổ chức và xóa thành viên khác khỏi nhóm bạn tạo trước."
    )

    // Legal Documents (bilingual EN & VI)
    fun legalSections(isPrivacy: Boolean): List<Pair<String, String>> = if (isPrivacy) {
        if (isVi) listOf(
            "1. Dữ liệu chúng tôi thu thập" to "Voi chỉ thu thập thông tin cần thiết để tổ chức buổi đánh cầu lông: địa chỉ email, tên hiển thị, ảnh đại diện, trình độ mặc định, thông tin nhóm/buổi tập, danh sách RSVP, tin nhắn phòng chat và mã thiết bị thông báo đẩy (FCM/APNs) nếu bạn bật thông báo.",
            "2. Mục đích sử dụng" to "Dữ liệu dùng để đồng bộ lịch chơi, quản lý hàng chờ, xếp sân, tính chi phí chia sân, gửi nhắc lịch và hỗ trợ tìm kiếm kèo cộng đồng. Chúng tôi không bán dữ liệu cá nhân cho bên thứ ba.",
            "3. Kèo cộng đồng" to "Các kèo cộng đồng hiển thị thông tin công khai kèm nguồn gốc rõ ràng và nút báo sai/yêu cầu gỡ. Mọi liên hệ Zalo/điện thoại diễn ra trực tiếp ngoài Voi.",
            "4. Lưu trữ & xóa tài khoản" to "Token đăng nhập được mã hóa trên thiết bị của bạn. Bạn có thể xóa vĩnh viễn tài khoản bất cứ lúc nào trong Cài đặt → Xóa tài khoản."
        ) else listOf(
            "1. Information We Collect" to "Voi collects only what is needed to coordinate badminton sessions: your email address, display name, profile photo, default skill level, group/session records, RSVP status, chat messages, and push notification tokens (FCM/APNs) when enabled.",
            "2. How We Use It" to "Your data powers session scheduling, automatic waitlists, court lineups, cost-split summaries, reminders, and community discovery. We never sell personal data to third parties.",
            "3. Community Listings" to "Community games are displayed with source attribution and a reporting/removal workflow. Contact via Zalo, phone, or Facebook happens directly outside Voi.",
            "4. Security & Account Deletion" to "Auth tokens are encrypted on your device. You may permanently delete your account at any time in Settings → Delete account."
        )
    } else {
        if (isVi) listOf(
            "1. Phạm vi dịch vụ" to "Voi là công cụ sắp xếp lịch đánh cầu lông nhóm và khám phá kèo cộng đồng. Voi không thu tiền hộ, không xử lý thanh toán ngân hàng và không đặt sân hộ.",
            "2. Trách nhiệm người dùng" to "Bạn chịu trách nhiệm về tính chính xác của buổi tập do mình tạo, tự xác nhận khi tham gia kèo cộng đồng và thanh toán trực tiếp với chủ kèo tại sân.",
            "3. Quy tắc cộng đồng" to "Không đăng nội dung spam, lừa đảo, quấy rối hoặc mạo danh. Bạn có thể báo cáo tin nhắn, đánh giá, kèo cộng đồng hoặc chặn người dùng ngay trong ứng dụng.",
            "4. Chấm dứt sử dụng" to "Bạn có thể ngừng sử dụng và xóa tài khoản bất cứ lúc nào trong phần Cài đặt."
        ) else listOf(
            "1. Scope of Service" to "Voi helps badminton groups organize sessions and discover community drop-in games. Voi does not process in-app payments, hold funds, or book venues on your behalf.",
            "2. User Responsibilities" to "Hosts are responsible for accurate session details, and players settle court/shuttlecock costs directly with the host. Always verify community listings with the organizer before traveling.",
            "3. Community Conduct" to "Spam, scams, harassment, and abusive content are prohibited. Use in-app report and block controls whenever needed.",
            "4. Termination" to "You may stop using Voi and delete your account at any time from Settings."
        )
    }
}

val LocalVoiStrings = staticCompositionLocalOf { VoiStrings(AppLanguage.VIETNAMESE) }
