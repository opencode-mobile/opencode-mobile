import CoreGraphics
import Testing
@testable import OpenCode_Mobile

struct OpenCodeChipRowsSplitTests {
    @Test func noItemsHasNoRows() {
        #expect(OpenCodeChipRowsSplit.rows(widths: [], rows: 2, spacing: 8).isEmpty)
    }

    @Test func oneItemIsOneRow() {
        #expect(OpenCodeChipRowsSplit.rows(widths: [40], rows: 2, spacing: 8) == [0 ..< 1])
    }

    @Test func balancesTwoRowsInOrder() {
        // 3 | 2 and 2 | 3 both have a 166 pt widest row; a tie keeps the longer first row.
        let rows = OpenCodeChipRowsSplit.rows(widths: [50, 50, 50, 50, 50], rows: 2, spacing: 8)
        #expect(rows == [0 ..< 3, 3 ..< 5])
    }

    @Test func evenCountSplitsInHalf() {
        let rows = OpenCodeChipRowsSplit.rows(widths: [30, 30, 30, 30], rows: 2, spacing: 8)
        #expect(rows == [0 ..< 2, 2 ..< 4])
    }

    @Test func wideItemGetsItsOwnRow() {
        let rows = OpenCodeChipRowsSplit.rows(widths: [300, 20, 20, 20], rows: 2, spacing: 8)
        #expect(rows == [0 ..< 1, 1 ..< 4])
    }

    @Test func coversEveryItemOnce() {
        let widths: [CGFloat] = [36, 120, 80, 70, 64, 96, 40, 72, 60, 90]
        let rows = OpenCodeChipRowsSplit.rows(widths: widths, rows: 2, spacing: 8)
        #expect(rows.count == 2)
        #expect(rows.flatMap { Array($0) } == Array(0 ..< widths.count))
    }

    @Test func threeRows() {
        let rows = OpenCodeChipRowsSplit.rows(widths: [10, 10, 10, 10, 10, 10], rows: 3, spacing: 0)
        #expect(rows == [0 ..< 2, 2 ..< 4, 4 ..< 6])
    }

    @Test func fewerItemsThanRows() {
        let rows = OpenCodeChipRowsSplit.rows(widths: [10, 10], rows: 3, spacing: 0)
        #expect(rows == [0 ..< 1, 1 ..< 2])
    }

    @Test func fittingUsesOneRowWhenItFits() {
        // 100 + 8 + 100 + 8 + 100 = 316
        #expect(OpenCodeChipRowsSplit.fitting(widths: [100, 100, 100], maxRows: 2, spacing: 8, available: 316) == [0 ..< 3])
    }

    @Test func fittingSplitsWhenOneRowOverflows() {
        #expect(OpenCodeChipRowsSplit.fitting(widths: [100, 100, 100], maxRows: 2, spacing: 8, available: 315) == [0 ..< 2, 2 ..< 3])
    }

    @Test func fittingUsesMaxRowsWhenUnknownOrNothingFits() {
        #expect(OpenCodeChipRowsSplit.fitting(widths: [100, 100, 100], maxRows: 2, spacing: 8, available: nil) == [0 ..< 2, 2 ..< 3])
        #expect(OpenCodeChipRowsSplit.fitting(widths: [300, 300, 300, 300], maxRows: 2, spacing: 8, available: 200) == [0 ..< 2, 2 ..< 4])
    }
}
