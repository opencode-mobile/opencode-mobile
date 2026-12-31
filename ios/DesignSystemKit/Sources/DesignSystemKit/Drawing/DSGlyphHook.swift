import SwiftUI

/// For an app that has its own pictures of the library's glyphs: they are drawn in place of the library's lines, whose edges are softened
/// a little differently. The app's picture turns round by itself from right to left, and takes the foreground style.
public struct DSGlyphHook: Equatable, Sendable {
    let id: String
    let picture: @MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> AnyView?

    /// Two hooks with the same `id` are the same. Nil for a glyph the app has no picture of, which the library then draws.
    public init(id: String, picture: @escaping @MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> AnyView?) {
        self.id = id
        self.picture = picture
    }

    public static func == (lhs: DSGlyphHook, rhs: DSGlyphHook) -> Bool { lhs.id == rhs.id }
}

public extension EnvironmentValues {
    /// Read by every glyph that is not solid.
    @Entry var dsGlyphHook: DSGlyphHook?
}
