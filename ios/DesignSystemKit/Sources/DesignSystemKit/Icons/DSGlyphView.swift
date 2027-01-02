import SwiftUI

/// A glyph's strokes on the 24 unit grid.
struct DSGlyphDrawing: Sendable {
    static let grid: CGFloat = 24

    let path: Path
    /// What a solid icon fills besides its strokes. Nil for a glyph that only reads as an outline.
    let solidPath: Path?
    /// Points the other way in right-to-left layouts.
    private(set) var mirrors: Bool
    /// Made of filled areas: `solidPath` is all of it, and it has no lines.
    let isShape: Bool

    /// `filled` are the places in `paths` of those a solid icon fills.
    init(paths: [String], filled: [Int]?, mirrors: Bool, isShape: Bool = false) throws {
        func joined(_ paths: [String]) throws -> Path {
            var path = Path()
            for data in paths { try path.addPath(DSPathParser.path(data)) }
            return path
        }
        path = try joined(paths)
        solidPath = try filled.map { places in try joined(places.filter(paths.indices.contains).map { paths[$0] }) }
        self.mirrors = mirrors
        self.isShape = isShape
    }

    func mirroring(_ mirrors: Bool) -> DSGlyphDrawing {
        var copy = self
        copy.mirrors = mirrors
        return copy
    }

    /// The glyph with `side` as its height and lines `width` thick on its grid, in the current foreground style.
    @ViewBuilder func view(side: CGFloat, line width: CGFloat, isSolid: Bool) -> some View {
        let scale = side / Self.grid
        let zoom = CGAffineTransform(scaleX: scale, y: scale)
        ZStack {
            if isSolid || isShape, let solidPath { solidPath.applying(zoom).fill(style: FillStyle(eoFill: true)) }
            if !isShape { path.applying(zoom).stroke(style: Self.stroke(width * scale)) }
        }
        .frame(width: side, height: side)
        // SwiftUI mirrors every shape in right-to-left layouts; only marked glyphs may flip.
        .environment(\.layoutDirection, .leftToRight)
        .flipsForRightToLeftLayoutDirection(mirrors)
        .accessibilityHidden(true)
    }

    static func stroke(_ width: CGFloat) -> StrokeStyle { StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round) }
}

/// A glyph in the current foreground colour. Components use it inside themselves; apps use `DSIcon`.
struct DSGlyphView: View {
    let glyph: DSGlyph
    let size: CGFloat
    /// Only glyphs the spec marks as solid can be; the others stay an outline.
    var isSolid = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGlyphHook) private var hook

    var body: some View {
        if !isSolid, let picture = hook?.picture(glyph, size) {
            picture.accessibilityHidden(true)
        } else if let drawing = theme.library.drawing(of: glyph) {
            drawing.view(side: size, line: theme.iconStrokeWidth, isSolid: isSolid)
        } else {
            Color.clear.frame(width: size, height: size).accessibilityHidden(true)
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
        DSLibrary.shared.drawing(of: glyph)?.view(side: side, line: line, isSolid: false)
    }
}

extension DSTheme {
    /// Whether a glyph has a solid drawing that differs from its usual one.
    func changesWhenSolid(_ glyph: DSGlyph) -> Bool { library.drawing(of: glyph).map { $0.solidPath != nil && !$0.isShape } ?? false }

    /// A glyph to put between words. `label` is read for it.
    func glyphImage(_ glyph: DSGlyph, side: CGFloat, color: Color, label: String? = nil) -> Image {
        let scale = side / DSGlyphDrawing.grid
        let drawing = library.drawing(of: glyph)
        let path = (drawing?.isShape == true ? drawing?.solidPath : drawing?.path)?.applying(CGAffineTransform(scaleX: scale, y: scale)) ?? Path()
        return Image(size: CGSize(width: side, height: side), label: label.map { Text(verbatim: $0) }) {
            if drawing?.isShape == true {
                $0.fill(path, with: .color(color), style: FillStyle(eoFill: true))
            } else {
                $0.stroke(path, with: .color(color), style: DSGlyphDrawing.stroke(iconStrokeWidth * scale))
            }
        }
    }
}
