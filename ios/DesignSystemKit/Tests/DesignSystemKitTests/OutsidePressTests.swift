import CoreGraphics
import Testing
@testable import DesignSystemKit

/// A press that closes an open row of Swipe Actions and does nothing more.
struct OutsidePressTests {
    private let row = CGRect(x: 0, y: 200, width: 402, height: 60)

    private func closes(_ x: CGFloat, _ y: CGFloat, controlsEnd: CGFloat = -.infinity, above: [CGRect] = []) -> Bool {
        DSOutsidePlace.closes(CGPoint(x: x, y: y), row: row, controlsEnd: controlsEnd, above: above)
    }

    @Test func aPressAnywhereElseOnTheScreenClosesIt() {
        #expect(closes(100, 100) && closes(100, 500) && !closes(100, 230))
    }

    @Test func whatIsNoPartOfTheScreenLeavesItOpen() {
        let bubble = CGRect(x: 338, y: 559, width: 48, height: 48)
        #expect(!closes(362, 583, above: [bubble]) && closes(300, 583, above: [bubble]))
        #expect(!closes(100, 40, controlsEnd: 100) && closes(100, 140, controlsEnd: 100))
    }
}
