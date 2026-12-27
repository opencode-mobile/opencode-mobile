import CoreGraphics
import Testing
@testable import DesignSystemKit

struct ChartTests {
    @Test func aGapGivesWayBeforeTheBarsDo() {
        let usual = DSChartRoom(count: 2, width: 100, gap: 10), tight = DSChartRoom(count: 10, width: 40, gap: 10)
        #expect(usual.column == 45)
        #expect(usual.middle(1) == 77.5)
        #expect(tight.gap == 2)
        #expect(tight.column >= tight.gap)
    }

    @Test func labelsThatDoNotFitAreLeftOutButNeverTheChosenOne() {
        let room = DSChartRoom(count: 4, width: 100, gap: 0), widths = [CGFloat](repeating: 30, count: 4)
        // The outer ones move in, so they stay inside the chart.
        #expect(room.labels(widths, chosen: nil, apart: 4) == [nil, 37.5, nil, 85])
        #expect(room.labels(widths, chosen: 0, apart: 4) == [15, nil, 62.5, nil])
        #expect(room.labels([10, 10, 10, 10], chosen: nil, apart: 4).allSatisfy { $0 != nil })
        #expect(DSChartRoom(count: 0, width: 100, gap: 4).labels([], chosen: nil, apart: 4).isEmpty)
    }

    @Test func aSmallShareCanStillBeSeen() {
        #expect(DSShares(values: [98, 1, 1], gap: 0, least: 4).widths(in: 100) == [92, 4, 4])
        #expect(DSShares(values: [1, 1], gap: 10, least: 4).widths(in: 110) == [50, 50])
        #expect(DSShares(values: [0, 0], gap: 0, least: 4).widths(in: 100) == [4, 4])
    }

    /// So a smooth line never goes past a point.
    @Test func aSmoothLineIsFlatAtItsPeaks() {
        func dots(_ values: [CGFloat]) -> [CGPoint] { values.indices.map { CGPoint(x: CGFloat($0), y: values[$0]) } }
        #expect(DSChartLine.slopes(dots([0, 1, 0])) == [0, 0, 0])
        #expect(DSChartLine.slopes(dots([0, 1, 2])) == [0, 1, 0])
        let line = DSChartLine(values: [1, 5, 2, 4], isSmooth: true), rect = CGRect(x: 0, y: 0, width: 90, height: 40)
        #expect(rect.insetBy(dx: -0.01, dy: -0.01).contains(line.path(in: rect).boundingRect))
    }
}
