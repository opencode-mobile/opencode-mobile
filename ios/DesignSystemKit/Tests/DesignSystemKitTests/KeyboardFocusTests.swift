import CoreGraphics
import Testing
@testable import DesignSystemKit

struct KeyboardFocusTests {
    @Test func whatIsInViewDoesNotMoveAndTheRestMovesJustEnough() {
        func missing(_ from: CGFloat, _ to: CGFloat) -> CGFloat { DSFocusRoom.missing(from, to, low: 100, high: 300) }
        #expect(missing(120, 200) == 0)
        #expect(missing(80, 120) == -20)
        #expect(missing(280, 330) == 30)
    }

    @Test func whatIsLargerThanTheRoomFillsItFromItsStart() {
        func missing(_ from: CGFloat, _ to: CGFloat) -> CGFloat { DSFocusRoom.missing(from, to, low: 100, high: 300) }
        #expect(missing(150, 500) == 50)
        #expect(missing(50, 500) == 0)
        #expect(missing(-100, 250) == -50)
    }

    @Test func theRingGetsRoomWhereThereIsAny() {
        #expect(DSFocusRoom.missing(100, 150, low: 100, high: 300, ring: 4) == -4)
        #expect(DSFocusRoom.missing(100, 296, low: 100, high: 300, ring: 4) == -2)
        #expect(DSFocusRoom.missing(100, 300, low: 100, high: 300, ring: 4) == 0)
    }

    @Test func whatLiesOverAScrollAreaIsItsEdgeForWhatIsUnderIt() {
        let room = CGRect(x: 0, y: 0, width: 300, height: 600), button = CGRect(x: 200, y: 500, width: 80, height: 60)
        #expect(DSFocusRoom.clear(room, of: button, for: CGRect(x: 0, y: 480, width: 300, height: 50)).maxY == 500)
        // One beside the button is in sight there.
        #expect(DSFocusRoom.clear(room, of: button, for: CGRect(x: 0, y: 480, width: 150, height: 50)) == room)
        #expect(DSFocusRoom.clear(room, of: CGRect(x: 0, y: 0, width: 300, height: 40), for: room).minY == 40)
        #expect(DSFocusRoom.clear(room, of: CGRect(x: 0, y: 700, width: 300, height: 40), for: room) == room)
    }

    @Test func allOfAnOverlayScrollsWhenItsFixedPartsLeaveTooLittle() {
        func rolls(_ room: CGFloat, fixed: CGFloat = 300, content: CGFloat = 200) -> Bool { DSOverlayRoom.rolls(room: room, fixed: fixed, content: content, touch: 44) }
        #expect(rolls(380))
        #expect(!rolls(388))
        #expect(!rolls(380, content: 60))
        #expect(!rolls(0))
    }

    @Test func theWordsBeforeAControlOutOfSightAreAStop() {
        #expect(DSOverlayRoom.words(before: 400 ... 444, content: 500, room: 300) == 400)
        #expect(DSOverlayRoom.words(before: nil, content: 500, room: 300) == 500)
        #expect(DSOverlayRoom.words(before: 200 ... 244, content: 500, room: 300) == 0)
        #expect(DSOverlayRoom.words(before: nil, content: 300, room: 300) == 0)
    }

    @Test func aFirstColumnStaysOnlyWhileItLeavesRoomBesideIt() {
        #expect(DSTableWidths.firstStays(130, in: 290, textSize: 20))
        #expect(!DSTableWidths.firstStays(131, in: 290, textSize: 20))
    }

    @Test func theLastPlaceForTheKeysEndsWhereTheTableDoes() {
        #expect(DSTableWidths.places(content: 302, width: 286, stride: 88) == [88, 214])
        #expect(DSTableWidths.places(content: 640, width: 286, stride: 88) == [88, 88, 88, 88, 88, 200])
        #expect(DSTableWidths.places(content: 286, width: 286, stride: 88) == [286])
    }

    @Test func theNumbersOfAMonthStopAtTheirColumn() {
        #expect(DSMonthFit.scale(number: 20, column: 41, pad: 4) == 1)
        #expect(DSMonthFit.scale(number: 66, column: 41, pad: 4) == 0.5)
        #expect(DSMonthFit.scale(number: 0, column: 41, pad: 4) == 1)
        #expect(DSMonthFit.scale(number: 20, column: 0, pad: 4) == 1)
    }

    @Test func aTallBadgeMovesTheIconDownAndAMuchLargerOneStandsBeside() {
        let badge = DSCornerBadge(icon: 20, above: 8, beside: 2, gap: 2)
        #expect(badge.place(CGSize(width: 18, height: 18), in: 68) == (0, 15))
        #expect(badge.place(CGSize(width: 20, height: 28), in: 68) == (8, 15))
        #expect(badge.place(CGSize(width: 20, height: 40), in: 92) == (20, 22))
        // Not past the side of its item.
        #expect(badge.place(CGSize(width: 40, height: 40), in: 68).start == 6)
    }

    @Test func theKeysBringACarouselToTheNearestRestThatShowsAllOfAnItem() {
        func rest(_ page: ClosedRange<CGFloat>, at offset: CGFloat) -> CGFloat? {
            DSFocusRoom.rest(for: page, at: offset, width: 300, rests: [0, 210, 420, 540])
        }
        #expect(rest(210 ... 410, at: 200) == nil)
        #expect(rest(210 ... 410, at: 0) == 210)
        #expect(rest(210 ... 410, at: 540) == 210)
        #expect(rest(630 ... 830, at: 210) == 540)
        #expect(rest(0 ... 400, at: 210) == nil)
    }

    @Test func aScreenIsReadPartByPartAndAPageLineByLine() {
        let rail = CGRect(x: 0, y: 0, width: 80, height: 600), bar = CGRect(x: 80, y: 0, width: 400, height: 50), page = CGRect(x: 80, y: 50, width: 400, height: 550)
        #expect(DSReadingOrder.of([page, bar, rail]) == [2, 1, 0])
        #expect(DSReadingOrder.of([rail, bar, page], isRightToLeft: true) == [1, 2, 0])
        let cells = [CGRect(x: 0, y: 0, width: 90, height: 40), CGRect(x: 0, y: 50, width: 90, height: 40), CGRect(x: 100, y: 0, width: 90, height: 40), CGRect(x: 100, y: 50, width: 90, height: 40)]
        #expect(DSReadingOrder.of(cells, isSidewaysFirst: false) == [0, 2, 1, 3])
        #expect(DSReadingOrder.of(cells, isSidewaysFirst: true) == [0, 1, 2, 3])
        // A button that floats over the page.
        #expect(DSReadingOrder.of([CGRect(x: 0, y: 0, width: 300, height: 600), CGRect(x: 200, y: 500, width: 80, height: 60)]) == [0, 1])
    }

    @Test func focusGoesToTheNextControlOrTheOneBeforeAtTheEnd() {
        #expect(DSReadingOrder.next(before: 2, count: 6) == 3)
        #expect(DSReadingOrder.next(before: 5, count: 6) == 5)
        #expect(DSReadingOrder.next(before: nil, count: 6) == 0)
        #expect(DSReadingOrder.next(before: nil, count: 0) == nil)
    }
}
