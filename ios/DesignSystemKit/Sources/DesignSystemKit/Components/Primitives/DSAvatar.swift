import SwiftUI

/// A person or thing as initials, an icon or a picture. The initials also show while the picture loads
/// or when it fails. Hidden from VoiceOver unless it has a label, for use next to the name.
public struct DSAvatar: View {
    /// `tiny` stands beside a line of small text. It shows one initial and no badge. `mini` stands in a line of captions: a picture or a glyph,
    /// never letters, and no badge. `xl` and `xxl` are for the head of a page.
    public enum Size: String, CaseIterable, Sendable { case small, medium, large, tiny, mini, xl, xxl }
    public typealias BadgePlace = DSBadgePlace
    public enum Content: String, CaseIterable, Sendable { case initials, icon, image }

    private let initials: String
    private let ownSize: Size
    private let content: Content
    private let glyph: DSGlyph
    private let source: DSImageSource?
    private let label: String?
    private let badge: DSBadge?
    private let badgePlace: BadgePlace
    private let look: DSAvatarLook?
    /// Set by an Avatar Group: how much of it lies under the one before.
    var covered: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsRowPicture) private var rowPicture
    @Environment(\.dsAvatarSide) private var slotSide

    /// `badge` marks something new on the edge of the avatar. VoiceOver says its label after that of the avatar. `look` is for one that
    /// differs from the others, such as `quiet` for a second person.
    public init(
        _ initials: String,
        size: Size = .small,
        content: Content = .initials,
        glyph: DSGlyph = .user,
        source: DSImageSource? = nil,
        accessibilityLabel: String? = nil,
        badge: DSBadge? = nil,
        badgePlace: BadgePlace = .top,
        look: DSAvatarLook? = nil
    ) {
        self.initials = initials
        ownSize = size
        self.content = content
        self.glyph = glyph
        self.source = source
        label = accessibilityLabel
        self.badge = badge
        self.badgePlace = badgePlace
        self.look = look
    }

    public var body: some View {
        let style = theme.component("avatar", look: look), side = side(style)
        let fill = style.lined(theme.fill(style.fill("fill"), stroke: style.stroke("stroke")), as: style.fill("fill"), "outlineColor")
        inside(style, side)
            .frame(width: side, height: side)
            .dsBox(DSBox(fill, radius: style.radius("radius"), clipsContent: true))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel([label, shownBadge?.label].compactMap(\.self).joined(separator: ", "))
            .accessibilityAddTraits(.isImage)
            .accessibilityHidden(label == nil && shownBadge?.label == nil)
            // Where the edge of a round one is, in every style.
            .dsBadge(shownBadge, DSBadgeSpot(kind: .edge(radius: side / 2), place: badgePlace))
    }

    /// In the leading place of a List Item with a size for it, as tall as a picture there.
    private var size: Size {
        guard let rowPicture, rowPicture.leads else { return ownSize }
        return rowPicture.isWide ? .large : .xl
    }

    private var shownBadge: DSBadge? { [.tiny, .mini].contains(size) ? nil : badge }

    @ViewBuilder private func inside(_ style: DSComponentStyle, _ side: CGFloat) -> some View {
        switch content {
        case .initials: initialsText(style, side)
        case .icon: icon(glyph)
        case .image:
            DSImageLoader(source: source ?? .loading) { phase in
                if case let .loaded(image) = phase {
                    image.resizable().scaledToFill().allowsHitTesting(false)
                } else {
                    initialsText(style, side)
                }
            }
        }
    }

    private func icon(_ glyph: DSGlyph) -> some View {
        DSIcon(glyph, size: iconSize).sized(glyphSide).environment(\.dsHoldsIconSize, true).padding(.leading, covered)
    }

    /// A `tiny` one keeps a rim round its glyph.
    private var glyphSide: CGFloat? {
        switch size {
        case .mini: DSIcon.miniSide
        case .tiny: theme.size.iconSm * 0.75
        case .small, .medium, .large, .xl, .xxl: nil
        }
    }

    @ViewBuilder private func initialsText(_ style: DSComponentStyle, _ side: CGFloat) -> some View {
        if size == .mini {
            icon(.user)
        } else {
            let words = size == .tiny ? String(initials.prefix(1)) : initials
            Text(words).dsTextStyle(text(style)).lineLimit(1).minimumScaleFactor(0.5).environment(\.dsLargestText, side * Self.fit(words.count))
                .padding(.leading, covered)
        }
    }

    private func text(_ style: DSComponentStyle) -> DSTextStyle {
        switch size {
        case .tiny: theme.type.labelSmall
        case .xl: style.text("text").sized(as: theme.type.title)
        case .xxl: style.text("text").sized(as: theme.type.display)
        case .small, .medium, .large, .mini: style.text("text")
        }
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

    private func side(_ style: DSComponentStyle) -> CGFloat {
        if let slotSide { return slotSide }
        return switch size {
        case .small: theme.size.controlSm
        case .medium: theme.size.controlMd
        case .large: theme.size.controlLg
        case .tiny: style.size("sizeTiny")
        case .mini: 16
        case .xl: 64
        case .xxl: 88
        }
    }

    private var iconSize: DSIcon.Size {
        switch size {
        case .small, .tiny, .mini: .small
        case .medium: .medium
        case .large, .xl, .xxl: .large
        }
    }
}

extension EnvironmentValues {
    /// Set by a slot with a size of its own for what stands in it.
    @Entry var dsAvatarSide: CGFloat?
}
