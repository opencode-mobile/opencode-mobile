import SwiftUI
import Testing
@testable import DesignSystemKit

/// The parts of the fill table that depend on the tone, the stroke or the style.
struct FillTests {
    private let opencode = DSTheme(style: DSLibrary.shared.style("opencode")!)
    private let slab = DSTheme(style: DSLibrary.shared.style("slab")!)

    @Test func solidBorderFollowsTheStyle() {
        #expect(opencode.fill(.solid, tone: .danger, stroke: 1).border == opencode.colors.danger)
        #expect(slab.fill(.solid, tone: .danger, stroke: 1).border == slab.colors.borderStrong)
        #expect(slab.fill(.solid, tone: .danger).border == nil)
    }

    @Test func outlineIsAtLeastThinAndReadable() {
        let accent = slab.fill(.outline, tone: .accent)
        #expect(accent.borderWidth == slab.stroke.thin)
        #expect(accent.content == slab.colors.accentText)
        #expect(accent.background == nil)
        #expect(slab.fill(.outline).border == slab.colors.borderStrong)
    }

    @Test func onlyFilledBoxesHaveAShadow() {
        #expect(DSBox(slab.fill(.surface), radius: 0, elevation: slab.elevation.low).elevation == slab.elevation.low)
        #expect(DSBox(slab.fill(.ghost), radius: 0, elevation: slab.elevation.low).elevation.isNone)
    }

    @Test func accentAsAContentColourIsAccentText() {
        let link = slab.overriding("link", ["color": "accent"]).component("link")
        #expect(link.color("color") == slab.colors.accentText)
        let fab = slab.overriding("fab", ["color": "accent"]).component("fab")
        #expect(fab.color("color") == slab.colors.accent)
    }
}
