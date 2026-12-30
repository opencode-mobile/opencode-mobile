import SwiftUI

/// One person or thing in an Avatar Group. `name` is what VoiceOver reads.
public struct DSAvatarGroupItem {
    let initials: String
    let name: String
    let content: DSAvatar.Content
    let glyph: DSGlyph
    let source: DSImageSource?
    let look: DSAvatarLook?

    public init(
        _ initials: String, name: String, content: DSAvatar.Content = .initials, glyph: DSGlyph = .user, source: DSImageSource? = nil, look: DSAvatarLook? = nil
    ) {
        self.initials = initials
        self.name = name
        self.content = content
        self.glyph = glyph
        self.source = source
        self.look = look
    }
}

/// A few people or things in one line, read as one. Of more than four, the last place counts the rest, or in `tiny` shows that there are more.
/// A style may lay each a little under the one before it.
public struct DSAvatarGroup: View {
    public enum Size: String, CaseIterable, Sendable {
        case small, medium, large, tiny

        fileprivate var avatar: DSAvatar.Size {
            switch self {
            case .small: .small
            case .medium: .medium
            case .large: .large
            case .tiny: .tiny
            }
        }
    }

    private let avatars: [DSAvatarGroupItem]
    private let size: Size
    private let label: String?
    @Environment(\.dsTheme) private var theme

    private static let places = 4
    private static let highestCount = 99

    /// Without an `accessibilityLabel` VoiceOver reads every name, also those that are only counted.
    public init(_ avatars: [DSAvatarGroupItem], size: Size = .small, accessibilityLabel: String? = nil) {
        self.avatars = avatars
        self.size = size
        label = accessibilityLabel
    }

    public var body: some View {
        let shown = avatars.count > Self.places ? Array(avatars.prefix(Self.places - 1)) : avatars
        let style = theme.component("avatarGroup"), overlap = style.space("overlap"), rest = avatars.count - shown.count
        HStack(spacing: overlap > 0 ? -overlap : style.space("gap")) {
            ForEach(shown.indices, id: \.self) { index in
                let item = shown[index]
                place(DSAvatar(item.initials, size: size.avatar, content: item.content, glyph: item.glyph, source: item.source, look: item.look), index, overlap)
            }
            if rest > 0 {
                let last = size == .tiny
                    ? DSAvatar("", size: .tiny, content: .icon, glyph: .more) : DSAvatar("+\(min(Self.highestCount, rest))", size: size.avatar)
                place(last, shown.count, overlap)
            }
        }
        .fixedSize()
        // The line cannot wrap, so it does not grow with the text either.
        .dynamicTypeSize(.large)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spoken)
        .accessibilityAddTraits(.isImage)
    }

    /// The first lies on top. A round one is cut out round the one over it.
    @ViewBuilder private func place(_ avatar: DSAvatar, _ index: Int, _ overlap: CGFloat) -> some View {
        if overlap > 0, index > 0 {
            let isRound = theme.component("avatar").option("radius") == "full"
            let covered = { var copy = avatar; copy.covered = overlap; return copy }()
            covered.mask { if isRound { DSCutOut(overlap: overlap, gap: theme.stroke.thin) } else { Rectangle() } }.zIndex(-Double(index))
        } else {
            avatar
        }
    }

    var spoken: String { label ?? avatars.map(\.name).filter { !$0.isEmpty }.joined(separator: ", ") }
}

/// All of a square but a circle as large as it, `gap` larger all round, that reaches `overlap` into it from the start.
private struct DSCutOut: View {
    let overlap: CGFloat
    let gap: CGFloat

    var body: some View {
        GeometryReader { area in
            let side = area.size.width
            Rectangle().overlay(alignment: .leading) {
                Circle().frame(width: side + gap * 2, height: side + gap * 2)
                    .padding(.leading, overlap - side - gap)
                    .blendMode(.destinationOut)
            }
            .compositingGroup()
        }
    }
}
