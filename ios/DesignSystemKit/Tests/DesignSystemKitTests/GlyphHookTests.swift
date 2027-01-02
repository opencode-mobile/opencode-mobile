import SwiftUI
import Testing
@testable import DesignSystemKit

/// An app's own pictures in place of the library's glyphs.
@MainActor struct GlyphHookTests {
    private static let hook = DSGlyphHook(id: "test") { glyph, side in glyph == .bell ? AnyView(Color(red: 1, green: 0, blue: 0).frame(width: side, height: side)) : nil }

    private func isRed(_ icon: DSIcon) throws -> Bool {
        let theme = try DSTheme(style: testStyle([:]))
        return try !red(picture(icon.environment(\.dsGlyphHook, Self.hook), width: 60, theme: theme)).isNull
    }

    @Test func aGlyphTheAppHasIsTheAppsPicture() throws { #expect(try isRed(DSIcon(.bell))) }
    @Test func aGlyphItDoesNotHaveIsTheLibrarys() throws { #expect(try !isRed(DSIcon(.check))) }
    @Test func aSolidGlyphIsTheLibrarys() throws { #expect(try !isRed(DSIcon(.bell, fill: .solid))) }
}
