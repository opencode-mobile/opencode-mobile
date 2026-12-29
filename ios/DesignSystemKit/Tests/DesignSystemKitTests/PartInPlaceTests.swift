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

    @Test func anImageFillsThePlaceItIsGiven() throws {
        let image = DSImage(.image(Image(systemName: "square")), ratio: .square, accessibilityLabel: "Square")
        func height(_ view: some View) throws -> Int {
            try #require(renderer(view.frame(width: 100).frame(minHeight: 160, maxHeight: .infinity).fixedSize(horizontal: false, vertical: true)).cgImage).height
        }
        func column(_ view: some View) throws -> Data { try bytes(view.frame(width: 100, height: 160)) }
        #expect(try height(image.dsImageFillsPlace()) == 160)
        #expect(try column(image) != column(image.dsImageFillsPlace()))
        #expect(try column(image.dsImageFillsPlace()) == column(DSImage(.image(Image(systemName: "square")), ratio: .wide, accessibilityLabel: "Square").dsImageFillsPlace()))
    }

    private func renderer(_ view: some View) -> ImageRenderer<some View> { ImageRenderer(content: view.environment(\.dsTheme, theme)) }

    private func bytes(_ view: some View) throws -> Data {
        try #require(renderer(view.frame(width: 320)).cgImage?.dataProvider?.data) as Data
    }
}
