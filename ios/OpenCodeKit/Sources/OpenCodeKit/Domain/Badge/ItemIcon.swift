import Foundation

/// The eight badge colours. Order is part of the automatic-colour contract shared with Android:
/// `badgeSlot(for:)` indexes into `allCases`, so do not reorder or insert cases.
public nonisolated enum LetterAccent: String, CaseIterable, Codable, Sendable {
    case red
    case amber
    case lime
    case green
    case cyan
    case blue
    case violet
    case rose

    /// Stable id used in stored maps and in `ItemIcon` JSON.
    public var id: String { rawValue }

    public init?(id: String) {
        self.init(rawValue: id)
    }
}

/// A server's or project's custom icon. `emoji == nil` draws the name's letter; `color == nil`
/// uses the automatic colour. Both nil means automatic, stored as absent rather than `{}`.
public nonisolated struct ItemIcon: Equatable, Hashable, Codable, Sendable {
    public var emoji: String?
    public var color: LetterAccent?

    public init(emoji: String? = nil, color: LetterAccent? = nil) {
        self.emoji = emoji
        self.color = color
    }

    public static let automatic = ItemIcon()

    public var isAutomatic: Bool { emoji == nil && color == nil }

    /// nil when automatic, so callers store "absent" instead of an empty object.
    public var storable: ItemIcon? { isAutomatic ? nil : self }

    private enum CodingKeys: String, CodingKey {
        case emoji
        case color
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawEmoji = try container.decodeIfPresent(String.self, forKey: .emoji)
        emoji = rawEmoji.flatMap { ItemIcon.isValidEmoji($0) ? $0 : nil }
        // An unknown colour id (a later build's palette) reads as automatic rather than failing.
        color = try container.decodeIfPresent(String.self, forKey: .color).flatMap(LetterAccent.init(id:))
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encodeIfPresent(emoji, forKey: .emoji)
        try container.encodeIfPresent(color?.id, forKey: .color)
    }
}

extension ItemIcon {
    /// Exactly one grapheme cluster that holds an Extended_Pictographic scalar, a regional
    /// indicator pair (flag) or a keycap sequence.
    public nonisolated static func isValidEmoji(_ text: String) -> Bool {
        guard text.count == 1, let grapheme = text.first else { return false }
        return isEmojiGrapheme(grapheme)
    }

    /// The last emoji grapheme in `text`, or nil when it has none. Typing in the emoji field
    /// replaces the current emoji with this.
    public nonisolated static func lastEmoji(in text: String) -> String? {
        text.reversed().first(where: isEmojiGrapheme).map(String.init)
    }

    private nonisolated static func isEmojiGrapheme(_ grapheme: Character) -> Bool {
        let scalars = Array(grapheme.unicodeScalars)
        let regional = scalars.filter { (0x1F1E6 ... 0x1F1FF).contains($0.value) }
        if !regional.isEmpty { return regional.count == 2 }
        // Keycap: [0-9#*] (VS16)? U+20E3
        if scalars.last?.value == 0x20E3, let base = scalars.first,
           "0123456789#*".unicodeScalars.contains(base) {
            return true
        }
        // Swift exposes the Emoji property, not Extended_Pictographic; leave out the ASCII
        // digits, # and * it also covers. Text-default symbols such as © count only with VS16
        // or as part of a sequence, as they draw as text otherwise.
        let pictographic = scalars.contains { $0.properties.isEmoji && !$0.isASCII }
        guard pictographic else { return false }
        return scalars.contains { $0.properties.isEmojiPresentation || $0.value == 0xFE0F }
            || scalars.count > 1
    }
}

/// djb2 over the UTF-8 bytes in 32-bit wrapping arithmetic. Shared with Android.
public nonisolated func badgeHash(_ key: String) -> UInt32 {
    var hash: UInt32 = 5381
    for byte in key.utf8 {
        hash = hash &* 33 &+ UInt32(byte)
    }
    return hash
}

/// The palette slot a key starts probing from.
public nonisolated func badgeSlot(for key: String) -> Int {
    Int(badgeHash(key) % UInt32(LetterAccent.allCases.count))
}

/// Automatic badge colours for one scope (saved servers, or one server's projects).
public nonisolated enum BadgeColorAssignment {
    public struct Item: Equatable, Sendable {
        public var key: String
        public var picked: LetterAccent?

        public init(key: String, picked: LetterAccent? = nil) {
            self.key = key
            self.picked = picked
        }
    }

    public struct Result: Equatable, Sendable {
        public var colors: [String: LetterAccent]
        /// The automatic store to persist: keys not in the input are dropped.
        public var nextStored: [String: String]
    }

    /// Picked colours count as used and are kept; stored automatic colours are kept; every other
    /// item starts at its hash slot and moves forward to the least-used colour.
    public static func resolve(_ items: [Item], stored: [String: String]) -> Result {
        let palette = LetterAccent.allCases
        var use = Array(repeating: 0, count: palette.count)
        var colors: [String: LetterAccent] = [:]
        func index(_ accent: LetterAccent) -> Int { palette.firstIndex(of: accent) ?? 0 }

        for item in items {
            guard colors[item.key] == nil, let picked = item.picked else { continue }
            colors[item.key] = picked
            use[index(picked)] += 1
        }
        for item in items where colors[item.key] == nil {
            guard let accent = stored[item.key].flatMap(LetterAccent.init(id:)) else { continue }
            colors[item.key] = accent
            use[index(accent)] += 1
        }
        for item in items where colors[item.key] == nil {
            let start = badgeSlot(for: item.key)
            let least = use.min() ?? 0
            let chosen = (0 ..< palette.count)
                .map { (start + $0) % palette.count }
                .first { use[$0] == least } ?? start
            colors[item.key] = palette[chosen]
            use[chosen] += 1
        }

        var nextStored: [String: String] = [:]
        for item in items {
            if item.picked == nil {
                nextStored[item.key] = colors[item.key]?.id
            } else if let previous = stored[item.key] {
                nextStored[item.key] = previous
            }
        }
        return Result(colors: colors, nextStored: nextStored)
    }
}
