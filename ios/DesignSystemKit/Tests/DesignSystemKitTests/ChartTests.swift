import PictureComparison
import SwiftUI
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

/// What a chart draws beside its values: tones, gaps, times that were not measured, and the settings that move the foot and the top.
@MainActor
struct ChartDrawingTests {
    private func theme(_ settings: [String: String] = [:], _ between: [String: Any] = [:], red: DSColorRole...) throws -> DSTheme {
        let base: [String: String] = ["color": "accent", "range": "full", "area": "none", "barWidth": "fill", "baseline": "none", "zero": "line"]
        let theme = try DSTheme(style: testStyle(["components": ["charts": base.merging(settings) { $1 }], "between": ["charts": between]]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    /// On a ground, since a view that draws nothing at all gets the picture that was drawn before it.
    private func ink(_ chart: DSCharts, _ theme: DSTheme) throws -> CGRect { try red(picture(chart.background(.white), width: 100, theme: theme)) }
    private func points(_ values: [Double?]) -> [DSChartPoint] { values.map { DSChartPoint("", value: $0) } }

    @Test func aRangeLeavesRoomAndNeverGoesBelowZero() {
        #expect(DSChartRange.full.ends([4, 8]) == (4, 8))
        #expect(DSChartRange.padded.ends([100, 200]) == (85, 215) && DSChartRange.padded.ends([0.5, 0.6]) == (0, 1.6))
        #expect(DSChartRange.lifted.ends([100, 200]) == (75, 215) && DSChartRange.lifted.ends([1, 9]) == (0, 9 + 8 * 0.15))
        #expect(DSChartRange.lifted.ends([8, 8]) == (0, 10) && DSChartRange.lifted.ends([0]) == (0, 1))
    }

    @Test func aLineEndsBeforeAGapAndBeginsAgain() {
        #expect(DSChartRuns.runs([1, 2, nil, nil, 3, nil, 4, 5]) == [[0, 1], [4], [6, 7]])
        #expect(DSChartRuns.runs([nil]).isEmpty && DSChartRuns.runs([]).isEmpty)
    }

    @Test func markedGapsShowAlsoWithNoValueBetweenThem() throws {
        func gap(_ gaps: DSCharts.Gaps, _ values: [Double?], _ width: String = "step") throws -> CGRect {
            let faint = try theme(["gapWidth": width, "range": "lifted"]), solid = faint.with(colors: faint.colors.replacing([.danger: .red]), wash: nil)
            let one = try picture(DSCharts(points: points(values), gaps: gaps, accessibilityLabel: ""), width: 100, theme: solid)
            let other = try picture(DSCharts(points: points(values), gaps: gaps, accessibilityLabel: ""), width: 100, theme: solid.with(colors: solid.colors.replacing([.danger: .blue]), wash: nil))
            return try differ(one, other) ? CGRect(x: 0, y: 0, width: one.width, height: one.height) : .null
        }
        #expect(try gap(.break, [1, nil, 2]).isNull && gap(.skip, [1, nil, 2]).isNull)
        #expect(try !gap(.mark, [1, nil, 2]).isNull && !gap(.mark, [nil, nil]).isNull)
        #expect(try !gap(.mark, [1, nil, 2], "slot").isNull)
    }

    @Test func aToneTakesThePlaceOfTheColour() throws {
        let theme = try theme(red: .success)
        for kind in [DSCharts.Kind.sparkline, .bar] {
            #expect(try ink(DSCharts(kind, points: points([1, 2]), accessibilityLabel: ""), theme).isNull)
            #expect(try !ink(DSCharts(kind, tone: .success, points: points([1, 2]), accessibilityLabel: ""), theme).isNull)
        }
        let own = [DSChartPoint("", value: 1, tone: .success), DSChartPoint("", value: 1)]
        #expect(try ink(DSCharts(.bar, points: own, accessibilityLabel: ""), theme).maxX <= 50, "of that bar alone")
        #expect(try ink(DSCharts(.strip, points: own, accessibilityLabel: ""), theme).maxX <= 50)
    }

    @Test func barsOfZeroHaveNoHeight() throws {
        let theme = try theme(["restColor": "border"], red: .accent, .accentText, .borderStrong)
        #expect(try ink(DSCharts(.bar, points: points([0, 0]), height: 60, accessibilityLabel: ""), theme).height <= 2)
        let none = try self.theme(["zero": "none"], red: .accent, .accentText, .borderStrong)
        #expect(try ink(DSCharts(.bar, points: points([0, 0]), height: 60, accessibilityLabel: ""), none).isNull)
    }

    @Test func aLineAtTheFootCarriesTheBarsOrLiesUnderThem() throws {
        func bars(_ baseline: String, _ width: String) throws -> CGRect {
            try ink(DSCharts(.bar, points: points([1, 2]), height: 60, accessibilityLabel: ""), theme(["baseline": baseline, "barWidth": width, "color": "accent"], red: .accent))
        }
        for width in ["fill", "share"] {
            #expect(try bars("on", width).maxY == 59 && bars("under", width).maxY == 60 && bars("none", width).maxY == 60, "\(width)")
        }
        #expect(try abs(bars("none", "share").width - 85) <= 2, "70% of each half")
    }

    @Test func theWordsOfTheHighestValueHaveRoomOverTheBars() throws {
        for width in ["fill", "share"] {
            func top(_ high: String) throws -> CGFloat {
                try ink(DSCharts(.bar, points: points([1, 2]), height: 60, highText: high, accessibilityLabel: ""), theme(["barWidth": width], ["highSize": 10], red: .accent)).minY
            }
            #expect(try top("") == 0 && top("2") == 14, "\(width)")
        }
        #expect(try !ink(DSCharts(.bar, points: points([1, 2]), highText: "██", accessibilityLabel: ""), theme(red: .textMuted)).isNull)
    }

    @Test func aChartFillsItsPlace() throws {
        for kind in [DSCharts.Kind.sparkline, .bar, .strip] {
            let chart = DSCharts(kind, points: points([1, 2]), fillsHeight: true, accessibilityLabel: "")
            #expect(try picture(chart.frame(height: 77), width: 100, theme: theme()).height == 77 && picture(DSCharts(kind, points: points([1, 2]), accessibilityLabel: ""), width: 100, theme: theme()).height < 130)
        }
        let labelled = DSCharts(.bar, points: [DSChartPoint("Mon", value: 1)], fillsHeight: true, accessibilityLabel: "")
        #expect(try red(picture(labelled.frame(height: 80), width: 100, theme: theme(red: .accent))).maxY < 70, "its labels have their room")
    }

    @Test func whatWasNotMeasuredIsNoGap() throws {
        let theme = try theme()
        for kind in [DSCharts.Kind.bar, .strip] {
            let gap = DSCharts(kind, points: points([1, nil]), accessibilityLabel: ""), unknown = DSCharts(kind, points: [DSChartPoint("", value: 1), DSChartPoint("", value: nil, isUnknown: true)], accessibilityLabel: "")
            #expect(try differ(picture(gap, width: 100, theme: theme), picture(unknown, width: 100, theme: theme)))
        }
    }

    // MARK: Card

    @Test func aLookOfACardHasPaddingsOfItsOwn() throws {
        func height(_ theme: DSTheme) throws -> Int { try picture(DSCard(content: { Color.clear.frame(width: 40, height: 40) }), width: 100, theme: theme).height }
        #expect(try height(theme().sizing("card", ["padX": 12, "padY": 8])) == height(theme()) - 12, "8 for 14, above and below")
    }
}
