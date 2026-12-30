import CoreGraphics
import Testing
@testable import DesignSystemKit

/// Where menus and tooltips go next to their element.
struct OverlayPlacementTests {
    private let area = CGRect(x: 0, y: 0, width: 400, height: 800)
    private let size = CGSize(width: 200, height: 100)

    private func origin(_ anchor: CGRect, edge: DSTooltip.Edge = .below, centered: Bool = false, rtl: Bool = false) -> CGPoint {
        DSAnchoredPlacement(
            edge: edge == .above ? .top : .bottom, alignment: centered ? .center : .start, gap: 4, margin: 16, isRightToLeft: rtl
        ).origin(of: size, anchor: anchor, in: area)
    }

    @Test func startsAtTheLeadingEdgeOfItsElement() {
        let anchor = CGRect(x: 180, y: 100, width: 60, height: 40)
        #expect(origin(anchor) == CGPoint(x: 180, y: 144))
        #expect(origin(anchor, rtl: true) == CGPoint(x: 40, y: 144))
        #expect(origin(anchor, centered: true) == CGPoint(x: 110, y: 144))
    }

    @Test func changesSidesOnlyWhenTheOtherHasRoom() {
        #expect(origin(CGRect(x: 40, y: 740, width: 60, height: 40)).y == 636)
        #expect(origin(CGRect(x: 40, y: 20, width: 60, height: 40), edge: .above).y == 64)
        #expect(origin(CGRect(x: 40, y: 300, width: 60, height: 40), edge: .above).y == 196)
    }

    @Test func staysInsideTheMargins() {
        #expect(origin(CGRect(x: 350, y: 100, width: 40, height: 40)).x == 184)
        #expect(origin(CGRect(x: 0, y: 100, width: 40, height: 40), centered: true).x == 16)
    }
}

/// The colours of the selected item in Tab Bar and Tabs.
struct SelectionColorTests {
    private let theme = DSTheme(style: DSLibrary.shared.style("opencode")!)

    @Test func accentIsReadableOnEveryIndicator() {
        let colors = DSSelectionColors(.accent, theme: theme)
        #expect(colors.line == theme.colors.accentText)
        #expect(colors.pill.background == theme.colors.accentSoft)
        #expect(colors.pill.content == theme.colors.onAccentSoft)
        #expect(colors.block.content == theme.colors.onAccent)
    }

    @Test func textFillsABlockWithTheInverseSurface() {
        let colors = DSSelectionColors(.text, theme: theme)
        #expect(colors.block.background == theme.colors.surfaceInverse)
        #expect(colors.pill.background == theme.colors.surfaceSunken)
        #expect(DSSelectionColors(.primary, theme: theme).block.background == theme.colors.primary)
    }
}
