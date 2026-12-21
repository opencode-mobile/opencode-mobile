import CoreGraphics
import SwiftUI
import Testing
@testable import OpenCode_Mobile

struct OverflowMenuPanelGeometryTests {
    private let panel = CGSize(width: 200, height: 100)
    private let screenWidth: CGFloat = 402

    private func panelFrame(
        anchor: CGRect,
        placement: OverflowMenuPlacement,
        layoutDirection: LayoutDirection
    ) -> CGRect {
        let center = OverflowMenuPanelGeometry.center(
            anchor: anchor,
            panelSize: panel,
            placement: placement,
            layoutDirection: layoutDirection,
            containerWidth: screenWidth
        )
        return CGRect(
            x: center.x - panel.width / 2,
            y: center.y - panel.height / 2,
            width: panel.width,
            height: panel.height
        )
    }

    @Test func plusMenuOpensFromTheLeftEdgeOfItsAnchorLeftToRight() {
        let plus = CGRect(x: 16, y: 600, width: 36, height: 36)
        let frame = panelFrame(anchor: plus, placement: .aboveLeading, layoutDirection: .leftToRight)

        #expect(frame.minX == plus.minX)
        #expect(frame.maxY < plus.minY)
    }

    @Test func plusMenuOpensFromTheRightEdgeOfItsAnchorRightToLeft() {
        let plus = CGRect(x: 350, y: 600, width: 36, height: 36)
        let frame = panelFrame(anchor: plus, placement: .aboveLeading, layoutDirection: .rightToLeft)

        #expect(frame.maxX == plus.maxX)
        #expect(frame.minX >= 0)
    }

    @Test func belowLeadingFollowsTheLayoutDirection() {
        let chip = CGRect(x: 250, y: 100, width: 120, height: 32)

        #expect(panelFrame(anchor: chip, placement: .belowLeading, layoutDirection: .rightToLeft).maxX == chip.maxX)
        #expect(panelFrame(anchor: chip, placement: .belowLeading, layoutDirection: .leftToRight).minX == screenWidth - panel.width)
    }

    @Test func belowTrailingAlignsTheTrailingEdges() {
        let more = CGRect(x: 346, y: 100, width: 40, height: 24)

        let leftToRight = panelFrame(anchor: more, placement: .belowAnchorTrailing, layoutDirection: .leftToRight)
        #expect(leftToRight.maxX == more.maxX)
        #expect(leftToRight.minY == more.maxY + 8)
        let leading = CGRect(x: 16, y: 100, width: 40, height: 24)
        #expect(panelFrame(anchor: leading, placement: .belowAnchorTrailing, layoutDirection: .rightToLeft).minX == leading.minX)
    }

    @Test func belowTrailingOpensAboveWhenItWouldPassTheSafeBottom() {
        let safeBottom = OverflowMenuPanelGeometry.safeBottom(containerHeight: 874, bottomInset: 34)
        func top(_ more: CGRect) -> CGFloat {
            OverflowMenuPanelGeometry.center(
                anchor: more,
                panelSize: panel,
                placement: .belowAnchorTrailing,
                layoutDirection: .leftToRight,
                containerWidth: screenWidth,
                safeBottom: safeBottom
            ).y - panel.height / 2
        }

        let low = CGRect(x: 346, y: 780, width: 40, height: 40)
        #expect(top(low) + panel.height == low.minY - 8)
        // A panel that just fits stays below.
        let fits = CGRect(x: 346, y: safeBottom - 8 - panel.height - 40, width: 40, height: 40)
        #expect(top(fits) == fits.maxY + 8)
        // A panel capped to the room below can measure a fraction over it; it still stays below.
        let capped = CGRect(x: 346, y: safeBottom - 8 - panel.height - 40 + 0.3, width: 40, height: 40)
        #expect(top(capped) == capped.maxY + 8)
        // With no room above either, it stays below and scrolls within its height cap.
        let cramped = CGRect(x: 346, y: 60, width: 40, height: 40)
        let shortBottom: CGFloat = 150
        let crampedCenter = OverflowMenuPanelGeometry.center(
            anchor: cramped,
            panelSize: panel,
            placement: .belowAnchorTrailing,
            layoutDirection: .leftToRight,
            containerWidth: screenWidth,
            safeBottom: shortBottom
        )
        #expect(crampedCenter.y - panel.height / 2 == cramped.maxY + 8)
    }

    @Test func belowTrailingMenuTakesTheRoomierSideOfItsAnchor() {
        let low = CGRect(x: 346, y: 780, width: 40, height: 40)
        let maxHeight = OverflowMenuPanelGeometry.maxHeight(
            anchor: low,
            placement: .belowAnchorTrailing,
            containerHeight: 874,
            topInset: 62,
            bottomInset: 34
        )

        let safeTop: CGFloat = 62
        #expect(low.minY - 8 - maxHeight == safeTop + 8)
    }

    @Test func topBarMenuOpensUnderTheTrailingEnd() {
        let bar = CGRect(x: 0, y: 50, width: screenWidth, height: 56)

        let leftToRight = panelFrame(anchor: bar, placement: .belowTrailing, layoutDirection: .leftToRight)
        #expect(leftToRight.maxX == bar.maxX - 4)
        let rightToLeft = panelFrame(anchor: bar, placement: .belowTrailing, layoutDirection: .rightToLeft)
        #expect(rightToLeft.minX == bar.minX + 4)
        #expect(rightToLeft.minY == bar.maxY + 8)
    }

    @Test func railMenuOpensTowardTheContent() {
        let leftToRightItem = CGRect(x: 350, y: 200, width: 44, height: 44)
        #expect(panelFrame(anchor: leftToRightItem, placement: .besideRailItem, layoutDirection: .leftToRight).maxX == leftToRightItem.minX - 8)

        let rightToLeftItem = CGRect(x: 8, y: 200, width: 44, height: 44)
        #expect(panelFrame(anchor: rightToLeftItem, placement: .besideRailItem, layoutDirection: .rightToLeft).minX == rightToLeftItem.maxX + 8)
    }

    @Test func panelThatWouldHangOffTheScreenIsMovedBack() {
        let plus = CGRect(x: 100, y: 600, width: 36, height: 36)
        let frame = panelFrame(anchor: plus, placement: .aboveLeading, layoutDirection: .rightToLeft)

        #expect(frame.minX == 0)
    }

    @Test func topBarMenuStopsAtTheSafeBottomEdge() {
        // Landscape phone: a 402pt-tall window, top bar ending at 60, 21pt home indicator.
        let anchor = CGRect(x: 0, y: 0, width: 874, height: 60)

        let maxHeight = OverflowMenuPanelGeometry.maxHeight(
            anchor: anchor,
            placement: .belowTrailing,
            containerHeight: 402,
            topInset: 0,
            bottomInset: 21
        )

        let safeBottom: CGFloat = 402 - 21
        #expect(anchor.maxY + 8 + maxHeight == safeBottom - 8)
    }

    @Test func aboveMenuTakesTheRoomierSideOfItsAnchor() {
        let lowAnchor = CGRect(x: 24, y: 700, width: 40, height: 40)

        let maxHeight = OverflowMenuPanelGeometry.maxHeight(
            anchor: lowAnchor,
            placement: .aboveLeading,
            containerHeight: 874,
            topInset: 62,
            bottomInset: 34
        )

        let safeTop: CGFloat = 62
        #expect(lowAnchor.minY - 8 - maxHeight == safeTop + 8)
    }

    @Test func veryShortWindowStillShowsOneRow() {
        let anchor = CGRect(x: 0, y: 0, width: 400, height: 300)

        let maxHeight = OverflowMenuPanelGeometry.maxHeight(
            anchor: anchor,
            placement: .belowTrailing,
            containerHeight: 320,
            topInset: 0,
            bottomInset: 0
        )

        #expect(maxHeight == 48)
    }
}
