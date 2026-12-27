import Foundation

/// Everything the bundled spec holds: the catalogue, the styles in display order and the glyphs.
public final class DSLibrary: Sendable {
    public let catalog: DSCatalog
    public let styles: [DSStyle]
    public let defaultStyle: DSStyle
    let glyphs: [DSGlyph: DSGlyphDrawing]

    /// The bundled library. The spec is part of the package, so failing to read it is a build mistake.
    public static let shared: DSLibrary = {
        do { return try load() } catch { fatalError("DesignSystemKit: cannot read the bundled spec: \(error)") }
    }()

    public static func load() throws -> DSLibrary {
        guard let folder = Bundle.module.url(forResource: "design-system", withExtension: nil) else {
            throw CocoaError(.fileNoSuchFile)
        }
        return try DSLibrary(folder: folder)
    }

    init(folder: URL) throws {
        func read<T: Decodable>(_ type: T.Type, _ path: String) throws -> T {
            try JSONDecoder().decode(type, from: Data(contentsOf: folder.appending(path: path)))
        }
        let manifest = try read(Manifest.self, "styles/manifest.json")
        let styles = try manifest.styles.map { try read(DSStyle.self, "styles/\($0).json") }
        guard let defaultStyle = styles.first(where: { $0.id == manifest.default }) ?? styles.first else {
            throw CocoaError(.fileReadCorruptFile)
        }
        var catalog = try read(DSCatalog.self, "catalog.json")
        try catalog.restoreOrder(from: Data(contentsOf: folder.appending(path: "catalog.json")))
        self.catalog = catalog
        self.styles = styles
        self.defaultStyle = defaultStyle
        glyphs = try read(IconFile.self, "icons.json").drawings()
    }

    /// A file of the spec's samples, such as `markdown`. It is for playgrounds and tests.
    public static func sample(_ name: String) throws -> Data {
        guard let file = Bundle.module.url(forResource: "design-system/samples/\(name)", withExtension: "json") else { throw CocoaError(.fileNoSuchFile) }
        return try Data(contentsOf: file)
    }

    public func style(_ id: String) -> DSStyle? { styles.first { $0.id == id } }

    private struct Manifest: Decodable {
        let `default`: String
        let styles: [String]
    }

    private struct IconFile: Decodable {
        struct Entry: Decodable {
            let id: String
            let mirror: Bool?
            let solid: Bool?
            /// Which `paths` a solid icon fills. All of them when the file does not say.
            let filled: [Int]?
            let paths: [String]
        }

        let glyphs: [Entry]

        func drawings() throws -> [DSGlyph: DSGlyphDrawing] {
            var result: [DSGlyph: DSGlyphDrawing] = [:]
            for entry in glyphs {
                guard let glyph = DSGlyph(rawValue: entry.id) else { continue }
                result[glyph] = try DSGlyphDrawing(
                    paths: entry.paths,
                    filled: entry.solid == true ? entry.filled ?? Array(entry.paths.indices) : nil,
                    mirrors: entry.mirror ?? false
                )
            }
            return result
        }
    }
}

extension Bundle {
    /// The package's own bundle. `Bundle.module` in a test target would be the tests' bundle.
    static let designSystem = Bundle.module
}
