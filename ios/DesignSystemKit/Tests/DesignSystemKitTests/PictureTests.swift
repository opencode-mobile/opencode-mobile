import CoreGraphics
import Foundation
import Testing
@testable import DesignSystemKit

struct PictureTests {
    private struct Glyph: Decodable {
        let id: String
        let solid: Bool
        let filled: [Int]?
    }

    private struct File: Decodable { let glyphs: [Glyph] }

    @Test func onlyGlyphsMarkedSolidCanBeFilled() throws {
        let url = try #require(Bundle.designSystem.url(forResource: "design-system/icons", withExtension: "json"))
        let glyphs = try JSONDecoder().decode(File.self, from: Data(contentsOf: url)).glyphs
        #expect(!glyphs.filter(\.solid).isEmpty)
        for glyph in DSGlyph.allCases {
            let spec = try #require(glyphs.first(where: { $0.id == glyph.rawValue }))
            let drawing = try #require(DSLibrary.shared.glyphs[glyph])
            #expect((drawing.solidPath != nil) == spec.solid, "\(glyph)")
            #expect((spec.filled != nil) == spec.solid, "\(glyph)")
        }
    }

    /// A pin keeps its hole and a home its door, so they still read when filled.
    @Test func aSolidPinKeepsItsHole() throws {
        let pin = try #require(DSLibrary.shared.glyphs[.pin]?.solidPath)
        let box = pin.boundingRect
        #expect(!pin.contains(CGPoint(x: 12, y: 10), eoFill: true))
        #expect(pin.contains(CGPoint(x: 12, y: box.maxY - 3), eoFill: true))
    }

    @Test func aPictureIsFoundByItsName() {
        for (place, picture) in DSSamplePicture.allCases.enumerated() {
            guard case let .sample(found) = DSImageSource("sample:\(place + 1)") else { Issue.record("\(picture)"); continue }
            #expect(found == picture)
        }
        for name in ["sample:0", "sample:7", "sample:", "", "one"] {
            guard case .failed = DSImageSource(name) else { Issue.record("\(name)"); continue }
        }
        guard case .url = DSImageSource("https://example.com/a.png") else { Issue.record("address"); return }
    }

    @Test func everySecondPictureIsMirrored() {
        #expect(DSSamplePicture.allCases.filter(\.isMirrored) == [.two, .four, .six])
        #expect(Set(DSSamplePicture.allCases.map(\.colors.sky)).count == 6)
    }
}
