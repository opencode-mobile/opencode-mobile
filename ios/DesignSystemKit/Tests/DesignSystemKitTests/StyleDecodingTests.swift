import CoreGraphics
import Foundation
import Testing
@testable import DesignSystemKit

struct StyleDecodingTests {
    private let library = DSLibrary.shared

    @Test func loadsEveryStyleInManifestOrder() throws {
        struct Manifest: Decodable { let styles: [String] }
        let url = try #require(Bundle.designSystem.url(forResource: "design-system/styles/manifest", withExtension: "json"))
        #expect(try library.styles.map(\.id) == JSONDecoder().decode(Manifest.self, from: Data(contentsOf: url)).styles)
        #expect(library.defaultStyle.id == "opencode")
        #expect(library.catalog.components.count > 50)
    }

    @Test func readsTheFieldsOfAStyleFile() throws {
        let style = try testStyle([
            "elevation": ["low": ["x": 3, "y": 3, "blur": 0, "opacity": 1]],
            "typography": ["display": ["case": "upper"]],
            "state": ["press": "sink"],
            "components": ["switch": ["renderer": "test.switch", "newer": 4]],
        ])
        #expect(style.id == "hex")
        #expect(style.themes.count > 1)
        #expect(style.elevation.low == DSElevation(x: 3, y: 3, blur: 0, opacity: 1))
        #expect(style.typography.display.case == .upper)
        #expect(style.state.press == .sink)
        #expect(style.components["switch"]?["renderer"] == "test.switch")
        #expect(style.components["switch"]?["newer"] == nil, "a value that is not a word is skipped")
    }

    @Test func glyphEnumMatchesTheIconFile() throws {
        struct File: Decodable {
            struct Entry: Decodable { let id: String }
            let glyphs: [Entry]
        }
        let url = try #require(Bundle.designSystem.url(forResource: "design-system/icons", withExtension: "json"))
        let ids = try JSONDecoder().decode(File.self, from: Data(contentsOf: url)).glyphs.map(\.id)
        #expect(Set(ids) == Set(DSGlyph.allCases.map(\.rawValue)))
        #expect(library.glyphs.count == ids.count)
    }

    @Test func glyphsStayInsideTheirGrid() {
        for (glyph, drawing) in library.glyphs {
            let bounds = drawing.path.boundingRect
            #expect(CGRect(x: 0, y: 0, width: 24, height: 24).contains(bounds), "\(glyph) draws \(bounds)")
        }
    }

    @Test func parsesCompactArcsAndSmoothCurves() throws {
        let circle = try DSPathParser.path("M3 11a8 8 0 1016 0 8 8 0 10-16 0").boundingRect
        #expect(abs(circle.minY - 3) < 0.05 && abs(circle.maxY - 19) < 0.05)
        let line = try DSPathParser.path("m1-1.5.5.5h2V4").boundingRect
        #expect(line == CGRect(x: 1, y: -1.5, width: 2.5, height: 5.5))
        #expect(throws: DSPathParser.Failure.self) { try DSPathParser.path("M1 1 X4") }
    }

    @Test func readsColoursWithAndWithoutAlpha() throws {
        let scrim = try #require(DSColorValue(hex: "#00000066"))
        #expect(abs(scrim.alpha - 0.4) < 0.001)
        #expect(DSColorValue(hex: "#FF0000")?.red == 1)
        #expect(DSColorValue(hex: "FF0000") == nil)
    }
}
