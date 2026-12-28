import SwiftUI

/// A person or thing as initials, an icon or a picture. The initials also show while the picture loads
/// or when it fails. Hidden from VoiceOver unless it has a label, for use next to the name.
public struct DSAvatar: View {
    /// `tiny` stands beside a line of small text. It shows one initial and no badge.
    public enum Size: String, CaseIterable, Sendable { case small, medium, large, tiny }
    public enum Content: String, CaseIterable, Sendable { case initials, icon, image }

    private let initials: String
    private let size: Size
    private let content: Content
    private let glyph: DSGlyph
    private let source: DSImageSource?
    private let label: String?
    private let badge: DSBadge?
    @Environment(\.dsTheme) private var theme

    /// `badge` marks something new on the edge of the avatar. It says so to VoiceOver when it has a label.
    public init(
        _ initials: String,
        size: Size = .small,
        content: Content = .initials,
        glyph: DSGlyph = .user,
        source: DSImageSource? = nil,
        accessibilityLabel: String? = nil,
        badge: DSBadge? = nil
    ) {
        self.initials = initials
        self.size = size
        self.content = content
        self.glyph = glyph
        self.source = source
        label = accessibilityLabel
        self.badge = badge
    }

    public var body: some View {
        let style = theme.component("avatar")
        let fill = theme.fill(style.fill("fill"), stroke: style.stroke("stroke"))
        inside(style)
            .frame(width: side, height: side)
            .dsBox(DSBox(fill, radius: style.radius("radius"), clipsContent: true))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(label ?? "")
            .accessibilityAddTraits(.isImage)
            .accessibilityHidden(label == nil)
            .overlay(alignment: .topTrailing) {
                // Its centre is on the circle's edge, half way to the corner. In no room at all it is centred on that point.
                let inset = side / 2 * (1 - 0.5.squareRoot())
                if size != .tiny { badge?.fixedSize().frame(width: 0, height: 0).padding(.top, inset).padding(.trailing, inset) }
            }
    }

    @ViewBuilder private func inside(_ style: DSComponentStyle) -> some View {
        switch content {
        case .initials: initialsText(style)
        case .icon: DSIcon(glyph, size: iconSize).environment(\.dsHoldsIconSize, true)
        case .image:
            DSImageLoader(source: source ?? .loading) { phase in
                if case let .loaded(image) = phase {
                    image.resizable().scaledToFill().allowsHitTesting(false)
                } else {
                    initialsText(style)
                }
            }
        }
    }

    private func initialsText(_ style: DSComponentStyle) -> some View {
        let words = size == .tiny ? String(initials.prefix(1)) : initials
        return Text(words).dsTextStyle(size == .tiny ? theme.type.labelSmall : style.text("text")).lineLimit(1).minimumScaleFactor(0.5)
            .environment(\.dsLargestText, side * Self.fit(words.count))
    }

    /// How much of the avatar's width one em may take. The avatar does not grow with the text size.
    static func fit(_ characters: Int) -> CGFloat {
        switch characters {
        case ...1: 0.6
        case 2: 0.45
        case 3: 0.36
        default: 0.3
        }
    }

    private var side: CGFloat {
        switch size {
        case .small: theme.size.controlSm
        case .medium: theme.size.controlMd
        case .large: theme.size.controlLg
        case .tiny: theme.size.iconMd
        }
    }

    private var iconSize: DSIcon.Size {
        switch size {
        case .small, .tiny: .small
        case .medium: .medium
        case .large: .large
        }
    }
}
