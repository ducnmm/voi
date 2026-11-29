import CoreLocation
import SwiftUI

enum SkillLevel: String, Codable, CaseIterable, Identifiable, Hashable {
    case open = "OPEN"
    case newbie = "NEWBIE"
    case yeu = "YEU"
    case tby = "TBY"
    case tbMinus = "TB_MINUS"
    case tb = "TB"
    case tbPlus = "TB_PLUS"
    case tbk = "TBK"
    case kha = "KHA"

    var id: String { rawValue }

    static let ladder: [SkillLevel] = [.newbie, .yeu, .tby, .tbMinus, .tb, .tbPlus, .tbk, .kha]

    var label: String {
        switch self {
        case .open: "Open"
        case .newbie: "Newbie"
        case .yeu: "Weak"
        case .tby: "TBY"
        case .tbMinus: "TB-"
        case .tb: "TB"
        case .tbPlus: "TB+"
        case .tbk: "TBK"
        case .kha: "Strong"
        }
    }

    var localizedLabel: String {
        NSLocalizedString(label, comment: "skill level")
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let raw = try container.decode(String.self)
        if let exact = SkillLevel(rawValue: raw) {
            self = exact
            return
        }
        switch raw {
        case "BEGINNER": self = .yeu
        case "INTERMEDIATE": self = .tb
        case "ADVANCED": self = .kha
        default: self = .open
        }
    }

    static func normalized(_ levels: [SkillLevel]) -> [SkillLevel] {
        if levels.isEmpty || levels.contains(.open) {
            return [.open]
        }
        let set = Set(levels)
        let sorted = ladder.filter { set.contains($0) }
        return sorted.isEmpty ? [.open] : sorted
    }

    static func formatRange(_ levels: [SkillLevel]) -> String {
        let norm = normalized(levels)
        if norm.count == 1, let only = norm.first {
            return only.localizedLabel
        }
        let indices = norm.compactMap { ladder.firstIndex(of: $0) }
        if indices.count == norm.count,
           let first = indices.first,
           let last = indices.last,
           last - first == norm.count - 1 {
            return "\(norm.first!.localizedLabel) – \(norm.last!.localizedLabel)"
        }
        return norm.map(\.localizedLabel).joined(separator: " · ")
    }
}

enum RsvpStatus: String, Codable {
    case joined = "JOINED"
    case maybe = "MAYBE"
    case declined = "DECLINED"
    case waitlisted = "WAITLISTED"
    case cancelled = "CANCELLED"

    var label: String {
        switch self {
        case .joined: "Joined"
        case .maybe: "Maybe"
        case .declined: "Can't go"
        case .waitlisted: "Waitlisted"
        case .cancelled: "Cancelled"
        }
    }
}

enum PaymentStatus: String, Codable {
    case notRequired = "NOT_REQUIRED"
    case unpaid = "UNPAID"
    case paid = "PAID"
}

struct Player: Identifiable, Hashable {
    let id: String
    let displayName: String
    let skillLevel: SkillLevel
    var avatarUrl: URL? = nil

    var initials: String {
        String(displayName.prefix(1)).uppercased()
    }

    /// Uploaded or Google photo. `AvatarView` falls back to initials when nil.
    var displayAvatarUrl: URL? { avatarUrl }
}

struct Participant: Identifiable, Hashable {
    let id: String
    let player: Player
    var rsvpStatus: RsvpStatus
    var waitlistPosition: Int?
    var hasPaid: Bool
    var isCheckedIn: Bool = false
}

extension Participant {
    static func joined(_ player: Player, paid: Bool = false) -> Participant {
        Participant(id: "p-\(player.id)", player: player, rsvpStatus: .joined, waitlistPosition: nil, hasPaid: paid)
    }

    static func waitlisted(_ player: Player, position: Int) -> Participant {
        Participant(id: "p-\(player.id)", player: player, rsvpStatus: .waitlisted, waitlistPosition: position, hasPaid: false)
    }
}

struct CourtLineup: Identifiable, Hashable {
    let id: String
    let label: String
    var players: [Player]
}

struct SessionSummary: Identifiable, Hashable {
    let id: String
    var groupId: String? = nil
    /// Server host user id — used for host-only UI gates.
    var hostUserId: String = ""
    var title: String
    var startsAt: Date
    var endsAt: Date
    var venueName: String
    var courtCount: Int
    var maxPlayers: Int
    var skillLevels: [SkillLevel]
    var skillLevel: SkillLevel {
        get { skillLevels.first ?? .open }
        set { skillLevels = SkillLevel.normalized([newValue]) }
    }
    var skillLabel: String { SkillLevel.formatRange(skillLevels) }
    var feeTotalVnd: Int?
    var shuttlecockCostVnd: Int?
    /// When set, every player pays this fixed amount (host-set price); otherwise
    /// the cost is split from the court + shuttlecock total.
    var fixedPricePerPlayerVnd: Int? = nil
    /// When false, hide payment tracking UI (server `costTrackingEnabled`).
    var costTrackingEnabled: Bool = true
    var venueId: String? = nil
    var venue: VenueDTO? = nil
    var venueLat: Double? = nil
    var venueLng: Double? = nil
    var courts: [CourtLineup]
    var participants: [Participant]
    /// Feed/invite payloads omit participant rows; counts then come from the server summary.
    var listedJoinedPlayerCount: Int? = nil
    var listedWaitlistCount: Int? = nil
    var inviteUrl: String?
    /// Event photos. When empty, `photos` falls back to deterministic mock images.
    var imageUrls: [URL] = []
    var isCancelled: Bool = false
}

// MARK: - Status

enum SessionStatus {
    case open, fillingUp, full, soon, ended, cancelled
}

extension SessionSummary {
    var status: SessionStatus {
        if isCancelled { return .cancelled }
        if endsAt < Date() { return .ended }
        if isFull { return .full }
        if availableSlots <= 2 { return .fillingUp }
        if startsAt.timeIntervalSinceNow <= 60 * 60 * 24 { return .soon }
        return .open
    }
}

// MARK: - Derived values

extension SessionSummary {
    var joinedParticipants: [Participant] {
        participants.filter { $0.rsvpStatus == .joined }
    }

    var joinedPlayerCount: Int {
        if participants.isEmpty, let listedJoinedPlayerCount {
            return listedJoinedPlayerCount
        }
        return joinedParticipants.count
    }

    var waitlist: [Participant] {
        participants
            .filter { $0.rsvpStatus == .waitlisted }
            .sorted { ($0.waitlistPosition ?? .max) < ($1.waitlistPosition ?? .max) }
    }

    var waitlistCount: Int {
        if participants.isEmpty, let listedWaitlistCount {
            return listedWaitlistCount
        }
        return waitlist.count
    }

    var paidCount: Int { joinedParticipants.filter { $0.hasPaid }.count }

    var availableSlots: Int {
        max(maxPlayers - joinedPlayerCount, 0)
    }

    var isFull: Bool { joinedPlayerCount >= maxPlayers }

    /// Joined players that are not yet placed on any court.
    var benchPlayers: [Player] {
        let assigned = Set(courts.flatMap { $0.players.map(\.id) })
        return joinedParticipants
            .map(\.player)
            .filter { !assigned.contains($0.id) }
    }

    var totalCostVnd: Int {
        if let fixedPricePerPlayerVnd {
            return fixedPricePerPlayerVnd * joinedPlayerCount
        }
        return (feeTotalVnd ?? 0) + (shuttlecockCostVnd ?? 0)
    }

    var perPlayerCostVnd: Int? {
        if let fixedPricePerPlayerVnd { return fixedPricePerPlayerVnd }
        guard joinedPlayerCount > 0 else { return nil }
        return Int(ceil(Double(totalCostVnd) / Double(joinedPlayerCount)))
    }

    /// A resolved venue never falls back to stale coordinates or demo locations.
    var mapCoordinate: CLLocationCoordinate2D? {
        let latitude: Double?
        let longitude: Double?
        if let venue {
            guard venue.locationVerified else { return nil }
            latitude = venue.latitude
            longitude = venue.longitude
        } else {
            latitude = venueLat
            longitude = venueLng
        }
        guard let latitude, let longitude, latitude.isFinite, longitude.isFinite,
              (-90...90).contains(latitude), (-180...180).contains(longitude) else { return nil }
        return CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }

    var venueSearchURL: URL? {
        var components = URLComponents(string: "https://www.google.com/maps/search/")
        let query = [venue?.name ?? venueName, venue?.address].compactMap { $0 }.joined(separator: ", ")
        components?.queryItems = [URLQueryItem(name: "api", value: "1"), URLQueryItem(name: "query", value: query)]
        return components?.url
    }
}

// MARK: - Display helpers

extension SessionSummary {
    /// Real event photos uploaded for this session. When empty, views display a
    /// clean native badminton cover illustration rather than random placeholder stock.
    var photos: [URL] {
        imageUrls
    }

    /// "07:00-09:00"
    var timeRange: String {
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm"
        return "\(formatter.string(from: startsAt))-\(formatter.string(from: endsAt))"
    }

    /// Localised weekday + day + month, e.g. "Sat, 28 Jun" / "Th 7, 28 thg 6".
    var dateLabel: String {
        let formatter = DateFormatter()
        formatter.locale = .appLanguage
        formatter.setLocalizedDateFormatFromTemplate("EEEdMMM")
        return formatter.string(from: startsAt)
    }

    /// "3 slots left" or "Full" — shown on the card.
    var slotsLabel: String {
        if isFull {
            return NSLocalizedString("Full", comment: "session is full")
        }
        return String(
            format: NSLocalizedString("%lld slots left", comment: "available slots"),
            availableSlots
        )
    }
}

// MARK: - Filtering

/// Criteria used to narrow the Sessions list. An empty filter matches everything.
struct SessionFilter: Equatable {
    var skillLevels: Set<SkillLevel> = []
    var venues: Set<String> = []
    var availableOnly = false

    var isActive: Bool {
        !skillLevels.isEmpty || !venues.isEmpty || availableOnly
    }

    func matches(_ session: SessionSummary) -> Bool {
        if !skillLevels.isEmpty {
            let sessionSet = Set(session.skillLevels)
            if !sessionSet.contains(.open) && skillLevels.isDisjoint(with: sessionSet) {
                return false
            }
        }
        if !venues.isEmpty, !venues.contains(session.venueName) { return false }
        if availableOnly, session.isFull { return false }
        return true
    }
}

// MARK: - Chat & scores

struct ChatMessage: Identifiable, Hashable {
    let id: String
    let author: Player
    let text: String
    let date: Date
}

struct MatchScore: Identifiable, Hashable {
    let id: String
    let label: String
    let scoreA: Int
    let scoreB: Int
}

enum SortOrder: String, CaseIterable, Identifiable {
    case date, price, spots
    var id: String { rawValue }
    var label: LocalizedStringKey {
        switch self {
        case .date: "Date"
        case .price: "Price"
        case .spots: "Open spots"
        }
    }
}

// MARK: - People

/// A rating + comment left by one `Player` (the author) for a host or player.
struct Review: Identifiable, Hashable {
    let id: String
    let author: Player
    let rating: Int        // 1...5
    let comment: String
    let date: Date

    var authorName: String { author.displayName }
    var authorInitials: String { author.initials }
}

/// A person in your groups. The same user can host and play.
struct PersonProfile: Identifiable, Hashable {
    enum Role { case host, player }

    let player: Player
    var isHost: Bool
    var hostedCount: Int
    var joinedCount: Int
    var reviews: [Review]
    /// Server-supplied stats (used by the directory, where reviews aren't loaded).
    var ratingOverride: Double? = nil
    var reviewCountOverride: Int? = nil

    init(
        player: Player,
        isHost: Bool,
        hostedCount: Int,
        joinedCount: Int,
        reviews: [Review],
        ratingOverride: Double? = nil,
        reviewCountOverride: Int? = nil
    ) {
        self.player = player
        self.isHost = isHost
        self.hostedCount = hostedCount
        self.joinedCount = joinedCount
        self.reviews = reviews
        self.ratingOverride = ratingOverride
        self.reviewCountOverride = reviewCountOverride
    }

    init(
        player: Player,
        role: Role,
        activityCount: Int,
        reviews: [Review],
        ratingOverride: Double? = nil,
        reviewCountOverride: Int? = nil
    ) {
        self.init(
            player: player,
            isHost: role == .host,
            hostedCount: role == .host ? activityCount : 0,
            // Hosts auto-join the sessions they create, so they also play.
            joinedCount: activityCount,
            reviews: reviews,
            ratingOverride: ratingOverride,
            reviewCountOverride: reviewCountOverride
        )
    }

    var role: Role { isHost ? .host : .player }
    var activityCount: Int { isHost ? max(hostedCount, joinedCount) : joinedCount }
    var roleLabel: String {
        if isHost && joinedCount > 0 {
            return NSLocalizedString("Host · Player", comment: "person is both a host and a player")
        }
        if isHost {
            return NSLocalizedString("Host", comment: "person hosts sessions")
        }
        return NSLocalizedString("Player", comment: "person plays sessions")
    }

    var id: String { player.id }
    var name: String { player.displayName }
    var initials: String { player.initials }

    var reviewCount: Int { reviewCountOverride ?? reviews.count }

    var averageRating: Double {
        if let ratingOverride { return ratingOverride }
        guard !reviews.isEmpty else { return 0 }
        return Double(reviews.map(\.rating).reduce(0, +)) / Double(reviews.count)
    }
}

// MARK: - Mock mutations (client-side, no backend)

extension SessionSummary {
    /// Apply an RSVP for a player, creating the participant if needed, then
    /// re-balance joined vs. waitlist against capacity.
    mutating func setRSVP(_ status: RsvpStatus, for player: Player) {
        if let index = participants.firstIndex(where: { $0.player.id == player.id }) {
            participants[index].rsvpStatus = status
            if status != .waitlisted {
                participants[index].waitlistPosition = nil
            }
        } else {
            participants.append(
                Participant(
                    id: "me-\(player.id)",
                    player: player,
                    rsvpStatus: status,
                    waitlistPosition: nil,
                    hasPaid: false
                )
            )
        }
        normalizeRoster()
    }

    mutating func togglePayment(participantId: String) {
        guard let index = participants.firstIndex(where: { $0.id == participantId }) else { return }
        participants[index].hasPaid.toggle()
    }

    mutating func assign(playerId: String, toCourt courtId: String) {
        removeFromCourts(playerId: playerId)
        guard
            let player = participants.first(where: { $0.player.id == playerId })?.player,
            let courtIndex = courts.firstIndex(where: { $0.id == courtId })
        else { return }
        courts[courtIndex].players.append(player)
    }

    mutating func removeFromCourts(playerId: String) {
        for index in courts.indices {
            courts[index].players.removeAll { $0.id == playerId }
        }
    }

    /// Keep joined count within capacity, promote the waitlist into open
    /// slots, renumber the waitlist, and drop unjoined players from courts.
    private mutating func normalizeRoster() {
        var joined = participants.filter { $0.rsvpStatus == .joined }
        var waitlisted = participants
            .filter { $0.rsvpStatus == .waitlisted }
            .sorted { ($0.waitlistPosition ?? .max) < ($1.waitlistPosition ?? .max) }
        let others = participants.filter {
            $0.rsvpStatus != .joined && $0.rsvpStatus != .waitlisted
        }

        while joined.count > maxPlayers {
            waitlisted.insert(joined.removeLast(), at: 0)
        }
        while joined.count < maxPlayers, !waitlisted.isEmpty {
            waitlisted[0].rsvpStatus = .joined
            waitlisted[0].waitlistPosition = nil
            joined.append(waitlisted.removeFirst())
        }

        for index in joined.indices {
            joined[index].rsvpStatus = .joined
            joined[index].waitlistPosition = nil
        }
        for index in waitlisted.indices {
            waitlisted[index].rsvpStatus = .waitlisted
            waitlisted[index].waitlistPosition = index + 1
        }

        participants = joined + waitlisted + others

        let joinedIds = Set(joined.map { $0.player.id })
        for index in courts.indices {
            courts[index].players.removeAll { !joinedIds.contains($0.id) }
        }
    }
}

// MARK: - DTO mapping

extension SessionSummary {
    init(dto: SessionDTO, inviteUrl: String? = nil) {
        let mappedParticipants = (dto.participants ?? []).map(Participant.init(dto:))
        let playersByParticipantId = Dictionary(
            uniqueKeysWithValues: mappedParticipants.map { ($0.id, $0.player) }
        )

        id = dto.id
        groupId = dto.groupId
        hostUserId = dto.hostUserId
        title = dto.title?.isEmpty == false ? dto.title! : dto.venueName
        startsAt = APIDateFormatter.date(from: dto.startsAt)
        endsAt = APIDateFormatter.date(from: dto.endsAt)
        venueName = dto.venue?.name ?? dto.venueName
        venueId = dto.venueId
        venue = dto.venue
        courtCount = dto.courtCount
        maxPlayers = dto.maxPlayers
        skillLevels = SkillLevel.normalized(dto.skillLevels ?? [dto.skillLevel])
        feeTotalVnd = dto.feeTotalVnd
        shuttlecockCostVnd = dto.shuttlecockCostVnd
        // Fixed price from server; prefer explicit feePerPlayerVnd over recomputing.
        fixedPricePerPlayerVnd = dto.feePerPlayerVnd
        costTrackingEnabled = dto.costTrackingEnabled ?? true
        venueLat = dto.venueLat
        venueLng = dto.venueLng
        participants = mappedParticipants
        listedJoinedPlayerCount = dto.summary.joinedPlayerCount
        listedWaitlistCount = dto.summary.waitlistCount
        courts = (dto.courts ?? [])
            .sorted { $0.sortOrder < $1.sortOrder }
            .map { court in
                CourtLineup(
                    id: court.id,
                    label: court.label,
                    players: court.lineupSlots
                        .sorted { $0.slotOrder < $1.slotOrder }
                        .map { slot in
                            playersByParticipantId[slot.participantId]
                                ?? Player(
                                    id: slot.user.id,
                                    displayName: slot.user.displayName,
                                    skillLevel: .open,
                                    avatarUrl: slot.user.avatarUrl
                                )
                        }
                )
            }
        self.inviteUrl = inviteUrl
            ?? dto.inviteUrlToken.map { VoiDeepLink.joinSession(token: $0).url.absoluteString }
        imageUrls = dto.imageUrls ?? []
        isCancelled = dto.status == "CANCELLED"
    }
}

extension Participant {
    init(dto: SessionDTO.Participant) {
        id = dto.id
        player = Player(
            id: dto.user.id,
            displayName: dto.user.displayName,
            skillLevel: dto.user.defaultSkillLevel ?? .open,
            avatarUrl: dto.user.avatarUrl
        )
        rsvpStatus = dto.rsvpStatus
        waitlistPosition = dto.waitlistPosition
        hasPaid = dto.paymentStatus == .paid
        isCheckedIn = dto.checkedInAt != nil
    }
}

// MARK: - Create draft

struct CreateSessionDraft {
    let title: String
    let venueName: String
    let startsAt: Date
    let endsAt: Date
    let courtCount: Int
    let maxPlayers: Int
    let feeTotalVnd: Int
    let shuttlecockCostVnd: Int
    let skillLevels: [SkillLevel]
    let fixedPricePerPlayerVnd: Int?
    var repeatsWeekly: Bool = false
    var imageUrls: [String] = []
    var venueId: String? = nil

    func shifted(byWeeks weeks: Int) -> CreateSessionDraft {
        let offset = TimeInterval(weeks * 7 * 24 * 60 * 60)
        return CreateSessionDraft(
            title: title,
            venueName: venueName,
            startsAt: startsAt.addingTimeInterval(offset),
            endsAt: endsAt.addingTimeInterval(offset),
            courtCount: courtCount,
            maxPlayers: maxPlayers,
            feeTotalVnd: feeTotalVnd,
            shuttlecockCostVnd: shuttlecockCostVnd,
            skillLevels: skillLevels,
            fixedPricePerPlayerVnd: fixedPricePerPlayerVnd,
            repeatsWeekly: false,
            imageUrls: imageUrls,
            venueId: venueId
        )
    }

    var request: CreateSessionRequest {
        let fixed = fixedPricePerPlayerVnd
        let normalizedSkills = SkillLevel.normalized(skillLevels)
        return CreateSessionRequest(
            title: title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : title,
            startsAt: APIDateFormatter.string(from: startsAt),
            endsAt: APIDateFormatter.string(from: endsAt),
            venueName: venueName,
            venueNote: nil,
            courtCount: courtCount,
            maxPlayers: maxPlayers,
            // When fixed price is set, omit split fees so the server uses feePerPlayerVnd.
            feeTotalVnd: fixed == nil ? feeTotalVnd : nil,
            shuttlecockCostVnd: fixed == nil ? shuttlecockCostVnd : nil,
            skillLevels: normalizedSkills,
            visibility: "PRIVATE_LINK",
            costTrackingEnabled: true,
            feePerPlayerVnd: fixed,
            venueLat: nil,
            venueLng: nil,
            imageUrls: imageUrls,
            venueId: venueId
        )
    }

    var updateRequest: UpdateSessionRequest {
        let fixed = fixedPricePerPlayerVnd
        let normalizedSkills = SkillLevel.normalized(skillLevels)
        return UpdateSessionRequest(
            title: title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : title,
            startsAt: APIDateFormatter.string(from: startsAt),
            endsAt: APIDateFormatter.string(from: endsAt),
            venueName: venueName,
            courtCount: courtCount,
            maxPlayers: maxPlayers,
            feeTotalVnd: fixed == nil ? feeTotalVnd : nil,
            shuttlecockCostVnd: fixed == nil ? shuttlecockCostVnd : nil,
            skillLevels: normalizedSkills,
            feePerPlayerVnd: fixed,
            imageUrls: imageUrls,
            venueId: venueId
        )
    }
}

enum CurrencyFormatter {
    static func vnd(_ amount: Int?) -> String {
        guard let amount else {
            return NSLocalizedString("Negotiable", comment: "fee not set / negotiable")
        }
        if amount == 0 {
            return NSLocalizedString("Free", comment: "zero fee")
        }

        let formatter = NumberFormatter()
        formatter.numberStyle = .currency
        formatter.currencyCode = "VND"
        formatter.maximumFractionDigits = 0
        formatter.locale = Locale(identifier: "vi_VN")
        return formatter.string(from: NSNumber(value: amount)) ?? "\(amount) VND"
    }
}
