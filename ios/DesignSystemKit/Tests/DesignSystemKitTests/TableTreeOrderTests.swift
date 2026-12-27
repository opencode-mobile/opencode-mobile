import CoreGraphics
import Testing
@testable import DesignSystemKit

struct TableTests {
    @Test func aColumnOfWordsNarrowsToSixTimesTheTextButNeverInsideAWord() {
        func least(_ natural: CGFloat, word: CGFloat = 50, roomy: Bool = false) -> CGFloat {
            DSTableWidths.least(natural: natural, longestWord: word, pads: 10, textSize: 14, roomy: roomy)
        }
        #expect(least(300) == 94)
        #expect(least(300, roomy: true) == 150)
        #expect(least(60) == 60)
        #expect(least(300, word: 120) == 120)
    }

    @Test func roomGoesToTheColumnsThatCanUseIt() {
        func shared(_ width: CGFloat?) -> [CGFloat] { DSTableWidths.shared(natural: [100, 100], least: [50, 100], width: width) }
        #expect(shared(nil) == [50, 100])
        #expect(shared(120) == [50, 100])
        #expect(shared(175) == [75, 100])
        #expect(shared(400) == [200, 200])
    }

    @Test func aTapOnAHeaderSortsAndTurnsTheOrderRound() {
        let sort = DSTableSort(column: 1)
        #expect(sort.tapping(1) == DSTableSort(column: 1, .descending))
        #expect(sort.tapping(1).tapping(1) == sort)
        #expect(sort.tapping(1).tapping(2) == DSTableSort(column: 2, .ascending))
    }
}

struct TreeTests {
    private let items = [
        DSTreeItem(title: "Alpha", isOpen: true, items: [DSTreeItem(title: "Beta"), DSTreeItem(title: "Gamma", items: [DSTreeItem(title: "Delta", isOpen: true, items: [])])]),
        DSTreeItem(title: "Beta"),
    ]

    @Test func onlyRowsOfOpenBranchesShow() {
        let open = DSTree.open(items), rows = DSTree.rows(items, open: open)
        #expect(rows.map(\.item.title) == ["Alpha", "Beta", "Gamma", "Beta"])
        // The same title twice is two rows.
        #expect(Set(rows.map(\.path)).count == rows.count)
        #expect(DSTree.rows(items, open: open.union([["Alpha", "Gamma"]])).map(\.item.title) == ["Alpha", "Beta", "Gamma", "Delta", "Beta"])
        #expect(DSTree.rows(items, open: []).count == 2)
    }

    @Test func typingGoesToTheNextTitleThatStartsSo() {
        let rows = DSTree.rows(items, open: DSTree.open(items))
        #expect(DSTree.find("b", from: 0, in: rows) == 1)
        #expect(DSTree.find("b", from: 1, in: rows) == 3)
        #expect(DSTree.find("b", from: 3, in: rows) == 1)
        #expect(DSTree.find("be", from: 1, in: rows) == 1)
        #expect(DSTree.find("x", from: 0, in: rows) == nil)
    }
}

struct ReorderTests {
    private let slots = (0 ..< 3).map { CGRect(x: 0, y: CGFloat($0) * 40, width: 100, height: 40) }

    @Test func aRowTakesAPlaceOnceItCoversHalfOfIt() {
        #expect(DSReorder.target(slots, from: 0, shift: 19) == 0)
        #expect(DSReorder.target(slots, from: 0, shift: 21) == 1)
        #expect(DSReorder.target(slots, from: 0, shift: 61) == 2)
        #expect(DSReorder.target(slots, from: 2, shift: -21) == 1)
        #expect(DSReorder.target(slots, from: 1, shift: 0) == 1)
    }

    @Test func itStaysInTheListAndTheOthersMakeRoom() {
        #expect(DSReorder.held(200, slots: slots, from: 0) == 80)
        #expect(DSReorder.held(-10, slots: slots, from: 0) == 0)
        #expect((0 ..< 3).map { DSReorder.shift($0, from: 0, to: 1, height: 40) } == [0, -40, 0])
        #expect((0 ..< 3).map { DSReorder.shift($0, from: 2, to: 0, height: 40) } == [40, 40, 0])
        #expect(DSReorder.landing(slots, from: 0, to: 2) == slots[2])
    }

    @Test func thePageMovesOnlyNearItsEdges() {
        #expect(DSReorder.speed(at: 200, from: 0, to: 400) == 0)
        #expect(DSReorder.speed(at: 0, from: 0, to: 400) == -720)
        #expect(DSReorder.speed(at: 400, from: 0, to: 400) == 720)
    }

    @Test func movingKeepsTheOthersInOrder() {
        #expect(["a", "b", "c"].moving(0, to: 2) == ["b", "c", "a"])
        #expect(["a", "b", "c"].moving(2, to: 0) == ["c", "a", "b"])
    }
}
