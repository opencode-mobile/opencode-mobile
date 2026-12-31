import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DataPages {
    /// The components of the `data` group that draw a set of values or a text.
    static let documents: [String: SpecimenPage] = [
        "charts": charts, "renderedMarkdown": renderedMarkdown, "chatMessage": chatMessage, "chatThread": chatThread,
        "pictureOverlay": pictureOverlay, "clampedContent": clampedContent,
    ]

    // MARK: Charts

    private static let charts = SpecimenPage.wide(ownStates: ["empty"], extra: [
        ExtraBlock("bar, none chosen", ExtraItem(isWide: true) { ChartSample(kind: .bar, chosen: .some(nil)) }),
        ExtraBlock("bar, its value shown", ExtraItem(isWide: true) { ChartSample(kind: .bar, showsValue: true) }),
        ExtraBlock("bar, many", ExtraItem(isWide: true) { ChartSample(kind: .bar, points: many, chosen: 29) }),
        ExtraBlock("proportion, more parts than colours", ExtraItem(isWide: true) { ChartSample(kind: .proportion, points: parts) }),
        ExtraBlock("sparkline, gaps", gaps(.skip), gaps(.break), gaps(.mark)),
        ExtraBlock("tone", DSCharts.Tone.allCases.map { tone in ExtraItem(tone.rawValue, isWide: true) { ChartSample(kind: .sparkline, tone: tone) } }),
        ExtraBlock("bar, its highest value in words, and hours not measured", ExtraItem(isWide: true) { ChartSample(kind: .bar, points: unmeasured, chosen: .some(nil), high: "6") }),
        ExtraBlock("empty", empty(.sparkline), empty(.bar), empty(.band), empty(.proportion), empty(.strip)),
    ], settings: [
        ExtraBlock("charts", setting: "color", ["accent", "primary", "text"], isWide: true) {
            VStack {
                ChartSample(kind: .sparkline)
                ChartSample(kind: .bar)
                ChartSample(kind: .band)
            }
        },
        setting("restColor", ["soft", "primary", "border"], .bar), setting("radius", ["none", "xs", "full"], .bar),
        ExtraBlock("barEnds", barEnds("top"), barEnds("both")),
        setting("gap", ["xxs", "sm", "lg"], .bar), setting("stroke", ["thin", "thick"], .sparkline), setting("line", ["straight", "smooth"], .sparkline),
        setting("area", ["none", "fill", "fade"], .sparkline), setting("range", ["full", "padded", "lifted"], .sparkline),
        ExtraBlock("charts", setting: "gapWidth", ["step", "slot"], isWide: true) { ChartSample(kind: .sparkline, points: gappy, gaps: .mark) },
        setting("barWidth", ["fill", "share"], .bar), setting("baseline", ["none", "on", "under"], .bar), setting("zero", ["line", "none"], .bar),
        ExtraBlock("charts", setting: "highColor", ["textMuted", "textSubtle", "textFaint"], isWide: true) { ChartSample(kind: .bar, high: "5.1 km") }, setting("track", ["slim", "regular", "chunky"], .proportion),
        setting("parts", ["mixed", "tints"], .proportion),
    ]) { ChartSample(kind: $0.variant("kind"), isEmpty: $0.state == "empty") }

    private static let many = (0 ..< 30).map { DSChartPoint("\($0 + 1)", value: [3, 0, 5, 2, 4, 1, 6][$0 * 3 % 7]) }
    private static let unmeasured = many.enumerated().map { (12 ..< 16).contains($0) ? DSChartPoint("\($0 + 1)", value: nil, isUnknown: true) : $1 }
    private static let gappy = [38, 52, 44, nil, nil, 74, 69, nil, 88, 80].map { DSChartPoint("", value: $0) }
    private static let parts = ["Path", "Street", "Forest", "Beach", "Bridge", "Steps"].enumerated().map {
        DSChartPoint($1, value: Double(6 - $0), text: "\(6 - $0) km")
    }

    private static func gaps(_ gaps: DSCharts.Gaps) -> ExtraItem {
        ExtraItem(gaps.rawValue, isWide: true) { ChartSample(kind: .sparkline, points: gappy, gaps: gaps) }
    }

    private static func empty(_ kind: DSCharts.Kind) -> ExtraItem { ExtraItem(kind.rawValue, isWide: true) { ChartSample(kind: kind, isEmpty: true) } }

    private static func setting(_ setting: String, _ values: [String], _ kind: DSCharts.Kind) -> ExtraBlock {
        ExtraBlock("charts", setting: setting, values, isWide: true) { ChartSample(kind: kind) }
    }

    private static func barEnds(_ ends: String) -> ExtraItem {
        ExtraItem(ends, isWide: true) { ChartSample(kind: .bar).specimenSettings("charts", ["barEnds": ends, "radius": "sm"]) }
    }

    // MARK: Rendered Markdown

    private static let renderedMarkdown = SpecimenPage.wide(
        extra: ["headings", "lists", "quote", "code", "table", "links", "plain"].map { name in
            ExtraBlock(name, ExtraItem(isWide: true) { MarkdownSample(name) })
        } + [
            ExtraBlock("direction", ExtraItem("rtl", isWide: true) { MarkdownSample(document: rightToLeft) }),
        ],
        settings: [
            markdown("gap", ["none", "sm", "xl"], "headings"), markdown("headingGap", ["none", "sm", "xl"], "headings"),
            markdown("itemGap", ["none", "sm", "xl"], "lists"), markdown("indent", ["lg", "xxl"], "lists"), markdown("marker", ["dot", "dash"], "lists"),
            markdown("markerColor", ["textMuted", "text", "accent"], "lists"), markdown("quote", ["bar", "block"], "quote"),
            markdown("quoteColor", ["textMuted", "text"], "quote"), markdown("inlineCode", ["tonal", "outline", "plain"], "code"),
        ]
    ) { _ in MarkdownSample("default") }

    private static func markdown(_ setting: String, _ values: [String], _ name: String) -> ExtraBlock {
        ExtraBlock("renderedMarkdown", setting: setting, values, isWide: true) { MarkdownSample(name) }
    }

    /// A text that brings its own direction. Its code still runs left to right.
    private static let rightToLeft = DSMarkdownDocument([
        .heading(level: 2, [.text("على طول الميناء")]),
        .paragraph([.text("شغّل "), .code("trail sync"), .text(" قبل أن "), .strong([.text("تبدأ")]), .text(".")]),
        .orderedList(start: 1, [[.text("انزل الدرج")], [.text("اقرع الجرس")]]),
        .blockquote([.text("عد إذا كان المصباح أحمر.")]),
        .codeBlock("trail export harbour-wall --format gpx"),
    ], direction: .rtl)
}

private struct ChartSample: View {
    let kind: DSCharts.Kind
    let tone: DSCharts.Tone
    let gaps: DSCharts.Gaps
    let high: String
    let points: [DSChartPoint]
    let chosen: Int?
    let showsValue: Bool

    /// The sample of the kind, unless there are `points`.
    init(
        kind: DSCharts.Kind, tone: DSCharts.Tone = .auto, points: [DSChartPoint]? = nil, chosen: Int?? = nil, gaps: DSCharts.Gaps = .skip, showsValue: Bool = false,
        high: String = "", isEmpty: Bool = false
    ) {
        self.kind = kind
        self.tone = tone
        self.gaps = gaps
        self.high = high
        self.points = isEmpty ? [] : points ?? Self.samples(kind)
        self.chosen = chosen ?? (kind == .bar || kind == .band ? 5 : nil)
        self.showsValue = showsValue
    }

    var body: some View {
        DSCharts(
            kind, tone: tone, points: points, chosen: chosen, gaps: gaps, showsValue: showsValue, highText: kind == .band ? "5.9" : high, lowText: kind == .band ? "3.2" : "",
            accessibilityLabel: label, summary: "", emptyText: "No walks yet"
        )
    }

    private var label: String {
        switch kind {
        case .sparkline: "Climb"
        case .bar: "Distance by day"
        case .band: "Speed by day"
        case .proportion: "Ground"
        case .strip: "Weather by hour"
        }
    }

    private static let days = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]

    private static func samples(_ kind: DSCharts.Kind) -> [DSChartPoint] {
        switch kind {
        case .sparkline: [38, 52, 44, 61, 58, 74, 69, 88].enumerated().map { DSChartPoint("Week \($0 + 1)", value: $1, text: "\(Int($1)) m") }
        case .bar: zip(days, [5.1, 2.9, 0, 3.6, 2.6, 4.2, nil]).map { day, value in DSChartPoint(day, value: value, text: value.map { "\($0.formatted()) km" } ?? "") }
        case .band:
            zip(days, [(3.8, 5.2), (4.1, 5.6), nil, (3.2, 4.9), (3.9, 5.1), (4.3, 5.9), nil]).map { day, speed in
                DSChartPoint(day, low: speed?.0, high: speed?.1, text: speed.map { "\($0.0) to \($0.1) km/h" } ?? "")
            }
        case .proportion: [("Path", 9.2), ("Street", 5.1), ("Forest", 2.8), ("Beach", 1.3)].map { DSChartPoint($0.0, value: $0.1, text: "\($0.1) km") }
        case .strip:
            (0 ..< 24).map { hour in
                let wet = [6: DSCharts.Tone.warning, 7: .danger, 8: .danger, 9: .warning][hour]
                return DSChartPoint("\(hour):00", value: 1, text: wet == nil ? "Dry" : "Wet", tone: wet ?? .success, isUnknown: hour > 20)
            }
        }
    }
}

private struct MarkdownSample: View {
    let document: Result<DSMarkdownDocument, MarkdownSamples.Missing>

    init(_ name: String) { document = MarkdownSamples.named(name) }
    init(document: DSMarkdownDocument) { self.document = .success(document) }

    var body: some View {
        switch document {
        case let .success(document): DSRenderedMarkdown(document, imageLabel: "Image", words: .sample) { _ in }
        case let .failure(missing): DSText(missing.reason, tone: .danger)
        }
    }
}
