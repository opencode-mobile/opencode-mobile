import SwiftUI

/// What a round or square badge draws: one letter grapheme in the accent tint, or one emoji drawn
/// in its own colours. Shared by every badge in the design system (#1218).
nonisolated enum BadgeGlyph: Equatable, Hashable, Sendable {
    /// One grapheme, already normalized: uppercased letter or digit, otherwise "?".
    case letter(String)
    case emoji(String)

    /// The badge letter for a display name: its first grapheme uppercased; anything that is not
    /// a letter or digit becomes "?".
    static func letter(for displayName: String) -> BadgeGlyph {
        .letter(normalizedLetter(displayName.first.map(String.init) ?? ""))
    }

    /// A custom emoji when `icon` has one, otherwise the name's letter.
    static func glyph(for displayName: String, icon: ItemIcon?) -> BadgeGlyph {
        if let emoji = icon?.emoji { return .emoji(emoji) }
        return letter(for: displayName)
    }

    /// Text drawn in the badge.
    var text: String {
        switch self {
        case let .letter(value): Self.normalizedLetter(value)
        case let .emoji(value): value
        }
    }

    var isEmoji: Bool {
        if case .emoji = self { return true }
        return false
    }

    /// Glyph point size for a badge whose letter size is `letterSize`. Emoji draw 1.25x larger
    /// so their visual weight matches a bold letter (40 → 17/21, 32 → 14/17.5, 18 → 10/12.5,
    /// 16 → 9/11).
    func pointSize(letterSize: CGFloat) -> CGFloat {
        isEmoji ? (letterSize * 1.25).rounded(.toNearestOrAwayFromZero) : letterSize
    }

    private static func normalizedLetter(_ value: String) -> String {
        guard let first = value.first else { return "?" }
        let upper = String(first).uppercased(with: .current)
        guard let grapheme = upper.first, grapheme.isLetter || grapheme.isNumber else { return "?" }
        return String(grapheme)
    }
}

nonisolated extension BadgeGlyph: ExpressibleByStringLiteral {
    /// `"A"` is a letter glyph, so `.letter("A", .blue)` style call sites stay short.
    init(stringLiteral value: String) {
        self = .letter(value)
    }
}

nonisolated extension BadgeGlyph {
    init(_ character: Character) {
        self = .letter(String(character))
    }
}

/// Draws a glyph inside an already-sized badge: letters tinted bold rounded, emoji untinted.
struct BadgeGlyphText: View {
    let glyph: BadgeGlyph
    let tint: Color
    let letterSize: CGFloat
    var design: Font.Design = .rounded

    var body: some View {
        switch glyph {
        case .letter:
            Text(verbatim: glyph.text)
                .font(.system(size: letterSize, weight: .bold, design: design))
                .foregroundStyle(tint)
        case .emoji:
            Text(verbatim: glyph.text)
                .font(.system(size: glyph.pointSize(letterSize: letterSize)))
                .lineLimit(1)
                .fixedSize()
        }
    }
}

/// Small pencil mark on an editable badge's bottom-right: a 16pt strong circle with an inverted
/// pencil, ringed in the surface colour.
struct BadgeEditMark: View {
    var ring: Color = OpenCodeColors.backgroundBase

    var body: some View {
        OpenCodeIconImage(icon: .edit, size: 9)
            .foregroundStyle(OpenCodeColors.backgroundBase)
            .frame(width: 16, height: 16)
            .background(OpenCodeColors.textStrong, in: Circle())
            .overlay(Circle().stroke(ring, lineWidth: 2))
            .accessibilityHidden(true)
    }
}
