import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension InputsPages {
    /// The system draws a day and a time and takes only some settings. Only the month of a `range` has them all.
    static let dates: [String: SpecimenPage] = [
        "dateTimePicker": .wide(extra: [
            ExtraBlock("min and max", ExtraItem(isWide: true) { DateSample(min: june(10), max: june(26)) }),
            ExtraBlock("range, over two months", ExtraItem(isWide: true) {
                DateSample(kind: .range, value: june(27), end: DSDay(year: 2025, month: 7, day: 3))
            }),
            ExtraBlock("locale", locale("en-US", .date), locale("de-DE", .date), locale("en-US", .time)),
        ], settings: [
            ExtraBlock("dateTimePicker", setting: "color", ["accent", "primary"], isWide: true) { DateSample() },
            ExtraBlock("color, range", range("color", "accent"), range("color", "primary")),
            ExtraBlock("selection", range("selection", "fill"), range("selection", "outline"), systems("fill. iOS always fills the day of a date.")),
            ExtraBlock("today", range("today", "text"), range("today", "outline"), range("today", "dot"), systems("text. iOS always tints today of a date.")),
            ExtraBlock("radius", range("radius", "none"), range("radius", "sm"), range("radius", "full"), systems("full. iOS always draws a circle for a date.")),
            ExtraBlock("rangeFill", range("rangeFill", "accentSoft"), range("rangeFill", "sunken")),
            ExtraBlock("titleText", range("titleText", "heading"), systems("bodyStrong. iOS takes only the font family for a date.")),
        ]) { DateSample(kind: $0.variant("kind")) },
    ]

    private static func locale(_ id: String, _ kind: DSDateAndTimePicker.Kind) -> ExtraItem {
        ExtraItem("\(id), \(kind.rawValue)", isWide: true) { DateSample(kind: kind, locale: id) }
    }

    private static func range(_ setting: String, _ value: String) -> ExtraItem {
        ExtraItem("\(value), range", isWide: true) { DateSample(kind: .range).specimenSettings("dateTimePicker", [setting: value]) }
    }

    private static func systems(_ caption: String) -> ExtraItem { ExtraItem(caption, isWide: true) { DateSample() } }
}

private func june(_ day: Int) -> DSDay { DSDay(year: 2025, month: 6, day: day) }

private struct DateSample: View {
    let kind: DSDateAndTimePicker.Kind
    let min, max: DSDay?
    let locale: Locale
    @SpecimenValue private var value: DSDay
    @SpecimenValue private var end: DSDay?
    @SpecimenValue private var time = DSTime(hour: 9, minute: 30)

    init(kind: DSDateAndTimePicker.Kind = .date, value: DSDay = june(14), end: DSDay = june(19), min: DSDay? = nil, max: DSDay? = nil, locale: String = "en-GB") {
        self.kind = kind
        self.min = min
        self.max = max
        self.locale = Locale(identifier: locale)
        _value = SpecimenValue(wrappedValue: value)
        _end = SpecimenValue(wrappedValue: end)
    }

    var body: some View {
        if kind == .range {
            DSDateAndTimePicker(value: $value, end: $end, min: min, max: max, today: june(12), locale: locale, accessibilityLabel: "Days", words: .sample)
        } else {
            DSDateAndTimePicker(value: $value, time: $time, kind: kind, min: min, max: max, minuteStep: 5, locale: locale, accessibilityLabel: "Day", words: .sample)
        }
    }
}
