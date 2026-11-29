import SwiftUI
import UIKit

struct RootView: View {
    @StateObject var homeViewModel: HomeViewModel
    let authSession: AuthSession
    let onSignOut: () -> Void
    @EnvironmentObject private var store: DemoStore
    @EnvironmentObject private var environment: AppEnvironment

    var body: some View {
        tabHost
            .tint(VoiColor.court)
            .sheet(isPresented: Binding(
                get: { environment.openCreateSession },
                set: { environment.openCreateSession = $0 }
            )) {
                CreateSessionView(groupName: homeViewModel.activeGroupName) { draft in
                    try await homeViewModel.createSession(draft)
                }
            }
            .task(id: environment.openCreateSession) {
                if environment.openCreateSession {
                    await homeViewModel.reload()
                }
            }
            .task {
                await refreshBadges()
            }
            .task {
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(30))
                    await refreshBadges()
                }
            }
    }

    @ViewBuilder
    private var tabHost: some View {
        if #available(iOS 26.0, *) {
            TabView {
                Tab("Sessions", systemImage: "figure.badminton") {
                    HomeView(viewModel: homeViewModel)
                }
                Tab("Messages", systemImage: "message") {
                    MessagesView()
                }
                .badge(store.unreadChatCount)
                Tab("Alerts", systemImage: "bell") {
                    NotificationsView()
                }
                .badge(store.unreadCount)
                Tab("Profile", systemImage: "person") {
                    ProfileView(
                        authSession: authSession,
                        sessionsViewModel: homeViewModel,
                        onSignOut: onSignOut
                    )
                }
            }
        } else if #available(iOS 18.0, *) {
            TabView {
                Tab {
                    HomeView(viewModel: homeViewModel)
                } label: {
                    Label { Text("Sessions") } icon: { Image(uiImage: TabIcon.sessions) }
                }
                Tab {
                    MessagesView()
                } label: {
                    Label { Text("Messages") } icon: { Image(uiImage: TabIcon.messages) }
                }
                .badge(store.unreadChatCount)
                Tab {
                    NotificationsView()
                } label: {
                    Label { Text("Alerts") } icon: { Image(uiImage: TabIcon.alerts) }
                }
                .badge(store.unreadCount)
                Tab {
                    ProfileView(
                        authSession: authSession,
                        sessionsViewModel: homeViewModel,
                        onSignOut: onSignOut
                    )
                } label: {
                    Label { Text("Profile") } icon: { Image(uiImage: TabIcon.profile) }
                }
            }
        } else {
            TabView {
                HomeView(viewModel: homeViewModel)
                    .tabItem {
                        Label { Text("Sessions") } icon: { Image(uiImage: TabIcon.sessions) }
                    }
                    .accessibilityIdentifier(A11y.Tab.sessions)

                MessagesView()
                    .tabItem {
                        Label { Text("Messages") } icon: { Image(uiImage: TabIcon.messages) }
                    }
                    .badge(store.unreadChatCount)
                    .accessibilityIdentifier(A11y.Tab.messages)

                NotificationsView()
                    .tabItem {
                        Label { Text("Alerts") } icon: { Image(uiImage: TabIcon.alerts) }
                    }
                    .badge(store.unreadCount)
                    .accessibilityIdentifier(A11y.Tab.alerts)

                ProfileView(
                    authSession: authSession,
                    sessionsViewModel: homeViewModel,
                    onSignOut: onSignOut
                )
                    .tabItem {
                        Label { Text("Profile") } icon: { Image(uiImage: TabIcon.profile) }
                    }
                    .accessibilityIdentifier(A11y.Tab.profile)
            }
        }
    }

    private func refreshBadges() async {
        await store.refreshBadges(
            api: environment.apiClient,
            token: environment.authSession.token
        )
    }
}

/// Renders pre-iOS 26 TabBar symbols into a vertically padded 32×38pt template
/// canvas so all four icons share uniform optical size and sit centered
/// vertically between the top hairline and the home indicator (paired with
/// `titlePositionAdjustment` & `badgePositionAdjustment` in `VoiApp`).
private enum TabIcon {
    static let sessions = render("figure.badminton", maxHeight: 23, weight: .semibold)
    static let messages = render("message.fill", maxHeight: 21, weight: .medium)
    static let alerts   = render("bell.fill", maxHeight: 22, weight: .medium)
    static let profile  = render("person.fill", maxHeight: 21, weight: .medium)

    private static func render(
        _ symbolName: String,
        maxHeight: CGFloat,
        weight: UIImage.SymbolWeight
    ) -> UIImage {
        // Extra transparent headroom above the glyph pushes the icon down into
        // the middle of the 83pt tab bar so top & bottom margins feel balanced.
        let canvas = CGSize(width: 32, height: 38)
        let config = UIImage.SymbolConfiguration(pointSize: 21, weight: weight)
        guard let symbol = UIImage(systemName: symbolName, withConfiguration: config) else {
            return UIImage(systemName: symbolName) ?? UIImage()
        }
        let maxWidth: CGFloat = 26
        let scale = min(maxWidth / max(symbol.size.width, 1), maxHeight / max(symbol.size.height, 1))
        let drawSize = CGSize(width: symbol.size.width * scale, height: symbol.size.height * scale)
        let bottomBaseline: CGFloat = canvas.height - 2
        let origin = CGPoint(
            x: (canvas.width - drawSize.width) / 2,
            y: bottomBaseline - drawSize.height
        )
        let format = UIGraphicsImageRendererFormat.default()
        format.opaque = false
        let rendered = UIGraphicsImageRenderer(size: canvas, format: format).image { _ in
            symbol.draw(in: CGRect(origin: origin, size: drawSize))
        }
        return rendered.withRenderingMode(.alwaysTemplate)
    }
}
