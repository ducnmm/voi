import SwiftUI

/// History over REST, live over WebSocket. Same UI for a session or a group.
struct ChatView: View {
    let room: ChatRoom
    @EnvironmentObject private var environment: AppEnvironment
    @EnvironmentObject private var store: DemoStore
    @StateObject private var viewModel = ChatViewModel()
    @State private var draft = ""
    @State private var sharePayload: InviteSharePayload?
    @State private var shareError: String?
    @State private var reportingMessage: ChatMessage?
    @State private var blockingAuthor: Player?
    @State private var reportSubmitted = false

    private var visibleMessages: [ChatMessage] {
        viewModel.messages.filter { message in
            !store.isBlocked(message.author.id) && !store.isMessageReported(message.id)
        }
    }

    private var isShowingShareError: Binding<Bool> {
        Binding(
            get: { shareError != nil },
            set: { if !$0 { shareError = nil } }
        )
    }

    private var isShowingReportDialog: Binding<Bool> {
        Binding(
            get: { reportingMessage != nil },
            set: { if !$0 { reportingMessage = nil } }
        )
    }

    private var isShowingBlockAlert: Binding<Bool> {
        Binding(
            get: { blockingAuthor != nil },
            set: { if !$0 { blockingAuthor = nil } }
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            messagesList
            inputBar
        }
        .background(VoiColor.background)
        .accessibilityIdentifier(A11y.Chat.screen)
        .navigationTitle(room.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar { chatToolbar }
        .sheet(item: $sharePayload) { payload in
            InviteShareView(title: payload.title, detail: payload.detail, url: payload.url)
        }
        .alert("Could not create invite", isPresented: isShowingShareError) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(shareError ?? "")
        }
        .confirmationDialog(
            "Report message",
            isPresented: isShowingReportDialog,
            titleVisibility: .visible
        ) {
            Button("Spam or scam", role: .destructive) { submitMessageReport() }
            Button("Harassment or abuse", role: .destructive) { submitMessageReport() }
            Button("Inappropriate content", role: .destructive) { submitMessageReport() }
            Button("Cancel", role: .cancel) { reportingMessage = nil }
        } message: {
            Text("This message will be hidden from your chat immediately.")
        }
        .alert("Block user?", isPresented: isShowingBlockAlert) {
            Button("Block", role: .destructive) {
                if let author = blockingAuthor {
                    store.blockUser(author.id)
                }
                blockingAuthor = nil
            }
            Button("Cancel", role: .cancel) { blockingAuthor = nil }
        } message: {
            Text("You will no longer see messages or reviews from this user. You can unblock them anytime in Settings.")
        }
        .alert("Report submitted", isPresented: $reportSubmitted) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("Thanks for helping keep the community safe. This content has been hidden.")
        }
        .task {
            viewModel.configure(
                api: environment.apiClient,
                authSession: environment.authSession,
                room: room
            )
            store.markChatRead(room.id)
            await viewModel.start()
            await store.refreshBadges(
                api: environment.apiClient,
                token: environment.authSession.token
            )
        }
        .onDisappear { viewModel.stop() }
    }

    private var messagesList: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: VoiSpacing.md) {
                    ForEach(visibleMessages) { message in
                        messageRow(message)
                    }
                }
                .padding(VoiSpacing.lg)
            }
            .onChange(of: visibleMessages.count) { _, _ in
                if let last = visibleMessages.last {
                    withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                }
            }
        }
    }

    private func messageRow(_ message: ChatMessage) -> some View {
        let isMine = message.author.id == viewModel.myId
        return ChatBubble(message: message, isMine: isMine)
            .id(message.id)
            .contextMenu {
                if !isMine {
                    Button(role: .destructive) {
                        reportingMessage = message
                    } label: {
                        Label("Report message", systemImage: "flag")
                    }
                    Button(role: .destructive) {
                        blockingAuthor = message.author
                    } label: {
                        Label("Block user", systemImage: "hand.raised")
                    }
                }
            }
    }

    @ToolbarContentBuilder
    private var chatToolbar: some ToolbarContent {
        if case .group(let groupId, let title) = room {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    Task { await shareGroupInvite(groupId: groupId, name: title) }
                } label: {
                    Image(systemName: "square.and.arrow.up")
                }
                .accessibilityLabel("Invite to group")
                .accessibilityIdentifier(A11y.Share.group)
            }
        }
    }

    private func submitMessageReport() {
        if let message = reportingMessage {
            store.reportMessage(message.id)
            reportSubmitted = true
        }
        reportingMessage = nil
    }

    private func shareGroupInvite(groupId: String, name: String) async {
        guard let token = environment.authSession.token else { return }
        do {
            let response = try await environment.apiClient.createGroupInvite(
                token: token,
                groupId: groupId
            )
            let url = URL(string: response.invite.inviteUrl)
                ?? VoiDeepLink.joinGroup(token: response.invite.token).url
            sharePayload = InviteSharePayload(
                title: String(
                    format: NSLocalizedString("Join %@", comment: "group invite share title"),
                    name
                ),
                detail: NSLocalizedString("Scan or tap the link to join this group.", comment: "group invite share detail"),
                url: url
            )
        } catch {
            shareError = (error as? APIErrorResponse)?.error.message
                ?? "Only a group host can share this invite."
        }
    }

    private var inputBar: some View {
        HStack(spacing: VoiSpacing.sm) {
            TextField("Message", text: $draft, axis: .vertical)
                .font(.body)
                .lineLimit(1...5)
                .padding(.horizontal, VoiSpacing.lg)
                .padding(.vertical, VoiSpacing.md)
                .background(VoiColor.surface, in: Capsule())
                .overlay(Capsule().stroke(VoiColor.line, lineWidth: 0.5))
                .accessibilityIdentifier(A11y.Chat.input)

            Button {
                let text = draft
                Task {
                    let sent = await viewModel.send(text)
                    if sent {
                        draft = ""
                        store.markChatRead(room.id)
                    }
                }
            } label: {
                Image(systemName: "arrow.up.circle.fill")
                    .font(.system(size: 40))
                    .foregroundStyle(draft.trimmingCharacters(in: .whitespaces).isEmpty ? VoiColor.muted : VoiColor.court)
            }
            .accessibilityIdentifier(A11y.Chat.send)
            .accessibilityLabel("Send")
        }
        .padding(.horizontal, VoiSpacing.lg)
        .padding(.vertical, VoiSpacing.md)
        .background(.bar)
    }
}

private struct ChatBubble: View {
    let message: ChatMessage
    let isMine: Bool

    var body: some View {
        HStack(alignment: .bottom, spacing: VoiSpacing.sm) {
            if isMine { Spacer(minLength: 40) }
            if !isMine {
                AvatarView(url: message.author.displayAvatarUrl, initials: message.author.initials, size: 34)
            }
            VStack(alignment: isMine ? .trailing : .leading, spacing: 3) {
                if !isMine {
                    Text(message.author.displayName)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(VoiColor.muted)
                }
                Text(message.text)
                    .font(.body)
                    .foregroundStyle(isMine ? Color.white : VoiColor.ink)
                    .padding(.horizontal, VoiSpacing.md)
                    .padding(.vertical, 10)
                    .background(isMine ? VoiColor.court : VoiColor.surface)
                    .clipShape(RoundedRectangle(cornerRadius: VoiRadius.message, style: .continuous))
            }
            if !isMine { Spacer(minLength: 40) }
        }
        .frame(maxWidth: .infinity, alignment: isMine ? .trailing : .leading)
    }
}
