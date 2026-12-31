@testable import DesignSystemKit
import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor struct OpenCodeGlyphHookTests {
    @Test func everyIconOfTheAppIsDrawnFromItsOwnPicture() {
        for icon in OpenCodeIcon.allCases { #expect(DSGlyphHook.openCode.picture(icon.libraryGlyph, 20) != nil, "\(icon)") }
    }

    /// Icons on one glyph are drawn as the first of them, so they have to be the same picture.
    @Test func iconsThatShareAGlyphAreOnePicture() throws {
        for (glyph, icons) in Dictionary(grouping: OpenCodeIcon.allCases, by: \.libraryGlyph) where icons.count > 1 {
            let pictures = try icons.map { try #require(UIImage(named: $0.rawValue)?.pngData()) }
            #expect(Set(pictures).count == 1 && Set(icons.map(\.mirrorsInRightToLeft)).count == 1, "\(glyph)")
        }
    }
}
