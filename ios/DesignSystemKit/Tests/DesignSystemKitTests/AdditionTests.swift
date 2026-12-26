import SwiftUI
import Testing
@testable import DesignSystemKit

/// Variants that came with the Hex Code screen.
@MainActor
struct AdditionTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func size(_ view: some View, width: CGFloat? = nil) throws -> CGSize {
        let image = try #require(ImageRenderer(content: view.frame(width: width).environment(\.dsTheme, theme)).cgImage)
        return CGSize(width: image.width, height: image.height)
    }

    @Test func aFloatingButtonThatFillsIsAsTallAsAButton() throws {
        func button(_ width: DSFloatingActionButton.Width) -> DSFloatingActionButton {
            DSFloatingActionButton(.mic, labelContent: "Hold", label: .extended, width: width) {}
        }
        #expect(try size(button(.fill), width: 300) == CGSize(width: 300, height: theme.size.controlLg))
        #expect(try size(button(.hug)).height == theme.size.controlLg + theme.space.sm)
    }

    /// What the others leave, and they keep their own size.
    @Test func itSharesARow() throws {
        let row = HStack(spacing: 8) {
            Color.red.frame(width: 44, height: 44)
            DSFloatingActionButton(.mic, labelContent: "Hold", label: .extended, width: .fill) {}
        }
        #expect(try size(row, width: 300).width == 300)
    }

    @Test func aStatusTakesTheColourOfAStatusLabel() {
        #expect(theme.marker(.neutral) == theme.colors.textMuted)
        #expect(theme.marker(.working) == theme.colors.accentText)
        #expect(theme.marker(.warning) == theme.colors.warning)
    }
}
