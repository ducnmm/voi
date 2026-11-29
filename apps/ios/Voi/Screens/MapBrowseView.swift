import SwiftUI
import MapKit

/// Browse upcoming or community drop-in sessions on a map.
struct MapBrowseView: View {
    let sessions: [SessionSummary]
    var communityListings: [CommunityListingDTO] = []
    @Environment(\.dismiss) private var dismiss

    private var hasAnyPin: Bool {
        sessions.contains { $0.mapCoordinate != nil }
            || communityListings.contains { $0.verifiedCoordinate != nil }
    }

    var body: some View {
        NavigationStack {
            Map {
                ForEach(sessions) { session in
                    if let coordinate = session.mapCoordinate {
                        Marker(session.title, systemImage: "figure.badminton", coordinate: coordinate)
                            .tint(VoiColor.court)
                    }
                }
                ForEach(communityListings) { listing in
                    if let coordinate = listing.verifiedCoordinate {
                        Marker(listing.displayHeadline, systemImage: "figure.badminton", coordinate: coordinate)
                            .tint(VoiColor.accent)
                    }
                }
            }
            .overlay {
                if !hasAnyPin {
                    ContentUnavailableView("No venue locations", systemImage: "mappin.slash", description: Text("Venue coordinates have not been verified."))
                        .background(.regularMaterial)
                }
            }
            .accessibilityIdentifier(A11y.Map.screen)
            .navigationTitle("Nearby")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Done") { dismiss() }
                        .accessibilityIdentifier(A11y.Map.done)
                }
            }
        }
    }
}
