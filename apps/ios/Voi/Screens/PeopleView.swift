import SwiftUI

/// Identifies which People list a Sessions-screen edge swipe should present.
enum PeopleSheet: Identifiable, Hashable {
    case hosts
    case players

    var id: Int { self == .hosts ? 0 : 1 }
}

// MARK: - People list

/// The list of hosts or players. Hosted inside `PeopleScreen`, which handles the
/// slide-in/out; the close button mirrors the entry direction.
struct PeopleListView: View {
    enum Kind { case hosts, players }

    let kind: Kind
    let people: [PersonProfile]
    var backSymbol = "chevron.left"
    var onClose: () -> Void = {}
    @EnvironmentObject private var environment: AppEnvironment

    private var orderedPeople: [PersonProfile] {
        let me = environment.authSession.currentPlayer.id
        return people.sorted { a, b in
            if a.id == me { return true }
            if b.id == me { return false }
            return a.name.localizedCaseInsensitiveCompare(b.name) == .orderedAscending
        }
    }

    var body: some View {
        ScrollView {
            LazyVStack(spacing: VoiSpacing.md) {
                if orderedPeople.isEmpty {
                    Text(kind == .hosts
                         ? "No hosts in your groups yet."
                         : "No players in your groups yet.")
                        .font(.subheadline)
                        .foregroundStyle(VoiColor.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .voiCard()
                } else {
                    ForEach(orderedPeople) { person in
                        NavigationLink {
                            PersonDetailView(person: person)
                        } label: {
                            PersonRow(person: person)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier(A11y.People.row(person.name))
                        .accessibilityLabel(person.name)
                    }
                }
            }
            .padding(VoiSpacing.lg)
        }
        .background(VoiColor.background)
        .scrollIndicators(.hidden)
        .navigationTitle(kind == .hosts ? "Hosts" : "Players")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.visible, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                Button(action: onClose) {
                    Image(systemName: backSymbol)
                }
                .accessibilityLabel("Close")
                .accessibilityIdentifier(A11y.People.close)
            }
        }
    }
}

/// Presents a People list as a screen that slides in from `originEdge` and is
/// dismissed by dragging back toward that same edge — so Hosts (opened from the
/// left) goes back to the left, and Players (from the right) goes back right.
struct PeopleScreen: View {
    let kind: PeopleListView.Kind
    let people: [PersonProfile]
    let originEdge: HorizontalEdge
    let onClose: () -> Void

    @State private var offsetX: CGFloat?

    var body: some View {
        GeometryReader { geo in
            let width = geo.size.width
            NavigationStack {
                PeopleListView(
                    kind: kind,
                    people: people,
                    backSymbol: originEdge == .leading ? "chevron.left" : "chevron.right",
                    onClose: { close(width) }
                )
                .simultaneousGesture(dragGesture(width))
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .background(VoiColor.background)
            .offset(x: offsetX ?? offscreen(width))
            .onAppear {
                withAnimation(.snappy(duration: 0.28)) { offsetX = 0 }
            }
        }
        .ignoresSafeArea()
    }

    private func offscreen(_ width: CGFloat) -> CGFloat {
        originEdge == .leading ? -width : width
    }

    private func close(_ width: CGFloat) {
        withAnimation(.snappy(duration: 0.28)) {
            offsetX = offscreen(width)
        } completion: {
            onClose()
        }
    }

    private func dragGesture(_ width: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 12)
            .onChanged { value in
                guard abs(value.translation.width) > abs(value.translation.height) else { return }
                let translation = value.translation.width
                // Only allow dragging back toward the edge it came in from.
                offsetX = originEdge == .leading ? min(translation, 0) : max(translation, 0)
            }
            .onEnded { _ in
                if abs(offsetX ?? 0) > width * 0.3 {
                    close(width)
                } else {
                    withAnimation(.snappy(duration: 0.2)) { offsetX = 0 }
                }
            }
    }
}

private struct PersonRow: View {
    let person: PersonProfile
    @EnvironmentObject private var environment: AppEnvironment

    private var isMe: Bool {
        person.id == environment.authSession.currentPlayer.id
    }

    var body: some View {
        HStack(spacing: VoiSpacing.md) {
            AvatarView(url: person.player.displayAvatarUrl, initials: person.initials, size: 48)

            VStack(alignment: .leading, spacing: VoiSpacing.xs) {
                HStack(spacing: VoiSpacing.sm) {
                    Text(person.name)
                        .font(.headline)
                        .foregroundStyle(VoiColor.ink)
                    if isMe {
                        Text("You")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(VoiColor.court)
                            .padding(.horizontal, VoiSpacing.sm)
                            .padding(.vertical, 2)
                            .background(VoiColor.court.opacity(0.14), in: Capsule())
                    }
                }
                Text(activityText)
                    .font(.subheadline)
                    .foregroundStyle(VoiColor.muted)
            }

            Spacer()

            RatingBadge(rating: person.averageRating, reviewCount: person.reviewCount)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
        .contentShape(RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous))
    }

    private var activityText: String {
        if person.isHost && person.joinedCount > 0 {
            return String(
                format: NSLocalizedString("%lld hosted · %lld joined", comment: "host who also plays"),
                person.hostedCount,
                person.joinedCount
            )
        }
        let key = person.isHost ? "%lld sessions hosted" : "%lld events joined"
        return String(format: NSLocalizedString(key, comment: "people activity count"), person.activityCount)
    }
}

// MARK: - Person detail

/// A host or player profile: headline stats and the reviews left for them.
struct PersonDetailView: View {
    let person: PersonProfile
    @EnvironmentObject private var store: DemoStore
    @EnvironmentObject private var environment: AppEnvironment
    @State private var reviewsList: [Review] = []
    @State private var confirmBlock = false
    @State private var showingReportUser = false
    @State private var reportingReview: Review?
    @State private var reportSubmitted = false

    /// Live profile from the store so a freshly written review shows at once.
    private var current: PersonProfile {
        store.person(id: person.id) ?? person
    }

    private var isOtherUser: Bool {
        current.player.id != environment.authSession.currentPlayer.id
    }

    private var isBlocked: Bool {
        store.isBlocked(current.player.id)
    }

    private var visibleReviews: [Review] {
        reviewsList.filter { !store.isBlocked($0.author.id) && !store.isReviewReported($0.id) }
    }

    private func toggleFollow() async {
        await store.toggleFollow(
            current.player.id,
            api: environment.apiClient,
            token: environment.authSession.token
        )
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: VoiSpacing.lg) {
                header
                if isBlocked {
                    blockedBanner
                } else {
                    reviews
                }
            }
            .padding(VoiSpacing.lg)
        }
        .background(VoiColor.background)
        .navigationTitle(current.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.visible, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .toolbar {
            if isOtherUser {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button(role: .destructive) {
                            showingReportUser = true
                        } label: {
                            Label("Report user", systemImage: "flag")
                        }
                        if isBlocked {
                            Button {
                                store.unblockUser(current.player.id)
                            } label: {
                                Label("Unblock user", systemImage: "hand.raised.slash")
                            }
                        } else {
                            Button(role: .destructive) {
                                confirmBlock = true
                            } label: {
                                Label("Block user", systemImage: "hand.raised")
                            }
                        }
                    } label: {
                        Image(systemName: "ellipsis.circle")
                    }
                    .accessibilityLabel("More")
                }
            }
        }
        .confirmationDialog("Report user", isPresented: $showingReportUser, titleVisibility: .visible) {
            Button("Spam or fake profile", role: .destructive) { reportSubmitted = true }
            Button("Harassment or abuse", role: .destructive) { reportSubmitted = true }
            Button("Inappropriate content", role: .destructive) { reportSubmitted = true }
            Button("Cancel", role: .cancel) {}
        }
        .confirmationDialog(
            "Report review",
            isPresented: Binding(
                get: { reportingReview != nil },
                set: { if !$0 { reportingReview = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Spam or fake review", role: .destructive) { submitReviewReport() }
            Button("Harassment or abuse", role: .destructive) { submitReviewReport() }
            Button("Inappropriate content", role: .destructive) { submitReviewReport() }
            Button("Cancel", role: .cancel) { reportingReview = nil }
        }
        .alert("Block user?", isPresented: $confirmBlock) {
            Button("Block", role: .destructive) {
                store.blockUser(current.player.id)
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("You will no longer see messages or reviews from this user. You can unblock them anytime in Settings.")
        }
        .alert("Report submitted", isPresented: $reportSubmitted) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("Thanks for helping keep the community safe. This content has been hidden.")
        }
        .task { await loadReviews() }
    }

    private func submitReviewReport() {
        if let review = reportingReview {
            store.reportReview(review.id)
            reportSubmitted = true
        }
        reportingReview = nil
    }

    private var blockedBanner: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.md) {
            Label("User blocked", systemImage: "hand.raised.fill")
                .font(.headline)
                .foregroundStyle(VoiColor.ink)
            Text("Messages and reviews from this user are hidden.")
                .font(.subheadline)
                .foregroundStyle(VoiColor.muted)
            Button("Unblock user") {
                store.unblockUser(current.player.id)
            }
            .voiTintedButton(size: .regular)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private func loadReviews() async {
        guard let token = environment.authSession.token else { return }
        do {
            reviewsList = try await environment.apiClient
                .fetchUserReviews(token: token, userId: current.player.id)
                .reviews
                .map(Review.init(dto:))
        } catch {
            // keep what's on screen if it can't load
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.lg) {
            HStack(spacing: VoiSpacing.md) {
                AvatarView(url: current.player.displayAvatarUrl, initials: current.initials, size: 64)
                VStack(alignment: .leading, spacing: VoiSpacing.xs) {
                    Text(current.name)
                        .font(.title3.bold())
                        .foregroundStyle(VoiColor.ink)
                    Text(current.roleLabel)
                        .font(.subheadline)
                        .foregroundStyle(VoiColor.muted)
                }
                Spacer()
                if current.player.id != environment.authSession.currentPlayer.id {
                    Button { Task { await toggleFollow() } } label: {
                        Text(store.isFollowing(current.player.id) ? "Following" : "Follow")
                            .font(.subheadline.weight(.semibold))
                    }
                    .voiCompactButton(prominent: store.isFollowing(current.player.id))
                    .accessibilityIdentifier(A11y.People.follow)
                }
            }

            HStack {
                stat(value: "\(current.hostedCount)", label: "Hosted")
                Divider().frame(height: 32)
                stat(value: "\(current.joinedCount)", label: "Joined")
                Divider().frame(height: 32)
                stat(value: current.reviewCount == 0 ? "—" : String(format: "%.1f", current.averageRating), label: "Rating")
                Divider().frame(height: 32)
                stat(value: "\(current.reviewCount)", label: "Reviews")
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }

    private func stat(value: String, label: LocalizedStringKey) -> some View {
        VStack(spacing: VoiSpacing.xs) {
            Text(value)
                .font(.title3.bold())
                .foregroundStyle(VoiColor.ink)
            Text(label)
                .font(.caption)
                .foregroundStyle(VoiColor.muted)
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private var reviews: some View {
        Text("Reviews")
            .font(.headline)
            .foregroundStyle(VoiColor.ink)
            .frame(maxWidth: .infinity, alignment: .leading)

        if visibleReviews.isEmpty {
            Text("No reviews yet")
                .font(.subheadline)
                .foregroundStyle(VoiColor.muted)
                .frame(maxWidth: .infinity, alignment: .leading)
                .voiCard()
        } else {
            ForEach(visibleReviews) { review in
                ReviewCard(review: review)
                    .contextMenu {
                        if review.author.id != environment.authSession.currentPlayer.id {
                            Button(role: .destructive) {
                                reportingReview = review
                            } label: {
                                Label("Report review", systemImage: "flag")
                            }
                            Button(role: .destructive) {
                                store.blockUser(review.author.id)
                            } label: {
                                Label("Block user", systemImage: "hand.raised")
                            }
                        }
                    }
            }
        }
    }
}

private struct ReviewCard: View {
    let review: Review

    var body: some View {
        VStack(alignment: .leading, spacing: VoiSpacing.sm) {
            HStack(spacing: VoiSpacing.sm) {
                AvatarView(url: review.author.displayAvatarUrl, initials: review.authorInitials, size: 32)
                Text(review.authorName)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(VoiColor.ink)
                Spacer()
                StarRow(rating: review.rating)
            }

            Text(review.comment)
                .font(.subheadline)
                .foregroundStyle(VoiColor.ink)

            Text(review.date, style: .date)
                .font(.caption)
                .foregroundStyle(VoiColor.muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .voiCard()
    }
}

// MARK: - Small components

private struct StarRow: View {
    let rating: Int

    var body: some View {
        HStack(spacing: 1) {
            ForEach(1...5, id: \.self) { index in
                Image(systemName: index <= rating ? "star.fill" : "star")
                    .font(.caption2)
                    .foregroundStyle(VoiColor.accent)
            }
        }
    }
}

private struct RatingBadge: View {
    let rating: Double
    let reviewCount: Int

    var body: some View {
        if reviewCount == 0 {
            Text("New")
                .font(.caption.weight(.semibold))
                .foregroundStyle(VoiColor.muted)
                .padding(.horizontal, VoiSpacing.sm)
                .padding(.vertical, VoiSpacing.xs)
                .background(VoiColor.fill, in: Capsule())
        } else {
            HStack(spacing: VoiSpacing.xs) {
                Image(systemName: "star.fill")
                    .font(.caption2)
                    .foregroundStyle(VoiColor.accent)
                Text(String(format: "%.1f", rating))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(VoiColor.ink)
                Text("(\(reviewCount))")
                    .font(.caption)
                    .foregroundStyle(VoiColor.muted)
            }
        }
    }
}
