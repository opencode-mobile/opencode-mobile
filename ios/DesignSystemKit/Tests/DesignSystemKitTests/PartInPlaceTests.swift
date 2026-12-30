@testable import DesignSystemKit
import SwiftUI
import Testing

/// What a screen asks of a part because of the place it gives it.
@MainActor struct PartInPlaceTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    @Test func anIconAtTheEndOfARowTakesTheColourOfText() throws {
        func row(_ icon: some View) -> some View { DSListItem("Row", trailing: .control, trailingContent: { icon }) }
        func icon(_ tone: DSIcon.Tone = .default) -> DSIcon { DSIcon(.chevronRight, tone: tone) }
        let usual = try bytes(row(icon())), asText = try bytes(row(icon().dsIconInTextColor()))
        #expect(try usual == bytes(row(icon(.muted))))
        #expect(asText != usual)
        #expect(try bytes(row(icon(.danger).dsIconInTextColor())) == bytes(row(icon(.danger))))
    }

    /// Three times as wide as it is tall, red in its middle third only.
    private func striped(_ fit: DSImage.Fit, _ ratio: DSImage.Ratio = .free) throws -> DSImage {
        let stripes = HStack(spacing: 0) { Color.blue; Color.red; Color.blue }.frame(width: 90, height: 30)
        return try DSImage(.image(Image(decorative: #require(ImageRenderer(content: stripes).cgImage), scale: 1)), fit: fit, ratio: ratio)
    }

    /// A picture that is drawn larger has soft edges.
    private func isAbout(_ one: CGRect, _ two: CGRect) -> Bool {
        abs(one.minX - two.minX) <= 2 && abs(one.maxX - two.maxX) <= 2 && abs(one.minY - two.minY) <= 2 && abs(one.maxY - two.maxY) <= 2
    }

    private var square: DSTheme { theme.overriding("image", ["radius": "none", "stroke": "none"]) }

    @Test(arguments: DSImage.Fit.allCases) func aFreeImageIsAsTallAsItsPicture(fit: DSImage.Fit) throws {
        let own = try picture(striped(fit), width: 180, theme: square)
        #expect(own.height == 60)
        #expect(try isAbout(red(own), CGRect(x: 60, y: 0, width: 60, height: 60)))
    }

    @Test func aFreeImageFillsAPlaceOfASetHeight() throws {
        func drawn(_ fit: DSImage.Fit) throws -> CGRect { try red(picture(striped(fit).frame(height: 90), width: 90, theme: square)) }
        #expect(try isAbout(drawn(.cover), CGRect(x: 0, y: 0, width: 90, height: 90)), "the middle third fills all of it")
        #expect(try drawn(.contain) == CGRect(x: 30, y: 30, width: 30, height: 30), "all of the picture, in the middle")
        // As high as the row it is in.
        let image = try striped(.cover)
        let row = HStack(alignment: .top, spacing: 0) { image.frame(width: 90).frame(maxHeight: .infinity); Color.clear.frame(width: 10, height: 90) }
        #expect(try isAbout(red(picture(row.fixedSize(horizontal: false, vertical: true), width: 100, theme: square)), CGRect(x: 0, y: 0, width: 90, height: 90)))
    }

    @Test func thePictureOfATallerCardKeepsItsHeight() throws {
        let card = try striped(.cover).environment(\.dsIsCardMedia, true)
        #expect(try red(picture(card.frame(height: 90, alignment: .top), width: 90, theme: square)) == CGRect(x: 30, y: 0, width: 30, height: 30))
    }

    private func renderer(_ view: some View) -> ImageRenderer<some View> { ImageRenderer(content: view.environment(\.dsTheme, theme)) }

    private func bytes(_ view: some View) throws -> Data {
        try #require(renderer(view.frame(width: 320)).cgImage?.dataProvider?.data) as Data
    }
}
