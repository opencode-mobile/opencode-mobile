import Foundation
import Testing
@testable import DesignSystemKit

/// Where a finger lets go, and what comes of it.
struct GestureTests {
    // MARK: Swipe Actions

    private func swipe(to x: CGFloat, from start: CGFloat = 0, speed: CGFloat = 100, isFull: Bool = false) -> DSSwipe.End {
        DSSwipe.end(at: x, from: start, room: 160, width: 400, speed: speed, isFull: isFull)
    }

    @Test func aRowOpensPastHalfItsActions() {
        #expect(swipe(to: 80) == .close)
        #expect(swipe(to: 81) == .open)
        #expect(swipe(to: -81) == .open)
    }

    @Test func aQuickSwipeOpensOrClosesFromAnywhere() {
        #expect(swipe(to: 30, speed: 500) == .close)
        #expect(swipe(to: 30, speed: 501) == .open)
        // Back towards its place, an open row.
        #expect(swipe(to: 130, from: 160, speed: 100) == .open)
        #expect(swipe(to: 130, from: 160, speed: 501) == .close)
        #expect(swipe(to: 70, from: 160) == .close)
    }

    @Test func anOpenRowGoesThroughClosedToTheOtherSide() {
        for side: CGFloat in [1, -1] {
            #expect(swipe(to: -20 * side, from: 160 * side, speed: 501) == .open)
            #expect(swipe(to: -20 * side, from: 160 * side, speed: 100) == .close)
            #expect(swipe(to: -81 * side, from: 160 * side, speed: 100) == .open)
        }
    }

    @Test func onlyAFullSwipePastSixtyPercentActs() {
        #expect(swipe(to: 241) == .open)
        #expect(swipe(to: 240, isFull: true) == .open)
        #expect(swipe(to: 241, isFull: true) == .commit)
        #expect(swipe(to: -241, isFull: true) == .commit)
    }

    @Test func aRowResistsPastItsActions() {
        #expect(DSSwipe.resisted(100, past: 160) == 100)
        #expect(DSSwipe.resisted(200, past: 160) == 165)
        #expect(DSSwipe.resisted(-80, past: 0) == -10)
        #expect(DSSwipe.resisted(200, past: 160, share: 0.5) == 180)
    }

    /// `letGo: projected`: the speed does not count, and where the row would have come to rest does.
    @Test func aRowOpensWhereItWouldComeToRest() {
        func end(at x: CGFloat, further: CGFloat, speed: CGFloat = 100) -> DSSwipe.End {
            DSSwipe.end(at: x, from: 0, room: 160, width: 400, speed: speed, isFull: false, further: further, flingAt: 1.5)
        }
        #expect(end(at: 81, further: 0) == .open)
        #expect(end(at: 30, further: 200, speed: 900) == .close)
        #expect(end(at: 30, further: 211) == .open)
        #expect(end(at: -30, further: -211) == .open)
        #expect(end(at: -30, further: 211) == .close)
    }

    // MARK: Pull to Refresh

    @Test func aPullGetsHarderAndNeverPassesItsEnd() {
        #expect(DSPull.length(after: 4) == 0)
        let lengths = [20, 60, 120, 240, 2000].map { DSPull.length(after: $0) }
        #expect(zip(lengths, lengths.dropFirst()).allSatisfy { $0 < $1 })
        #expect(lengths.allSatisfy { $0 <= DSPull.longest })
        #expect(lengths[2] >= DSPull.arm)
    }

    // MARK: Image Viewer

    /// A wide picture, fitted to a tall screen.
    private let frame = DSViewerZoom.Frame(screen: CGSize(width: 400, height: 800), picture: CGSize(width: 400, height: 300))

    @Test func zoomStaysBetweenWholeAndFourTimes() {
        #expect(DSViewerZoom().zoomed(by: 0.2, about: .zero, in: frame) == DSViewerZoom())
        #expect(DSViewerZoom().zoomed(by: 9, about: .zero, in: frame).scale == 4)
    }

    @Test func zoomKeepsWhatIsUnderTheFinger() {
        let zoom = DSViewerZoom().zoomed(by: 4, about: CGPoint(x: 100, y: 0), in: frame)
        // The point stays where it was: 100 from the middle, both before and after.
        #expect(zoom.offset.width + 100 * zoom.scale == 100)
    }

    @Test func aPictureMovesNoFurtherThanItsEdges() {
        let zoom = DSViewerZoom(scale: 2)
        #expect(zoom.moved(to: CGSize(width: 900, height: 0), in: frame).offset == CGSize(width: 200, height: 0))
        // Twice as tall it is still lower than the screen, and stays in the middle.
        #expect(zoom.moved(to: CGSize(width: 0, height: -500), in: frame).offset == .zero)
        #expect(DSViewerZoom(scale: 4).moved(to: CGSize(width: 0, height: -500), in: frame).offset == CGSize(width: 0, height: -200))
    }

    // MARK: Picker

    @Test func aWheelPassesOverWhatCannotBeChosen() {
        let enabled = [false, true, false, false, true, false]
        #expect(DSPickerTurn.next(from: 1, by: 1, in: enabled) == 4)
        #expect(DSPickerTurn.next(from: 4, by: -1, in: enabled) == 1)
        // Nothing there: it stays, or goes back to what was chosen.
        #expect(DSPickerTurn.next(from: 4, by: 1, in: enabled) == 4)
        #expect(DSPickerTurn.next(from: 5, by: 1, in: enabled, otherwise: 1) == 1)
        #expect(DSPickerTurn.nearest(to: 0, by: 1, in: enabled) == 1)
        #expect(DSPickerTurn.nearest(to: 0, by: 1, in: [false, false]) == nil)
    }

    @Test func theArrowsChooseInAListAndPassOverWhatCannotBeChosen() {
        let enabled = [false, true, false, true, false]
        #expect(DSPickerTurn.choice(.downArrow, from: 1, in: enabled) == 3)
        #expect(DSPickerTurn.choice(.upArrow, from: 3, in: enabled) == 1)
        // Past the ends the key is not the list's.
        #expect(DSPickerTurn.choice(.downArrow, from: 3, in: enabled) == nil)
        #expect(DSPickerTurn.choice(.upArrow, from: 1, in: enabled) == nil)
        #expect(DSPickerTurn.choice(.home, from: 3, in: enabled) == 1)
        #expect(DSPickerTurn.choice(.end, from: 1, in: enabled) == 3)
        #expect(DSPickerTurn.choice(.space, from: 1, in: enabled) == 1)
        #expect(DSPickerTurn.choice(.space, from: 0, in: enabled) == nil)
    }

    @Test func aPageIsThreeOptionsOrOneWithoutArrows() {
        let enabled = [true, true, false, true, true, false]
        #expect(DSPickerTurn.page(from: 0, by: 1, in: enabled, keepsArrows: true) == 3)
        #expect(DSPickerTurn.page(from: 3, by: 1, in: enabled, keepsArrows: true) == 4)
        #expect(DSPickerTurn.page(from: 4, by: -1, in: enabled, keepsArrows: true) == 1)
        // One at a time it passes over what cannot be chosen, and stays at the end.
        #expect(DSPickerTurn.page(from: 1, by: 1, in: enabled, keepsArrows: false) == 3)
        #expect(DSPickerTurn.page(from: 3, by: -1, in: enabled, keepsArrows: false) == 1)
        #expect(DSPickerTurn.page(from: 4, by: 1, in: enabled, keepsArrows: false) == 4)
    }

    @Test func aLineMayEndBetweenWords() {
        #expect("Plenty of stops".dsUnbrokenParts == ["Plenty", "of", "stops"])
        #expect("EUR".dsUnbrokenParts == ["EUR"])
        #expect("歩く道".dsUnbrokenParts.count > 1)
        #expect("".dsUnbrokenParts.isEmpty)
    }
}
