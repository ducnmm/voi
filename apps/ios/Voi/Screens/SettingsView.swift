import SwiftUI

struct SettingsView: View {
    let onSignOut: () -> Void
    @EnvironmentObject private var languageManager: LanguageManager
    @EnvironmentObject private var themeManager: ThemeManager
    @EnvironmentObject private var environment: AppEnvironment
    @EnvironmentObject private var store: DemoStore

    private var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
    }

    @State private var remindersEnabled = true
    @State private var statusChangesEnabled = true
    @State private var waitlistEnabled = true
    @State private var isLoadingPrefs = false
    @State private var suppressSave = true
    @State private var prefsError: String?
    @State private var confirmDelete = false
    @State private var deleteError: String?

    var body: some View {
        Form {
            Section {
                Toggle("Reminders", isOn: $remindersEnabled)
                    .onChange(of: remindersEnabled) { _, _ in Task { await savePrefsIfReady() } }
                    .accessibilityIdentifier(A11y.Settings.reminders)
                Toggle("Status changes", isOn: $statusChangesEnabled)
                    .onChange(of: statusChangesEnabled) { _, _ in Task { await savePrefsIfReady() } }
                    .accessibilityIdentifier(A11y.Settings.statusChanges)
                Toggle("Waitlist updates", isOn: $waitlistEnabled)
                    .onChange(of: waitlistEnabled) { _, _ in Task { await savePrefsIfReady() } }
                    .accessibilityIdentifier(A11y.Settings.waitlist)
            } header: {
                Text("Notifications")
            } footer: {
                if isLoadingPrefs {
                    Text("Loading preferences…")
                } else if let prefsError {
                    Text(prefsError)
                        .foregroundStyle(.red)
                } else {
                    Text("Synced with your account when online.")
                }
            }

            Section("Appearance") {
                Picker("Appearance", selection: $themeManager.theme) {
                    ForEach(AppTheme.allCases) { theme in
                        Text(theme.labelKey).tag(theme)
                    }
                }
            }

            Section("Language") {
                Picker("Language", selection: $languageManager.language) {
                    ForEach(AppLanguage.allCases) { language in
                        Text(language.nativeName).tag(language)
                    }
                }
            }

            if !store.blockedUserIds.isEmpty {
                Section("Safety") {
                    NavigationLink {
                        BlockedUsersView()
                    } label: {
                        HStack {
                            Text("Blocked users")
                            Spacer()
                            Text("\(store.blockedUserIds.count)")
                                .foregroundStyle(VoiColor.muted)
                        }
                    }
                }
            }

            Section("About") {
                NavigationLink("Privacy Policy") {
                    LegalDocumentView(document: .privacy)
                }
                NavigationLink("Terms of Use") {
                    LegalDocumentView(document: .terms)
                }
                HStack {
                    Text("Version")
                    Spacer()
                    Text(appVersion).foregroundStyle(VoiColor.muted)
                }
            }

            Section {
                Button("Sign out", role: .destructive) { onSignOut() }
                    .accessibilityIdentifier(A11y.Settings.signOut)
                Button("Delete account", role: .destructive) { confirmDelete = true }
                    .accessibilityIdentifier(A11y.Settings.deleteAccount)
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .task { await loadPrefs() }
        .alert("Delete account?", isPresented: $confirmDelete) {
            Button("Delete", role: .destructive) {
                Task { await deleteAccount() }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This permanently deletes your profile, RSVPs, and messages. If you host a group or session with other people, remove them or cancel those sessions first.")
        }
        .alert("Could not delete account", isPresented: Binding(
            get: { deleteError != nil },
            set: { if !$0 { deleteError = nil } }
        )) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(deleteError ?? "")
        }
    }

    private func deleteAccount() async {
        guard let token = environment.authSession.token else { return }
        do {
            _ = try await environment.apiClient.deleteAccount(token: token)
            onSignOut()
        } catch {
            deleteError = (error as? APIErrorResponse)?.error.message ?? "Please try again."
        }
    }

    private func loadPrefs() async {
        guard let token = environment.authSession.token else {
            suppressSave = false
            return
        }
        isLoadingPrefs = true
        suppressSave = true
        defer {
            isLoadingPrefs = false
            suppressSave = false
        }
        do {
            let response = try await environment.apiClient.fetchNotificationPreferences(token: token)
            remindersEnabled = response.preference.remindersEnabled
            statusChangesEnabled = response.preference.statusChangesEnabled
            waitlistEnabled = response.preference.waitlistEnabled
            prefsError = nil
        } catch {
            prefsError = "Could not load notification preferences."
        }
    }

    private func savePrefsIfReady() async {
        guard !suppressSave, !isLoadingPrefs else { return }
        guard let token = environment.authSession.token else { return }
        do {
            _ = try await environment.apiClient.updateNotificationPreferences(
                token: token,
                request: UpdateNotificationPreferenceRequest(
                    remindersEnabled: remindersEnabled,
                    statusChangesEnabled: statusChangesEnabled,
                    waitlistEnabled: waitlistEnabled,
                    reminderLeadMinutes: nil
                )
            )
            prefsError = nil
        } catch {
            prefsError = "Could not save notification preferences."
        }
    }
}

private struct BlockedUsersView: View {
    @EnvironmentObject private var store: DemoStore

    private var blockedIds: [String] {
        store.blockedUserIds.sorted()
    }

    var body: some View {
        List {
            if blockedIds.isEmpty {
                ContentUnavailableView("No blocked users", systemImage: "hand.raised.slash")
            } else {
                ForEach(blockedIds, id: \.self) { userId in
                    HStack {
                        Text(store.person(id: userId)?.name ?? userId)
                        Spacer()
                        Button("Unblock") {
                            store.unblockUser(userId)
                        }
                        .voiCompactButton(prominent: false)
                    }
                }
            }
        }
        .navigationTitle("Blocked users")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
    }
}
