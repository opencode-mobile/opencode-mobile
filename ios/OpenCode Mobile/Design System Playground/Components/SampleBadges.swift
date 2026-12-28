import DesignSystemKit

/// A dot, a count, a long count and a glyph, for the corner of a part.
@MainActor
enum SampleBadges {
    static let all = [
        DSBadge(accessibilityLabel: "New"), DSBadge(kind: .count, count: 3, accessibilityLabel: "3 new"),
        DSBadge(kind: .count, count: 128, accessibilityLabel: "128 new"), DSBadge(kind: .glyph, tone: .accent, glyph: .plus, accessibilityLabel: "Add yours"),
    ]
}

/// Glyphs the playground brings itself, as an app would.
enum PlaygroundGlyphs {
    static let tent = DSGlyph.own("app.playground.tent")
    static let drop = DSGlyph.own("app.playground.drop")

    static func register() {
        do {
            try DSGlyph.register(tent.rawValue, paths: ["M3 20 12 4l9 16Z", "M12 20l-3 0 3-6 3 6Z"], isSolid: true)
            try DSGlyph.register(drop.rawValue, paths: ["M12 2c4 5 7 8.500 7 12a7 7 0 0 1-14 0c0-3.500 3-7 7-12Z", "M12 10c-2 2.500-3 3.500-3 5a3 3 0 0 0 6 0c0-1.500-1-2.500-3-5Z"], isShape: true)
        } catch {
            assertionFailure("Playground: \(error)")
        }
    }
}
