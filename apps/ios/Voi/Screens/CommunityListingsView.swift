import SwiftUI
import MapKit

// MARK: - Deterministic Tier 2 Court Cover Asset (shared hash with Web)

enum CourtCoverAsset {
    static let count = 4

    static func index(for seed: String?) -> Int {
        guard let seed, !seed.isEmpty else { return 1 }
        var hash: UInt32 = 2166136261
        for byte in seed.utf8 {
            hash ^= UInt32(byte)
            hash = hash &* 16777619
        }
        return Int(hash % UInt32(count)) + 1
    }

    static func name(for seed: String?) -> String {
        "CourtCover\(index(for: seed))"
    }
}

// MARK: - Formatting & safe link helpers

extension CommunityListingDTO {
    var displayHeadline: String {
        venue.name.isEmpty ? title : venue.name
    }

    var displayAddress: String? {
        guard let addr = venue.address, !addr.isEmpty else { return nil }
        return addr
    }

    var displayArea: String? {
        let parts = [venue.district, venue.areaLabel ?? venue.areaCode]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
        return parts.isEmpty ? nil : parts.joined(separator: ", ")
    }

    /// Deduplicated single-string location (avoids repeating district/city already inside address).
    var displayLocation: String? {
        let rawAddr = venue.address?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let lowerAddr = rawAddr.lowercased()
        let areaText = venue.areaLabel ?? venue.areaCode ?? ""
        var parts: [String] = []
        if !rawAddr.isEmpty { parts.append(rawAddr) }
        if let district = venue.district, !district.isEmpty,
           !lowerAddr.contains(district.lowercased()) {
            parts.append(district)
        }
        let hasCity =
            lowerAddr.contains("tp.hcm") ||
            lowerAddr.contains("hồ chí minh") ||
            lowerAddr.contains("hà nội") ||
            lowerAddr.contains("đà nẵng") ||
            (!areaText.isEmpty && lowerAddr.contains(areaText.lowercased()))
        if !areaText.isEmpty && !hasCity && !parts.contains(areaText) {
            parts.append(areaText)
        }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }

    /// Tier 0 (post photos) → Tier 1 (venue photo); empty falls back to Tier 2 court asset.
    var resolvedImageURLs: [URL] {
        let raw: [String]
        if let list = imageUrls, !list.isEmpty {
            raw = list
        } else if let venueImg = venue.imageUrl, !venueImg.isEmpty {
            raw = [venueImg]
        } else {
            raw = []
        }
        return raw.compactMap { URL(string: $0) }
    }

    var coverImageURL: URL? {
        resolvedImageURLs.first
    }

    var isOpen: Bool { effectiveStatus == "OPEN" }

    var startDate: Date {
        APIDateFormatter.date(from: startsAt)
    }

    var endDate: Date? {
        endsAt.map(APIDateFormatter.date(from:))
    }

    var verifiedCoordinate: CLLocationCoordinate2D? {
        guard venue.locationVerified,
              let lat = venue.latitude, let lng = venue.longitude,
              lat.isFinite, lng.isFinite,
              (-90...90).contains(lat), (-180...180).contains(lng) else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lng)
    }

    var mapsURL: URL? {
        if let url = URL(string: venue.mapsUrl),
           url.scheme?.lowercased() == "https",
           let host = url.host?.lowercased(),
           ["www.google.com", "google.com", "maps.google.com", "maps.app.goo.gl"].contains(host) {
            return url
        }
        let query = [venue.name, venue.address, venue.district, venue.areaLabel]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
            .joined(separator: ", ")
        guard !query.isEmpty else { return nil }
        var components = URLComponents(string: "https://www.google.com/maps/search/")
        components?.queryItems = [
            URLQueryItem(name: "api", value: "1"),
            URLQueryItem(name: "query", value: query),
        ]
        return components?.url
    }

    var safeSourceURL: URL? {
        Self.safeHttpsURL(
            sourceUrl,
            allowedHosts: ["facebook.com", "www.facebook.com", "m.facebook.com", "mbasic.facebook.com"]
        )
    }

    var cleanedPhone: String? {
        guard let hostPhone else { return nil }
        let digits = hostPhone.replacingOccurrences(of: "[\\s().-]", with: "", options: .regularExpression)
        guard digits.range(of: "^\\+?\\d{8,15}$", options: .regularExpression) != nil else { return nil }
        return digits
    }

    var telURL: URL? {
        cleanedPhone.flatMap { URL(string: "tel:\($0)") }
    }

    var zaloURL: URL? {
        cleanedPhone.flatMap { digits in
            let bare = digits.hasPrefix("+") ? String(digits.dropFirst()) : digits
            return URL(string: "https://zalo.me/\(bare)")
        }
    }

    var dateLabel: String {
        let formatter = DateFormatter()
        formatter.locale = .appLanguage
        formatter.timeZone = TimeZone(identifier: timeZone) ?? .current
        formatter.setLocalizedDateFormatFromTemplate("EEEdMMM")
        return formatter.string(from: startDate)
    }

    var timeLabel: String {
        let formatter = DateFormatter()
        formatter.locale = .appLanguage
        formatter.timeZone = TimeZone(identifier: timeZone) ?? .current
        formatter.dateFormat = "HH:mm"
        let start = formatter.string(from: startDate)
        guard let endDate else {
            return String(format: NSLocalizedString("From %@", comment: "community start time only"), start)
        }
        return "\(start) – \(formatter.string(from: endDate))"
    }

    var feeLabel: String {
        CurrencyFormatter.vnd(feeVnd)
    }

    var skillLabel: String {
        SkillLevel.formatRange(skillLevels)
    }

    var statusDisplay: (text: String, color: Color) {
        switch effectiveStatus {
        case "OPEN":
            return (NSLocalizedString("Contact to confirm", comment: ""), VoiColor.court)
        case "FULL":
            return (NSLocalizedString("Full", comment: ""), VoiColor.accent)
        case "CANCELLED":
            return (NSLocalizedString("Cancelled", comment: ""), .red)
        case "EXPIRED":
            return (NSLocalizedString("Started", comment: ""), VoiColor.muted)
        default:
            return (NSLocalizedString("Unavailable", comment: ""), VoiColor.muted)
        }
    }

    var verifiedRelativeTime: String {
        let date = APIDateFormatter.date(from: lastVerifiedAt)
        let formatter = RelativeDateTimeFormatter()
        formatter.locale = .appLanguage
        formatter.unitsStyle = .short
        return formatter.localizedString(for: date, relativeTo: Date())
    }

    private static func safeHttpsURL(_ raw: String, allowedHosts: [String]) -> URL? {
        guard let url = URL(string: raw),
              url.scheme?.lowercased() == "https",
              url.user == nil, url.password == nil, url.port == nil,
              let host = url.host?.lowercased(),
              allowedHosts.contains(host) else { return nil }
        return url
    }
}

// MARK: - ViewModel

@MainActor
final class CommunityFeedViewModel: ObservableObject {
    @Published var listings: [CommunityListingDTO] = []
    @Published var nextCursor: String?
    @Published var areas: [CommunityAreaDTO] = []
    @Published var isLoading = false
    @Published var isLoadingMore = false
    @Published var errorMessage: String?

    @Published var selectedAreaCode: String = ""
    @Published var useDateFilter = false
    @Published var selectedDate: Date = Date()
    @Published var searchText: String = ""

    private var hasBootstrapped = false

    var hasActiveFilters: Bool {
        !selectedAreaCode.isEmpty
            || useDateFilter
            || !searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var displayedListings: [CommunityListingDTO] {
        let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !query.isEmpty else { return listings }
        return listings.filter { item in
            item.displayHeadline.lowercased().contains(query)
                || item.title.lowercased().contains(query)
                || (item.displayArea?.lowercased().contains(query) ?? false)
                || (item.displayAddress?.lowercased().contains(query) ?? false)
                || (item.organizerName?.lowercased().contains(query) ?? false)
                || item.source.name.lowercased().contains(query)
        }
    }

    var activeFilterSummaryChips: [String] {
        var chips: [String] = []
        if !selectedAreaCode.isEmpty {
            let label = areas.first(where: { $0.code == selectedAreaCode })?.label ?? selectedAreaCode
            chips.append(label)
        }
        if useDateFilter {
            let fmt = DateFormatter()
            fmt.locale = .appLanguage
            fmt.setLocalizedDateFormatFromTemplate("EEEdMMM")
            chips.append(fmt.string(from: selectedDate))
        }
        return chips
    }

    func bootstrap(api: APIClient) async {
        guard !hasBootstrapped else { return }
        hasBootstrapped = true
        async let areasTask: Void = loadMetadata(api: api)
        async let feedTask: Void = reload(api: api)
        _ = await (areasTask, feedTask)
    }

    func loadMetadata(api: APIClient) async {
        if let fetchedAreas = try? await api.communityAreas().areas {
            areas = fetchedAreas
        }
    }

    func reload(api: APIClient, skill: SkillLevel? = nil) async {
        isLoading = true
        errorMessage = nil
        defer { isLoading = false }
        do {
            let response = try await api.communityListings(
                areaCode: selectedAreaCode.isEmpty ? nil : selectedAreaCode,
                date: dateQueryString,
                skill: skill,
                cursor: nil,
                limit: 20
            )
            listings = response.listings
            nextCursor = response.nextCursor
        } catch {
            errorMessage = NSLocalizedString("Could not load community sessions. Please try again.", comment: "")
        }
    }

    func loadMore(api: APIClient, skill: SkillLevel? = nil) async {
        guard let cursor = nextCursor, !isLoadingMore else { return }
        isLoadingMore = true
        defer { isLoadingMore = false }
        do {
            let response = try await api.communityListings(
                areaCode: selectedAreaCode.isEmpty ? nil : selectedAreaCode,
                date: dateQueryString,
                skill: skill,
                cursor: cursor,
                limit: 20
            )
            let existingIds = Set(listings.map(\.id))
            listings.append(contentsOf: response.listings.filter { !existingIds.contains($0.id) })
            nextCursor = response.nextCursor
        } catch {
            errorMessage = NSLocalizedString("Could not load more sessions.", comment: "")
        }
    }

    func clearFilters(api: APIClient) async {
        selectedAreaCode = ""
        useDateFilter = false
        searchText = ""
        await reload(api: api)
    }

    private var dateQueryString: String? {
        guard useDateFilter else { return nil }
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: selectedDate)
    }
}

// MARK: - Listing Card

struct CommunityListingCard: View {
    let listing: CommunityListingDTO

    var body: some View {
        let photos = listing.resolvedImageURLs
        let status = listing.statusDisplay

        VStack(alignment: .leading, spacing: 0) {
            ZStack {
                SessionCoverImage(url: photos.first, fallbackSeed: listing.venue.id)
                    .frame(maxWidth: .infinity)
                    .frame(height: 164)
                    .clipped()

                LinearGradient(
                    colors: [
                        Color.black.opacity(0.42),
                        Color.clear,
                        Color.black.opacity(0.18),
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )

                VStack {
                    HStack(spacing: VoiSpacing.sm) {
                        Label(listing.source.name, systemImage: "globe")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(.black.opacity(0.45), in: Capsule())

                        Spacer(minLength: 6)

                        Text(status.text)
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(status.color.opacity(0.92), in: Capsule())
                    }
                    Spacer()
                    if photos.count > 1 {
                        HStack {
                            Spacer()
                            Label("\(photos.count)", systemImage: "photo.on.rectangle.angled")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(.black.opacity(0.5), in: Capsule())
                        }
                    }
                }
                .padding(12)
            }
            .frame(height: 164)

            VStack(alignment: .leading, spacing: VoiSpacing.md) {
                VStack(alignment: .leading, spacing: VoiSpacing.xs) {
                    Text(listing.displayHeadline)
                        .font(.title3.bold())
                        .foregroundStyle(VoiColor.ink)
                        .multilineTextAlignment(.leading)

                    if let organizer = listing.organizerName, !organizer.isEmpty {
                        Text(String(format: NSLocalizedString("Host: %@", comment: "community organizer"), organizer))
                            .font(.subheadline)
                            .foregroundStyle(VoiColor.muted)
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 6) {
                        CapsuleLabel(listing.timeLabel, systemImage: "clock")
                        CapsuleLabel(listing.dateLabel, systemImage: "calendar")
                    }
                    CapsuleLabel(listing.skillLabel, systemImage: "figure.badminton")
                }

                if let location = listing.displayLocation {
                    HStack(alignment: .top, spacing: VoiSpacing.xs) {
                        Image(systemName: "mappin.and.ellipse")
                            .font(.subheadline)
                            .foregroundStyle(VoiColor.muted)
                        Text(location)
                            .font(.subheadline)
                            .foregroundStyle(VoiColor.muted)
                            .lineLimit(2)
                    }
                    .accessibilityLabel(location)
                }

                Divider()

                HStack {
                    Text(listing.feeLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(VoiColor.ink)

                    Spacer()

                    if let count = listing.requestedPlayers {
                        Label(
                            String(format: NSLocalizedString("Looking for %lld", comment: "community slots"), count),
                            systemImage: "person.2"
                        )
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(VoiColor.court)
                    }
                }

                if listing.stale {
                    Label("Not recently verified", systemImage: "clock.badge.exclamationmark")
                        .font(.caption)
                        .foregroundStyle(VoiColor.accent)
                }
            }
            .padding(VoiSpacing.lg)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(VoiColor.surface, in: RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
        .clipShape(RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
        .shadow(color: .black.opacity(0.06), radius: 12, x: 0, y: 3)
        .contentShape(RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
    }
}

// MARK: - Detail screen

struct CommunityListingDetailView: View {
    let initialListing: CommunityListingDTO
    @EnvironmentObject private var environment: AppEnvironment
    @Environment(\.openURL) private var openURL
    @State private var listing: CommunityListingDTO
    @State private var showingReport = false

    init(initialListing: CommunityListingDTO) {
        self.initialListing = initialListing
        _listing = State(initialValue: initialListing)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: VoiSpacing.lg) {
                coverBanner
                headerCard
                if listing.stale {
                    staleBanner
                }
                scheduleAndVenueCard
                if let desc = listing.description, !desc.isEmpty {
                    descriptionCard(desc)
                }
                contactCard
                provenanceCard
            }
            .padding(VoiSpacing.lg)
        }
        .background(VoiColor.background)
        .navigationTitle(listing.displayHeadline)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .task {
            await environment.apiClient.trackCommunityEvent(id: listing.id, type: "VIEW")
            if let fresh = try? await environment.apiClient.communityListingDetail(id: listing.id).listing {
                listing = fresh
            }
        }
        .sheet(isPresented: $showingReport) {
            CommunityReportSheet(listingId: listing.id)
        }
    }

    @ViewBuilder
    private var coverBanner: some View {
        let photos = listing.resolvedImageURLs
        if photos.count > 1 {
            TabView {
                ForEach(photos, id: \.absoluteString) { url in
                    SessionCoverImage(url: url, fallbackSeed: listing.venue.id)
                        .frame(maxWidth: .infinity)
                        .frame(height: 220)
                        .clipped()
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .automatic))
            .frame(height: 220)
            .clipShape(RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
        } else {
            SessionCoverImage(url: photos.first, fallbackSeed: listing.venue.id)
                .frame(maxWidth: .infinity)
                .frame(height: 210)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
        }
    }

    private var headerCard: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.md) {
            HStack {
                Label(listing.source.name, systemImage: "globe")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(VoiColor.muted)
                Spacer()
                let status = listing.statusDisplay
                Text(status.text)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(status.color)
                    .padding(.horizontal, VoiSpacing.sm)
                    .padding(.vertical, 4)
                    .background(status.color.opacity(0.14), in: Capsule())
            }

            Text(listing.title.isEmpty ? listing.displayHeadline : listing.title)
                .font(.title2.bold())
                .foregroundStyle(VoiColor.ink)

            HStack(spacing: VoiSpacing.sm) {
                CapsuleLabel(listing.skillLabel, systemImage: "figure.badminton")
                if let count = listing.requestedPlayers {
                    CapsuleLabel(
                        String(format: NSLocalizedString("Looking for %lld", comment: ""), count),
                        systemImage: "person.2"
                    )
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private var staleBanner: some View {
        Label("Information has not been verified recently. Confirm with the host before heading out.", systemImage: "clock.badge.exclamationmark")
            .font(.footnote.weight(.medium))
            .foregroundStyle(VoiColor.accent)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(VoiSpacing.md)
            .background(VoiColor.accent.opacity(0.12), in: RoundedRectangle(cornerRadius: VoiRadius.control, style: .continuous))
    }

    private var scheduleAndVenueCard: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.md) {
            detailRow(icon: "calendar", title: "Time", value: "\(listing.dateLabel) · \(listing.timeLabel)")
            Divider()
            detailRow(icon: "banknote", title: "Fee", value: listing.feeLabel)
            Divider()
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Label("Venue", systemImage: "mappin.and.ellipse")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(VoiColor.muted)
                    Text(listing.displayHeadline)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(VoiColor.ink)
                    if let location = listing.displayLocation {
                        Text(location)
                            .font(.footnote)
                            .foregroundStyle(VoiColor.muted)
                    }
                }
                Spacer()
                if let mapsURL = listing.mapsURL {
                    Link(
                        listing.verifiedCoordinate != nil ? "Directions" : "Find venue",
                        destination: mapsURL
                    )
                    .font(.subheadline.weight(.medium))
                }
            }

            if let coordinate = listing.verifiedCoordinate {
                Map(initialPosition: .region(MKCoordinateRegion(center: coordinate, latitudinalMeters: 700, longitudinalMeters: 700))) {
                    Marker(listing.displayHeadline, coordinate: coordinate)
                        .tint(VoiColor.court)
                }
                .frame(height: 140)
                .clipShape(RoundedRectangle(cornerRadius: VoiRadius.control, style: .continuous))
                .allowsHitTesting(false)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private func detailRow(icon: String, title: LocalizedStringKey, value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Label(title, systemImage: icon)
                .font(.caption.weight(.medium))
                .foregroundStyle(VoiColor.muted)
            Text(value)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(VoiColor.ink)
        }
    }

    private func descriptionCard(_ text: String) -> some View {
        VStack(alignment: .leading, spacing: VoiSpacing.sm) {
            Text("Post details")
                .font(.headline)
                .foregroundStyle(VoiColor.ink)
            Text(text)
                .font(.subheadline)
                .foregroundStyle(VoiColor.ink)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private var contactCard: some View {
        let hasPhone = listing.telURL != nil || listing.zaloURL != nil
        return VStack(alignment: .leading, spacing: VoiSpacing.md) {
            Text("Contact host")
                .font(.headline)
                .foregroundStyle(VoiColor.ink)

            Text(listing.organizerName ?? NSLocalizedString("Post organizer", comment: ""))
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(VoiColor.ink)

            Text("Reach out directly to confirm available spots.")
                .font(.footnote)
                .foregroundStyle(VoiColor.muted)

            if let zaloURL = listing.zaloURL {
                Button {
                    Task {
                        await environment.apiClient.trackCommunityEvent(
                            id: listing.id,
                            type: "CONTACT",
                            contactType: "ZALO"
                        )
                    }
                    openURL(zaloURL)
                } label: {
                    Label("Message on Zalo", systemImage: "message.fill")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                }
                .voiActionButton(prominent: listing.isOpen)
            }

            if let telURL = listing.telURL, let phone = listing.cleanedPhone {
                Button {
                    Task {
                        await environment.apiClient.trackCommunityEvent(
                            id: listing.id,
                            type: "CONTACT",
                            contactType: "PHONE"
                        )
                    }
                    openURL(telURL)
                } label: {
                    Label(
                        String(format: NSLocalizedString("Call %@", comment: ""), phone),
                        systemImage: "phone.fill"
                    )
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                }
                .voiActionButton(prominent: listing.isOpen && listing.zaloURL == nil)
            }

            if let sourceURL = listing.safeSourceURL {
                Button {
                    Task {
                        await environment.apiClient.trackCommunityEvent(
                            id: listing.id,
                            type: "CONTACT",
                            contactType: "SOURCE"
                        )
                    }
                    openURL(sourceURL)
                } label: {
                    Label("Open original post", systemImage: "safari")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                }
                .voiActionButton(prominent: listing.isOpen && !hasPhone)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private var provenanceCard: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.sm) {
            Text("Source")
                .font(.headline)
                .foregroundStyle(VoiColor.ink)
            Text(listing.source.name)
                .font(.subheadline)
                .foregroundStyle(VoiColor.muted)
            Button("Report wrong info or request removal", role: .destructive) {
                showingReport = true
            }
            .font(.subheadline.weight(.medium))
            .padding(.top, VoiSpacing.xs)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }
}

// MARK: - Report Sheet

private struct CommunityReportSheet: View {
    let listingId: String
    @EnvironmentObject private var environment: AppEnvironment
    @Environment(\.dismiss) private var dismiss

    @State private var reportType = "WRONG_INFO"
    @State private var note = ""
    @State private var reporterContact = ""
    @State private var isSubmitting = false
    @State private var didSubmit = false
    @State private var errorMessage: String?

    private let reasons: [(code: String, label: LocalizedStringKey)] = [
        ("WRONG_INFO", "Wrong information"),
        ("FULL", "Already full"),
        ("CANCELLED", "Session cancelled"),
        ("REMOVAL_REQUEST", "Request removal"),
    ]

    var body: some View {
        NavigationStack {
            Form {
                Section("Reason") {
                    Picker("Reason", selection: $reportType) {
                        ForEach(reasons, id: \.code) { reason in
                            Text(reason.label).tag(reason.code)
                        }
                    }
                    .pickerStyle(.inline)
                    .labelsHidden()
                }

                Section("Note (optional)") {
                    TextField("Share details…", text: $note, axis: .vertical)
                        .lineLimit(3...5)
                }

                Section {
                    TextField("Phone or email (optional)", text: $reporterContact)
                } header: {
                    Text("Your contact (optional)")
                } footer: {
                    Text("Used only to follow up on your report and never shown publicly.")
                }

                if let errorMessage {
                    Section {
                        Text(errorMessage)
                            .foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("Report listing")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Submit") {
                        Task { await submit() }
                    }
                    .disabled(isSubmitting)
                }
            }
            .alert("Report received", isPresented: $didSubmit) {
                Button("OK") { dismiss() }
            } message: {
                Text("Thanks! Voi will review this listing.")
            }
        }
    }

    private func submit() async {
        isSubmitting = true
        errorMessage = nil
        defer { isSubmitting = false }
        do {
            _ = try await environment.apiClient.reportCommunityListing(
                id: listingId,
                request: CommunityReportRequest(
                    type: reportType,
                    note: note,
                    reporterContact: reporterContact
                )
            )
            didSubmit = true
        } catch {
            if let apiError = error as? APIErrorResponse {
                errorMessage = apiError.error.message
            } else {
                errorMessage = NSLocalizedString("Could not send report. Please try again.", comment: "")
            }
        }
    }
}
