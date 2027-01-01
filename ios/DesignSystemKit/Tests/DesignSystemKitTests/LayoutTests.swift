import SwiftUI
import Testing
@testable import DesignSystemKit

struct LayoutTests {
    private func sizes(_ widths: [CGFloat]) -> [CGSize] { widths.map { CGSize(width: $0, height: 10) } }

    @Test func flowWrapsWhenTheNextItemDoesNotFit() {
        let lines = DSFlow.lines(sizes([40, 40, 40]), width: 90, gap: 10)
        #expect(lines.map(\.items) == [0 ..< 2, 2 ..< 3])
        #expect(lines.map(\.size.width) == [90, 40])
    }

    @Test func flowGivesAnItemWiderThanTheLineItsOwnLine() {
        #expect(DSFlow.lines(sizes([20, 200, 20]), width: 100, gap: 8).map(\.items) == [0 ..< 1, 1 ..< 2, 2 ..< 3])
        #expect(DSFlow.lines([], width: 100, gap: 8).isEmpty)
    }

    @Test func buttonRowSharesOrShrinksTheWidth() {
        #expect(DSButtonRow.widths(natural: [20, 60], room: 100, fills: true) == [50, 50])
        #expect(DSButtonRow.widths(natural: [20, 60], room: 100, fills: false) == [20, 60])
        #expect(DSButtonRow.widths(natural: [50, 150], room: 100, fills: false) == [25, 75])
        #expect(DSButtonRow.widths(natural: [20, 60], room: nil, fills: true) == [60, 60])
        // A longest word is kept whole while there is room for all of them.
        #expect(DSButtonRow.widths(natural: [20, 90], least: [20, 70], room: 100, fills: true) == [30, 70])
        #expect(DSButtonRow.widths(natural: [50, 150], least: [40, 60], room: 100, fills: false) == [40, 60])
        #expect(DSButtonRow.widths(natural: [50, 150], least: [60, 60], room: 100, fills: false) == [25, 75])
    }

    @Test func adaptiveGridFitsColumnsToTheWidth() {
        let grid = DSGridLayout(columns: .adaptive, gap: 10, narrowest: 100)
        #expect(grid.count(width: 50) == 1)
        #expect(grid.count(width: 209) == 1)
        #expect(grid.count(width: 210) == 2)
        #expect(grid.count(width: 320) == 3)
        #expect(DSGridLayout(columns: .three, gap: 10, narrowest: 100).count(width: 50) == 3)
    }

    @Test @MainActor func aGridHasAColumnLessForAWideItem() throws {
        func height(_ columns: DSGridColumns, item: CGFloat) throws -> Int {
            let grid = DSGridLayout(columns: columns, gap: 10, narrowest: 100) { ForEach(0 ..< 6, id: \.self) { _ in Color.red.frame(width: item, height: 20) } }
            return try picture(grid, width: 320).height
        }
        #expect(try height(.three, item: 100) == 50)
        #expect(try height(.three, item: 120) == 80)
        #expect(try height(.two, item: 160) == 170)
    }

    @Test @MainActor func aGridOfTilesHasAColumnLessForALongWord() throws {
        func rows(_ word: String, _ tile: @escaping (String) -> some View) throws -> Int {
            func height(_ count: Int) throws -> Int { try picture(DSGrid { ForEach(0 ..< count, id: \.self) { _ in tile(word) } }, width: 240).height }
            // Two in a grid of two columns are as tall as one, unless there is one column.
            return try height(2) > height(1) + 20 ? 2 : 1
        }
        let long = "Weekendausflugsplan"
        for word in ["Walk", long] {
            #expect(try rows(word) { DSActionTile(.heart, label: $0, layout: .inline) {} } == (word == long ? 2 : 1))
            #expect(try rows(word) { DSActionTile(.heart, source: .sample(.one), label: $0, layout: .inline) {} } == (word == long ? 2 : 1))
            #expect(try rows(word) { DSMediaTile(.sample(.one), title: $0) {} } == (word == long ? 2 : 1))
        }
    }

    @Test func joinedBoxIsSquareOnlyAlongTheJoinedEdge() {
        let rect = CGRect(x: 0, y: 0, width: 100, height: 40)
        let path = DSBoxShape(radius: 999, squareEdges: .trailing).path(in: rect)
        #expect(!path.contains(CGPoint(x: 1, y: 1)))
        #expect(!path.contains(CGPoint(x: 1, y: 39)))
        #expect(path.contains(CGPoint(x: 99, y: 1)))
        #expect(path.contains(CGPoint(x: 99, y: 39)))
    }

    @Test func pillHasRoundEnds() {
        let size = CGSize(width: 100, height: 40)
        let rect = CGRect(origin: .zero, size: size)
        #expect(dsShape(999).path(in: rect) == Capsule(style: .circular).path(in: rect))
        #expect(dsCornerStyle(20, in: size) == .circular)
        #expect(dsCornerStyle(12, in: size) == .continuous)
    }

    /// No shipped style asks for it, so this is what keeps `corners: system` drawn.
    @Test func aStyleCanAskForTheSystemsOwnCorners() throws {
        #expect(DSLibrary.shared.styles.allSatisfy { !$0.hasSystemCorners })
        let system = try DSTheme(style: testStyle(["platforms": ["ios": ["corners": "system"]]])), usual = try DSTheme(style: testStyle([:]))
        let pill = CGRect(x: 0, y: 0, width: 100, height: 40), square = CGRect(x: 0, y: 0, width: 40, height: 40), box = DSBoxShape(radius: 999)
        #expect(box.like(system).path(in: pill) == RoundedRectangle(cornerRadius: 20, style: .continuous).path(in: pill))
        #expect(box.like(usual).path(in: pill) == RoundedRectangle(cornerRadius: 20, style: .circular).path(in: pill))
        #expect(box.like(system).path(in: pill) != box.like(usual).path(in: pill))
        // What is a circle stays one, and a corner with room has the same shape either way.
        #expect(box.like(system).path(in: square) == box.like(usual).path(in: square))
        #expect(DSBoxShape(radius: 10).like(system).path(in: pill) == DSBoxShape(radius: 10).like(usual).path(in: pill))
    }
}
