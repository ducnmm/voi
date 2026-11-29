import SwiftUI
import UIKit

/// Semantic Apple iOS palette that adapts automatically across Light/Dark
/// appearance, elevated sheet contexts, high contrast, and iOS 18 vs iOS 26+.
enum VoiColor {
    static let background = Color(uiColor: .systemGroupedBackground)
    static let surface    = Color(uiColor: .secondarySystemGroupedBackground)
    static let fill       = Color(uiColor: .tertiarySystemFill)
    static let ink        = Color(uiColor: .label)
    static let muted      = Color(uiColor: .secondaryLabel)
    static let line       = Color(uiColor: .separator)
    /// Primary brand colour: native iOS system blue.
    static let court      = Color(uiColor: .systemBlue)
    /// Secondary warm accent for status (e.g. "Maybe", "Full", star ratings).
    static let accent     = Color(uiColor: .systemOrange)
}

extension Color {
    init(hex: UInt) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }

    /// Resolves to `light` or `dark` (each 0xRRGGBB) based on the active
    /// interface style — also honouring an app-level `.preferredColorScheme`.
    static func adaptive(light: UInt, dark: UInt) -> Color {
        Color(UIColor { traits in
            UIColor(hex: traits.userInterfaceStyle == .dark ? dark : light)
        })
    }
}

extension UIColor {
    convenience init(hex: UInt) {
        self.init(
            red: CGFloat((hex >> 16) & 0xFF) / 255,
            green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255,
            alpha: 1
        )
    }
}

enum VoiSpacing {
    static let xs: CGFloat = 4
    static let sm: CGFloat = 8
    static let md: CGFloat = 12
    static let lg: CGFloat = 16
    static let xl: CGFloat = 24
}

enum VoiRadius {
    /// Concentric surface radius: 20pt on iOS 26+ Liquid Glass, 16pt on iOS 17–18.
    static var card: CGFloat {
        if #available(iOS 26.0, *) { return 20 }
        return 16
    }
    static let control: CGFloat = 12
    static let compact: CGFloat = 10
    static let prominent: CGFloat = 20
    static let message: CGFloat = 18
}

struct CapsuleLabel: View {
    let text: String
    let systemImage: String?

    init(_ text: String, systemImage: String? = nil) {
        self.text = text
        self.systemImage = systemImage
    }

    var body: some View {
        HStack(spacing: VoiSpacing.xs) {
            if let systemImage {
                Image(systemName: systemImage)
            }
            // Treat the text as a localization key so enum labels (e.g. skill
            // levels) translate; plain/interpolated strings fall through as-is.
            Text(LocalizedStringKey(text))
        }
        .font(.caption.weight(.medium))
        .foregroundStyle(VoiColor.ink)
        .padding(.horizontal, VoiSpacing.md)
        .padding(.vertical, VoiSpacing.sm)
        .background(VoiColor.fill, in: Capsule())
    }
}

/// Circular avatar that loads a remote image, falling back to the initials while
/// loading, when offline, or when no URL is set.
struct AvatarView: View {
    let url: URL?
    let initials: String
    var size: CGFloat = 40

    var body: some View {
        Circle()
            .fill(VoiColor.court.opacity(0.16))
            .frame(width: size, height: size)
            .overlay {
                if let url {
                    AsyncImage(url: url) { phase in
                        if let image = phase.image {
                            image.resizable().scaledToFill()
                        } else {
                            initialsText
                        }
                    }
                    .frame(width: size, height: size)
                } else {
                    initialsText
                }
            }
            .clipShape(Circle())
    }

    private var initialsText: some View {
        Text(initials)
            .font(.system(size: size * 0.4, weight: .bold))
            .foregroundStyle(VoiColor.court)
    }
}

/// Small capsule conveying a session's status (full, filling up, soon, …).
/// Renders nothing for an unremarkable open session.
struct StatusBadge: View {
    let status: SessionStatus

    var body: some View {
        if let badge {
            Text(badge.label)
                .font(.caption2.weight(.bold))
                .foregroundStyle(badge.color)
                .padding(.horizontal, VoiSpacing.sm)
                .padding(.vertical, 3)
                .background(badge.color.opacity(0.14), in: Capsule())
        }
    }

    private var badge: (label: LocalizedStringKey, color: Color)? {
        switch status {
        case .cancelled: ("Cancelled", .red)
        case .ended: ("Ended", VoiColor.muted)
        case .full: ("Full", VoiColor.accent)
        case .fillingUp: ("Few spots left", VoiColor.accent)
        case .soon: ("Starting soon", VoiColor.court)
        case .open: nil
        }
    }
}

extension View {
    /// Suppresses the soft, dimmed "scroll edge" pocket that iOS 26 lays over
    /// content at the bottom of a scroll view (the white band that appears to
    /// cover the last row). `.hard` keeps the content crisp to the edge. No-op
    /// before iOS 26.
    @ViewBuilder
    func hardBottomScrollEdge() -> some View {
        if #available(iOS 26.0, *) {
            scrollEdgeEffectStyle(.hard, for: .bottom)
        } else {
            self
        }
    }

    /// Adds bottom padding equal to the home-indicator safe-area inset.
    ///
    /// `RootView` hosts the pages in a page-style `TabView`, which draws its
    /// content to the physical bottom edge and hands child scroll views a zero
    /// bottom inset. Without this, the last card sits under the home indicator.
    /// Returns 0pt on devices without a home indicator.
    func voiBottomSafeAreaPadding() -> some View {
        padding(.bottom, UIApplication.shared.voiBottomSafeAreaInset)
    }

    func voiCard() -> some View {
        self
            .padding(VoiSpacing.lg)
            .background(
                VoiColor.surface,
                in: RoundedRectangle(cornerRadius: VoiRadius.card, style: .continuous)
            )
    }

    /// Native primary CTA button: Liquid Glass prominent capsule on iOS 26+,
    /// Apple prominent rounded button on iOS 17–18.
    @ViewBuilder
    func voiProminentButton(tint: Color = VoiColor.court, size: ControlSize = .large) -> some View {
        if #available(iOS 26.0, *) {
            self
                .buttonStyle(.glassProminent)
                .buttonBorderShape(.capsule)
                .controlSize(size)
                .tint(tint)
        } else {
            self
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.roundedRectangle(radius: VoiRadius.control))
                .controlSize(size)
                .tint(tint)
        }
    }

    /// Native secondary/tinted button: capsule on iOS 26+, continuous rounded
    /// rectangle on iOS 17–18.
    @ViewBuilder
    func voiTintedButton(tint: Color = VoiColor.court, size: ControlSize = .large) -> some View {
        if #available(iOS 26.0, *) {
            self
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
                .controlSize(size)
                .tint(tint)
        } else {
            self
                .buttonStyle(.bordered)
                .buttonBorderShape(.roundedRectangle(radius: VoiRadius.control))
                .controlSize(size)
                .tint(tint)
        }
    }

    /// Native button switching cleanly between prominent and secondary tinted styles.
    @ViewBuilder
    func voiActionButton(prominent: Bool, tint: Color = VoiColor.court, size: ControlSize = .large) -> some View {
        if prominent {
            self.voiProminentButton(tint: tint, size: size)
        } else {
            self.voiTintedButton(tint: tint, size: size)
        }
    }

    /// Compact inline pill button (e.g. Follow / Following).
    @ViewBuilder
    func voiCompactButton(prominent: Bool, tint: Color = VoiColor.court) -> some View {
        if prominent {
            if #available(iOS 26.0, *) {
                self
                    .buttonStyle(.glassProminent)
                    .buttonBorderShape(.capsule)
                    .controlSize(.small)
                    .tint(tint)
            } else {
                self
                    .buttonStyle(.borderedProminent)
                    .buttonBorderShape(.capsule)
                    .controlSize(.small)
                    .tint(tint)
            }
        } else {
            self
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
                .controlSize(.small)
                .tint(tint)
        }
    }
}

private extension UIApplication {
    var voiBottomSafeAreaInset: CGFloat {
        connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first { $0.isKeyWindow }?
            .safeAreaInsets.bottom ?? 0
    }
}
