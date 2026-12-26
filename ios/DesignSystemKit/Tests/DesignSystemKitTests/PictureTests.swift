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

    @MainActor @Test(arguments: DSImage.Ratio.allCases)
    func aPictureThatFailsShowsTheWarningInTheSameFrame(ratio: DSImage.Ratio) throws {
        func image(_ source: DSImageSource, _ placeholder: DSGlyph = .image) throws -> CGImage {
            try picture(DSImage(source, ratio: ratio, placeholder: placeholder), width: 160)
        }
        let loading = try image(.loading), failed = try image(.failed)
        #expect(loading.width == failed.width && loading.height == failed.height)
        #expect(try differ(loading, failed))
        // The placeholder is for loading only.
        #expect(try !differ(failed, image(.failed, .music)))
        #expect(try differ(loading, image(.loading, .music)))
    }

    @Test func anAddressWithoutAPictureFails() async throws {
        #expect(await DSImageFetch.image(at: URL(filePath: "/missing/picture.png")) == nil)
        #expect(await DSImageFetch.image(at: URL(filePath: #filePath)) == nil)
    }

    @Test func everySecondPictureIsMirrored() {
        #expect(DSSamplePicture.allCases.filter(\.isMirrored) == [.two, .four, .six])
        #expect(Set(DSSamplePicture.allCases.map(\.colors.sky)).count == 6)
    }

    @Test func everyPartOfAPictureStaysOnItsGrid() {
        let grid = CGRect(origin: .zero, size: DSSamplePicture.size).insetBy(dx: -0.01, dy: -0.01)
        for picture in DSSamplePicture.allCases {
            #expect(picture.parts.count == 3)
            for part in picture.parts { #expect(grid.contains(part.path.boundingRect), "\(picture)") }
        }
    }

    /// The moon is open to the upper right, and the windows are lit on top of the blocks.
    @Test func theLightHasItsShape() throws {
        let moon = try #require(DSSamplePicture.three.parts.first)
        #expect(moon.color == \.light)
        #expect(moon.path.contains(CGPoint(x: 212, y: 110)))
        #expect(!moon.path.contains(CGPoint(x: 275, y: 70)))
        let windows = try #require(DSSamplePicture.five.parts.last)
        #expect(windows.color == \.light)
        #expect(windows.path.contains(CGPoint(x: 79, y: 189)))
    }
}
