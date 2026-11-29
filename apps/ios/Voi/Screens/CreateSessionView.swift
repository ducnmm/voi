import SwiftUI
import PhotosUI

private enum PricingMode: Hashable {
    case fixed
    case split
}

struct CreateSessionView: View {
    @Environment(\.dismiss) private var dismiss

    let groupName: String
    let editingSession: SessionSummary?
    let onSubmit: (CreateSessionDraft) async throws -> Void

    @State private var title: String
    @State private var venueName: String
    @State private var venueId: String?
    @State private var selectedVenue: VenueDTO?
    @State private var venueOptions: [VenueDTO] = []
    @State private var startsAt: Date
    @State private var endsAt: Date
    @State private var courtCount: Int
    @State private var maxPlayers: Int
    @State private var feeTotalVnd: Int
    @State private var shuttlecockCostVnd: Int
    @State private var pricingMode: PricingMode
    @State private var pricePerPlayerVnd: Int
    @State private var skillLevels: [SkillLevel]
    @State private var repeatsWeekly = false
    @State private var isSaving = false
    @State private var errorMessage: String?
    @EnvironmentObject private var environment: AppEnvironment
    @State private var photoItems: [PhotosPickerItem] = []
    @State private var imageUrls: [String] = []
    @State private var isUploadingImage = false

    init(
        groupName: String,
        editing: SessionSummary? = nil,
        duplicating: SessionSummary? = nil,
        onSubmit: @escaping (CreateSessionDraft) async throws -> Void
    ) {
        self.groupName = groupName
        self.editingSession = editing
        self.onSubmit = onSubmit

        let source = editing ?? duplicating
        let offset: TimeInterval = duplicating != nil ? 7 * 24 * 60 * 60 : 0
        let defaultStart = Date().addingTimeInterval(24 * 60 * 60)
        _title = State(initialValue: source?.title ?? "")
        _venueName = State(initialValue: source?.venueName ?? "")
        _venueId = State(initialValue: source?.venueId)
        _selectedVenue = State(initialValue: source?.venue)
        _startsAt = State(initialValue: (source?.startsAt ?? defaultStart).addingTimeInterval(offset))
        _endsAt = State(initialValue: (source?.endsAt ?? defaultStart.addingTimeInterval(60 * 60 * 2)).addingTimeInterval(offset))
        _courtCount = State(initialValue: source?.courtCount ?? 2)
        _maxPlayers = State(initialValue: source?.maxPlayers ?? 8)
        _feeTotalVnd = State(initialValue: source?.feeTotalVnd ?? 240_000)
        _shuttlecockCostVnd = State(initialValue: source?.shuttlecockCostVnd ?? 60_000)
        _skillLevels = State(initialValue: source?.skillLevels ?? [.tb])
        if let fixed = source?.fixedPricePerPlayerVnd {
            _pricingMode = State(initialValue: .fixed)
            _pricePerPlayerVnd = State(initialValue: fixed)
        } else {
            _pricingMode = State(initialValue: source == nil ? .fixed : .split)
            _pricePerPlayerVnd = State(initialValue: 80_000)
        }
        _imageUrls = State(initialValue: source?.imageUrls.map(\.absoluteString) ?? [])
    }

    private var isEditing: Bool { editingSession != nil }

    var body: some View {
        NavigationStack {
            sessionForm
                .navigationTitle(isEditing ? "Edit session" : "New Session")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { sessionToolbar }
                .task(id: venueName) { await loadVenueOptions() }
                .onChange(of: courtCount) { _, newValue in
                    maxPlayers = max(maxPlayers, newValue * 4)
                }
                .onChange(of: photoItems) { _, newItems in
                    Task { await uploadPhotos(newItems) }
                }
                .alert("Session", isPresented: isShowingError) {
                    Button("OK", role: .cancel) {}
                } message: {
                    Text(errorMessage ?? "")
                }
        }
    }

    private var sessionForm: some View {
        Form {
            groupSection
            sessionSection
            photosSection
            timeSection
            capacitySection
            costSection
        }
    }

    private var groupSection: some View {
        Section {
            Text(groupName)
                .font(.subheadline.weight(.medium))
                .foregroundStyle(VoiColor.muted)
        }
    }

    private var sessionSection: some View {
        Section("Session") {
            TextField("Title", text: $title)
                .accessibilityIdentifier(A11y.Create.title)
            TextField("Venue", text: $venueName)
                .accessibilityIdentifier(A11y.Create.venue)
                .onChange(of: venueName) { _, value in
                    if selectedVenue?.name != value {
                        venueId = nil
                        selectedVenue = nil
                    }
                }
            venueBranchPicker
            if let address = selectedVenue?.address {
                Text(address)
                    .font(.footnote)
                    .foregroundStyle(VoiColor.muted)
            }
            NavigationLink {
                SkillLevelsPickerView(selection: $skillLevels)
            } label: {
                HStack {
                    Text("Level")
                        .foregroundStyle(VoiColor.ink)
                    Spacer()
                    Text(SkillLevel.formatRange(skillLevels))
                        .foregroundStyle(VoiColor.muted)
                }
            }
        }
    }

    private var venueBranchPicker: some View {
        Picker("Venue branch", selection: venueSelection) {
            Text("Use entered venue name").tag("")
            ForEach(venueOptions) { venue in
                Text(venueOptionLabel(venue)).tag(venue.id)
            }
            if let selectedVenue, !venueOptions.contains(where: { $0.id == selectedVenue.id }) {
                Text(selectedVenue.name).tag(selectedVenue.id)
            }
        }
        .accessibilityIdentifier("create.venueBranch")
    }

    private var venueSelection: Binding<String> {
        Binding(
            get: { venueId ?? "" },
            set: { selectVenue($0) }
        )
    }

    private func selectVenue(_ id: String) {
        let venue = venueOptions.first { $0.id == id }
            ?? (selectedVenue?.id == id ? selectedVenue : nil)
        selectedVenue = venue
        venueId = venue?.id
        if let venue { venueName = venue.name }
    }

    private func venueOptionLabel(_ venue: VenueDTO) -> String {
        guard let address = venue.address else { return venue.name }
        return "\(venue.name) · \(address)"
    }

    private var photosSection: some View {
        Section("Photos") {
            if !imageUrls.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: VoiSpacing.sm) {
                        ForEach(imageUrls, id: \.self) { urlString in
                            photoThumb(urlString)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
            PhotosPicker(selection: $photoItems, maxSelectionCount: 6, matching: .images) {
                Label(photosLabel, systemImage: "photo.badge.plus")
                    .foregroundStyle(VoiColor.court)
            }
            .buttonStyle(.plain)
        }
    }

    private var timeSection: some View {
        Section("Time") {
            DatePicker("Starts", selection: $startsAt)
            DatePicker("Ends", selection: $endsAt)
            if !isEditing {
                Toggle("Repeat weekly", isOn: $repeatsWeekly)
            }
        }
    }

    private var capacitySection: some View {
        Section("Capacity") {
            Stepper("\(courtCount) courts", value: $courtCount, in: 1...8)
            Stepper("\(maxPlayers) players", value: $maxPlayers, in: minimumPlayerCount...80)
        }
    }

    private var costSection: some View {
        Section("Cost") {
            Picker("Pricing", selection: $pricingMode) {
                Text("Set price").tag(PricingMode.fixed)
                Text("Split costs").tag(PricingMode.split)
            }
            .pickerStyle(.segmented)

            if pricingMode == .fixed {
                Stepper("Price/player \(CurrencyFormatter.vnd(pricePerPlayerVnd))", value: $pricePerPlayerVnd, in: 0...2_000_000, step: 5_000)
            } else {
                Stepper("Court \(CurrencyFormatter.vnd(feeTotalVnd))", value: $feeTotalVnd, in: 0...5_000_000, step: 10_000)
                Stepper("Shuttles \(CurrencyFormatter.vnd(shuttlecockCostVnd))", value: $shuttlecockCostVnd, in: 0...2_000_000, step: 10_000)
            }
        }
    }

    @ToolbarContentBuilder
    private var sessionToolbar: some ToolbarContent {
        ToolbarItem(placement: .cancellationAction) {
            Button("Cancel") { dismiss() }
                .accessibilityIdentifier(A11y.Create.cancel)
        }
        ToolbarItem(placement: .confirmationAction) {
            Button(isEditing ? "Save" : "Create") {
                Task { await submit() }
            }
            .disabled(!canSubmit || isSaving)
            .accessibilityIdentifier(A11y.Create.submit)
        }
    }

    private var isShowingError: Binding<Bool> {
        Binding(
            get: { errorMessage != nil },
            set: { if !$0 { errorMessage = nil } }
        )
    }

    private func loadVenueOptions() async {
        let query = venueName.trimmingCharacters(in: .whitespacesAndNewlines)
        do {
            try await Task.sleep(for: .milliseconds(300))
            let response = try await environment.apiClient.venues(query: query)
            guard !Task.isCancelled else { return }
            venueOptions = response.venues
        } catch { /* Free-form venue entry remains available offline. */ }
    }

    private var minimumPlayerCount: Int { courtCount * 4 }

    private var canSubmit: Bool {
        !venueName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && startsAt < endsAt
            && maxPlayers >= minimumPlayerCount
    }

    private func submit() async {
        guard canSubmit else { return }
        isSaving = true
        defer { isSaving = false }

        do {
            try await onSubmit(
                CreateSessionDraft(
                    title: title,
                    venueName: venueName.trimmingCharacters(in: .whitespacesAndNewlines),
                    startsAt: startsAt,
                    endsAt: endsAt,
                    courtCount: courtCount,
                    maxPlayers: maxPlayers,
                    feeTotalVnd: pricingMode == .split ? feeTotalVnd : 0,
                    shuttlecockCostVnd: pricingMode == .split ? shuttlecockCostVnd : 0,
                    skillLevels: SkillLevel.normalized(skillLevels),
                    fixedPricePerPlayerVnd: pricingMode == .fixed ? pricePerPlayerVnd : nil,
                    repeatsWeekly: repeatsWeekly,
                    imageUrls: imageUrls,
                    venueId: venueId
                )
            )
            dismiss()
        } catch {
            if let apiError = error as? APIErrorResponse {
                errorMessage = apiError.error.message
            } else {
                errorMessage = "Could not save the session."
            }
        }
    }

    private var photosLabel: String {
        if isUploadingImage { return "Uploading…" }
        return imageUrls.isEmpty ? "Add photos" : "Change photos (\(imageUrls.count)/6)"
    }

    private func photoThumb(_ urlString: String) -> some View {
        AsyncImage(url: URL(string: urlString)) { phase in
            if let image = phase.image {
                image.resizable().scaledToFill()
            } else {
                Color(.secondarySystemBackground)
            }
        }
        .frame(width: 88, height: 88)
        .clipShape(RoundedRectangle(cornerRadius: VoiRadius.control, style: .continuous))
    }

    /// Upload every freshly-picked photo (max 6), then replace the set with the
    /// resulting URLs.
    private func uploadPhotos(_ items: [PhotosPickerItem]) async {
        guard !items.isEmpty, let token = environment.authSession.token else { return }

        isUploadingImage = true
        defer { isUploadingImage = false }

        var urls: [String] = []
        for item in items.prefix(6) {
            guard let data = try? await item.loadTransferable(type: Data.self),
                  let uiImage = UIImage(data: data),
                  let jpeg = uiImage.jpegData(compressionQuality: 0.8)
            else { continue }
            do {
                let response = try await environment.apiClient.uploadImage(token: token, data: jpeg, mimeType: "image/jpeg")
                urls.append(response.url)
            } catch {
                if let apiError = error as? APIErrorResponse {
                    errorMessage = apiError.error.message
                } else {
                    errorMessage = "Could not upload a photo."
                }
            }
        }

        if !urls.isEmpty {
            imageUrls = urls
        }
    }
}

private struct SkillLevelsPickerView: View {
    @Binding var selection: [SkillLevel]

    var body: some View {
        List {
            Section {
                ForEach(SkillLevel.allCases) { level in
                    Button {
                        toggle(level)
                    } label: {
                        HStack {
                            Text(LocalizedStringKey(level.label))
                                .foregroundStyle(VoiColor.ink)
                            Spacer()
                            if selection.contains(level) {
                                Image(systemName: "checkmark")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(VoiColor.court)
                            }
                        }
                    }
                }
            } footer: {
                Text("Select one or more skill levels")
            }
        }
        .navigationTitle("Level")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func toggle(_ level: SkillLevel) {
        if level == .open {
            selection = [.open]
            return
        }
        var next = selection.filter { $0 != .open }
        if let index = next.firstIndex(of: level) {
            next.remove(at: index)
        } else {
            next.append(level)
        }
        selection = SkillLevel.normalized(next)
    }
}
