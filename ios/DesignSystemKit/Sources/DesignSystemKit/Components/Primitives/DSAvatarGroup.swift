import SwiftUI

/// One person or thing in an Avatar Group. `name` is what VoiceOver reads.
public struct DSAvatarGroupItem {
    let initials: String
    let name: String
    let content: DSAvatar.Content
    let glyph: DSGlyph
    let source: DSImageSource?

    public init(_ initials: String, name: String, content: DSAvatar.Content = .initials, glyph: DSGlyph = .user, source: DSImageSource? = nil) {
        self.initials = initials
        self.name = name
        self.content = content
        self.glyph = glyph
        self.source = source
    }
}

/// A few people or things in one line, read as one. Of more than four, the last place counts the rest.
public struct DSAvatarGroup: View {
    public enum Size: String, CaseIterable, Sendable {
        case small, medium, large

        fileprivate var avatar: DSAvatar.Size {
            switch self {
            case .small: .small
            case .medium: .medium
            case .large: .large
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
        HStack(spacing: theme.component("avatarGroup").space("gap")) {
            ForEach(shown.indices, id: \.self) { index in
                let item = shown[index]
                DSAvatar(item.initials, size: size.avatar, content: item.content, glyph: item.glyph, source: item.source)
            }
            if shown.count < avatars.count { DSAvatar("+\(min(Self.highestCount, avatars.count - shown.count))", size: size.avatar) }
        }
        .fixedSize()
        // The line cannot wrap, so it does not grow with the text either.
        .dynamicTypeSize(.large)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spoken)
        .accessibilityAddTraits(.isImage)
    }

    var spoken: String { label ?? avatars.map(\.name).filter { !$0.isEmpty }.joined(separator: ", ") }
}
