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
    static let scooter = DSGlyph.own("app.scooter")
    static let compass = DSGlyph.own("app.compass")

    static func register() {
        do {
            try DSGlyph.register(
                scooter.rawValue,
                paths: ["M3 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M16 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M8 17.5h5a5.5 5.5 0 0 1 4.8-5.4", "M13.5 4.5H16l2.2 10.5"],
                mirrors: true, isSolid: true, filled: [0, 1]
            )
            try DSGlyph.register(compass.rawValue, paths: ["M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z", "M16.5 7.5l-3 6l-6 3l3-6z"], isShape: true)
            try ForumGlyphs.register()
            try MusicGlyphs.register()
        } catch {
            assertionFailure("Playground: \(error)")
        }
    }
}
