import SwiftUI
import Testing
@testable import DesignSystemKit

/// The parts of the fill table that depend on the tone, the stroke or the style.
struct FillTests {
    private let opencode = DSTheme(style: DSLibrary.shared.style("opencode")!)
    /// Borders solid fills in `borderStrong` and has an accent that is too dark for text on its page.
    private let bordered: DSTheme

    init() throws {
        bordered = try DSTheme(style: testStyle(["state": ["solidBorder": "border"]]), dark: true)
    }

    @Test func solidBorderFollowsTheStyle() {
        #expect(opencode.fill(.solid, tone: .danger, stroke: 1).border == opencode.colors.danger)
        #expect(bordered.fill(.solid, tone: .danger, stroke: 1).border == bordered.colors.borderStrong)
        #expect(bordered.fill(.solid, tone: .danger).border == nil)
    }

    @Test func outlineIsAtLeastThinAndReadable() {
        let accent = bordered.fill(.outline, tone: .accent)
        #expect(bordered.colors.accentText != bordered.colors.accent)
        #expect(accent.borderWidth == bordered.stroke.thin)
        #expect(accent.content == bordered.colors.accentText)
        #expect(accent.background == nil)
        #expect(bordered.fill(.outline).border == bordered.colors.borderStrong)
    }

    @Test func onlyFilledBoxesHaveAShadow() {
        #expect(DSBox(bordered.fill(.surface), radius: 0, elevation: bordered.elevation.low).elevation == bordered.elevation.low)
        #expect(DSBox(bordered.fill(.ghost), radius: 0, elevation: bordered.elevation.low).elevation.isNone)
    }

    @Test func accentAsAContentColourIsAccentText() {
        let link = bordered.overriding("link", ["color": "accent"]).component("link")
        #expect(link.color("color") == bordered.colors.accentText)
        let fab = bordered.overriding("fab", ["color": "accent"]).component("fab")
        #expect(fab.color("color") == bordered.colors.accent)
    }
}
