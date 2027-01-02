import SwiftUI

/// For an app that has its own pictures of the library's glyphs: they are drawn in place of the library's lines, whose edges are softened
/// a little differently. The app's picture turns round by itself from right to left, and takes the foreground style.
public struct DSGlyphHook: Equatable, Sendable {
    let id: String
    let picture: @MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> AnyView?
    let inText: (@MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> Image?)?

    /// Two hooks with the same `id` are the same. Nil for a glyph the app has no picture of, which the library then draws.
    /// `inText` is one to put between words, which takes their colour.
    public init(
        id: String, picture: @escaping @MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> AnyView?,
        inText: (@MainActor @Sendable (_ glyph: DSGlyph, _ side: CGFloat) -> Image?)? = nil
    ) {
        self.id = id
        self.picture = picture
        self.inText = inText
    }

    public static func == (lhs: DSGlyphHook, rhs: DSGlyphHook) -> Bool { lhs.id == rhs.id }
}

public extension EnvironmentValues {
    /// Read by every glyph that is not solid.
    @Entry var dsGlyphHook: DSGlyphHook?
}
