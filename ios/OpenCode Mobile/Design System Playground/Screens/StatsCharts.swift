import DesignSystemKit
import SwiftUI

/// The tiles and the four charts of a period.
struct StatsCharts: View {
    let numbers: StatsPeriod.Numbers

    var body: some View {
        DSGrid {
            ForEach(numbers.tiles, id: \.label) { tile in
                DSStatTile(
                    value: tile.value, label: tile.label, trend: tile.change == 0 ? .none : tile.change > 0 ? .up : .down,
                    delta: tile.change == 0 ? nil : tile.change > 0 ? "+\(tile.change)%" : "\(tile.change)%",
                    deltaAccessibilityLabel: tile.change > 0 ? "Up \(tile.change)%" : "Down \(-tile.change)%"
                )
            }
        }
        card(numbers.distance, .bar, showsValue: true)
        card(numbers.climb, .sparkline)
        card(numbers.speed, .band)
        card(numbers.ground, .proportion)
    }

    private func card(_ chart: StatsPeriod.Chart, _ kind: DSCharts.Kind, showsValue: Bool = false) -> some View {
        DSCard(chart.title, content: {
            DSCharts(
                kind, points: chart.points, chosen: chart.chosen, showsValue: showsValue, highText: chart.high, lowText: chart.low,
                accessibilityLabel: chart.title, summary: chart.summary, emptyText: "No walks yet"
            )
        })
    }
}

/// What the `stats` screen shows for a week, a month and a year. Today is a Saturday in June, so later points have no value.
enum StatsPeriod: String, CaseIterable {
    case week = "Week", month = "Month", year = "Year"

    struct Numbers {
        /// `change` is in percent, 0 for none.
        let tiles: [(value: String, label: String, change: Int)]
        let distance, climb, speed, ground: Chart
    }

    struct Chart {
        let title, summary: String
        let points: [DSChartPoint]
        var chosen: Int?
        var high = "", low = ""
    }

    var numbers: Numbers {
        switch self {
        case .week: Self.weekNumbers
        case .month: Self.monthNumbers
        case .year: Self.yearNumbers
        }
    }

    private static let weekNumbers = Numbers(
        tiles: [("18.4 km", "Distance", 12), ("5", "Walks", 0), ("3 h 40 min", "Moving time", 0), ("212 m", "Climb", -8)],
        distance: Chart(
            title: "Distance by day", summary: "18.4 km in five walks, most of it on Monday", points: distances(days, [5.1, 2.9, 0, 3.6, 2.6, 4.2]), chosen: 5
        ),
        climb: Chart(
            title: "Climb by week", summary: "212 m this week, 8% less than last week",
            points: climbs([148, 176, 160, 205, 190, 221, 230, 212], "weeks ago", "Last week", "This week")
        ),
        speed: Chart(
            title: "Speed by day", summary: "Between 3.2 and 5.9 km/h", points: speeds(days, [(3.8, 5.2), (4.1, 5.6), nil, (3.2, 4.9), (3.9, 5.1), (4.3, 5.9)]),
            chosen: 5, high: "5.9", low: "3.2"
        ),
        ground: ground("Half of it on paths", [9.2, 5.1, 2.8, 1.3])
    )

    private static let monthNumbers = Numbers(
        tiles: [("42 km", "Distance", -20), ("9", "Walks", 0), ("8 h 25 min", "Moving time", 0), ("538 m", "Climb", -12)],
        distance: Chart(title: "Distance by week", summary: "42 km in nine walks, most of it this week", points: distances(weeks, [7.2, 16.4, 18.4]), chosen: 2),
        climb: Chart(
            title: "Climb by month", summary: "538 m this month, 12% less than last month",
            points: climbs([318, 262, 290, 355, 402, 548, 611, 538], "months ago", "Last month", "This month")
        ),
        speed: Chart(
            title: "Speed by week", summary: "Between 3.2 and 5.9 km/h", points: speeds(weeks, [(3.6, 5.2), (3.4, 5.7), (3.2, 5.9)]), chosen: 2,
            high: "5.9", low: "3.2"
        ),
        ground: ground("Nearly half of it on paths", [19.6, 12.3, 6.9, 3.2])
    )

    private static let yearNumbers = Numbers(
        tiles: [("209.5 km", "Distance", 0), ("47", "Walks", 0), ("41 h 50 min", "Moving time", 0), ("2744 m", "Climb", 0)],
        distance: Chart(
            title: "Distance by month", summary: "209.5 km in 47 walks, most of it in May", points: distances(months, [21.5, 24.8, 30.6, 38.2, 52.4, 42]), chosen: 5
        ),
        climb: Chart(
            title: "Climb by year", summary: "2744 m so far this year, 4120 m in all of last year",
            points: climbs([2860, 3240, 3610, 4120, 2744], "years ago", "Last year", "This year")
        ),
        speed: Chart(
            title: "Speed by month", summary: "Between 3.1 and 6.1 km/h",
            points: speeds(months, [(3.4, 5.3), (3.5, 5.4), (3.3, 5.6), (3.3, 5.8), (3.1, 6.1), (3.2, 5.9)]), chosen: 5, high: "6.1", low: "3.1"
        ),
        ground: ground("Two fifths of it on paths", [88.4, 55.6, 44.2, 21.3])
    )

    private static let days = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
    private static let weeks = ["1", "2–8", "9–15", "16–22", "23–29", "30"]
    private static let months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]

    /// The labels past the last value are still to come.
    private static func distances(_ labels: [String], _ values: [Double]) -> [DSChartPoint] {
        labels.enumerated().map { index, label in
            guard index < values.count else { return DSChartPoint(label, value: nil) }
            return DSChartPoint(label, value: values[index], text: "\(values[index].formatted()) km")
        }
    }

    private static func speeds(_ labels: [String], _ values: [(Double, Double)?]) -> [DSChartPoint] {
        labels.enumerated().map { index, label in
            guard index < values.count, let speed = values[index] else { return DSChartPoint(label, value: nil) }
            return DSChartPoint(label, low: speed.0, high: speed.1, text: "\(speed.0) to \(speed.1) km/h")
        }
    }

    private static func climbs(_ values: [Double], _ ago: String, _ last: String, _ this: String) -> [DSChartPoint] {
        values.enumerated().map { index, value in
            let back = values.count - 1 - index
            return DSChartPoint(back == 0 ? this : back == 1 ? last : "\(back) \(ago)", value: value, text: "\(Int(value)) m")
        }
    }

    private static func ground(_ summary: String, _ values: [Double]) -> Chart {
        Chart(title: "What you walked on", summary: summary, points: distances(["Path", "Street", "Forest", "Beach"], values))
    }
}
