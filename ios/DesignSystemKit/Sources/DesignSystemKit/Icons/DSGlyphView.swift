import SwiftUI

/// A glyph's strokes on the 24 unit grid.
struct DSGlyphDrawing: Sendable {
    static let grid: CGFloat = 24

    let path: Path
    /// Points the other way in right-to-left layouts.
    let mirrors: Bool

    init(paths: [String], mirrors: Bool) throws {
        var path = Path()
        for data in paths { try path.addPath(DSPathParser.path(data)) }
        self.path = path
        self.mirrors = mirrors
    }
}

/// A glyph in the current foreground colour. Components use it inside themselves; apps use `DSIcon`.
struct DSGlyphView: View {
    let glyph: DSGlyph
    let size: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        if let drawing = theme.library.glyphs[glyph] {
            let scale = size / DSGlyphDrawing.grid
            drawing.path
                .applying(CGAffineTransform(scaleX: scale, y: scale))
                .stroke(style: StrokeStyle(lineWidth: theme.iconStrokeWidth * scale, lineCap: .round, lineJoin: .round))
                .frame(width: size, height: size)
                // SwiftUI mirrors every shape in right-to-left layouts; only marked glyphs may flip.
                .environment(\.layoutDirection, .leftToRight)
                .flipsForRightToLeftLayoutDirection(drawing.mirrors)
                .accessibilityHidden(true)
        }
    }
}
