import SwiftUI
import Testing
@testable import DesignSystemKit

/// `accent: iconUnlessNeutral`: a picture only when a notice is not an ordinary one.
@MainActor
struct NoticeIconTests {
    private func drawn(_ tone: DSMessageTone, _ accent: String, emphasis: DSInlineNotice.Emphasis = .soft, glyph: DSGlyph? = nil) throws -> Data {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))).overriding("inlineNotice", ["accent": accent])
        return try #require(picture(DSInlineNotice(body: "Try again.", tone: tone, emphasis: emphasis, glyph: glyph).frame(width: 300), theme: theme).dataProvider?.data) as Data
    }

    @Test(arguments: DSMessageTone.allCases, DSInlineNotice.Emphasis.allCases) func onlyAnOrdinaryNoticeHasNone(tone: DSMessageTone, emphasis: DSInlineNotice.Emphasis) throws {
        let unless = try drawn(tone, "iconUnlessNeutral", emphasis: emphasis)
        #expect(try unless == drawn(tone, tone == .neutral ? "none" : "icon", emphasis: emphasis))
        #expect(try drawn(tone, "icon", emphasis: emphasis) != drawn(tone, "none", emphasis: emphasis))
    }

    @Test func aGlyphOfTheCallerIsAlwaysDrawn() throws {
        #expect(try drawn(.neutral, "iconUnlessNeutral", glyph: .success) == drawn(.neutral, "icon", glyph: .success))
    }
}
