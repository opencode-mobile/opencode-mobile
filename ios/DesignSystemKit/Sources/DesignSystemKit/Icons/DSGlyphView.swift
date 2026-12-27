import SwiftUI

/// A glyph's strokes on the 24 unit grid.
struct DSGlyphDrawing: Sendable {
    static let grid: CGFloat = 24

    let path: Path
    /// What a solid icon fills besides its strokes. Nil for a glyph that only reads as an outline.
    let solidPath: Path?
    /// Points the other way in right-to-left layouts.
    let mirrors: Bool

    /// `filled` are the places in `paths` of those a solid icon fills.
    init(paths: [String], filled: [Int]?, mirrors: Bool) throws {
        func joined(_ paths: [String]) throws -> Path {
            var path = Path()
            for data in paths { try path.addPath(DSPathParser.path(data)) }
            return path
        }
        path = try joined(paths)
        solidPath = try filled.map { places in try joined(places.filter(paths.indices.contains).map { paths[$0] }) }
        self.mirrors = mirrors
    }
}

/// A glyph in the current foreground colour. Components use it inside themselves; apps use `DSIcon`.
struct DSGlyphView: View {
    let glyph: DSGlyph
    let size: CGFloat
    /// Only glyphs the spec marks as solid can be; the others stay an outline.
    var isSolid = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        if let drawing = theme.library.glyphs[glyph] {
            let scale = size / DSGlyphDrawing.grid
            let zoom = CGAffineTransform(scaleX: scale, y: scale)
            drawing.path
                .applying(zoom)
                .stroke(style: StrokeStyle(lineWidth: theme.iconStrokeWidth * scale, lineCap: .round, lineJoin: .round))
                .background {
                    if isSolid, let solid = drawing.solidPath { solid.applying(zoom).fill(style: FillStyle(eoFill: true)) }
                }
                .frame(width: size, height: size)
                // SwiftUI mirrors every shape in right-to-left layouts; only marked glyphs may flip.
                .environment(\.layoutDirection, .leftToRight)
                .flipsForRightToLeftLayoutDirection(drawing.mirrors)
                .accessibilityHidden(true)
        }
    }
}

/// A glyph that looks the same in every style, in the current foreground style. It is for what stands beside the library, such
/// as the playground's own controls; apps use `DSIcon`.
public struct DSPlainGlyph: View {
    private let glyph: DSGlyph
    private let side, line: CGFloat

    public init(_ glyph: DSGlyph, side: CGFloat, line: CGFloat) {
        self.glyph = glyph
        self.side = side
        self.line = line
    }

    public var body: some View {
        if let drawing = DSLibrary.shared.glyphs[glyph] {
            let scale = side / DSGlyphDrawing.grid
            drawing.path
                .applying(CGAffineTransform(scaleX: scale, y: scale))
                .stroke(style: StrokeStyle(lineWidth: line, lineCap: .round, lineJoin: .round))
                .frame(width: side, height: side)
                .environment(\.layoutDirection, .leftToRight)
                .flipsForRightToLeftLayoutDirection(drawing.mirrors)
                .accessibilityHidden(true)
        }
    }
}

extension DSTheme {
    /// A glyph to put between words. `label` is read for it.
    func glyphImage(_ glyph: DSGlyph, side: CGFloat, color: Color, label: String? = nil) -> Image {
        let scale = side / DSGlyphDrawing.grid
        let path = library.glyphs[glyph]?.path.applying(CGAffineTransform(scaleX: scale, y: scale)) ?? Path()
        let stroke = StrokeStyle(lineWidth: iconStrokeWidth * scale, lineCap: .round, lineJoin: .round)
        return Image(size: CGSize(width: side, height: side), label: label.map { Text(verbatim: $0) }) { $0.stroke(path, with: .color(color), style: stroke) }
    }
}
