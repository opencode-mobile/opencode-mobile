import Foundation

/// A day without a time zone, so it is the same day everywhere. Its month is a Gregorian one.
public struct DSDay: Hashable, Comparable, Sendable {
    public let year, month, day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public static func < (lhs: DSDay, rhs: DSDay) -> Bool { (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day) }

    /// The day at noon UTC, for the system's own formats and controls. Read it back with a calendar in UTC.
    var date: Date { Self.calendar.date(from: DateComponents(year: year, month: month, day: day, hour: 12)) ?? .distantPast }

    init(_ date: Date) {
        let parts = Self.calendar.dateComponents([.year, .month, .day], from: date)
        self.init(year: parts.year ?? 1, month: parts.month ?? 1, day: parts.day ?? 1)
    }

    /// Today where the person is.
    static var now: DSDay {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        let parts = calendar.dateComponents([.year, .month, .day], from: .now)
        return DSDay(year: parts.year ?? 1, month: parts.month ?? 1, day: parts.day ?? 1)
    }

    /// The system's word for today.
    static func today(_ locale: Locale) -> String {
        let format = RelativeDateTimeFormatter()
        format.locale = locale
        format.dateTimeStyle = .named
        return format.localizedString(from: DateComponents(day: 0))
    }

    static let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .gmt
        return calendar
    }()

    /// The first day of its week is that of the locale.
    static func calendar(_ locale: Locale) -> Calendar {
        var calendar = calendar
        calendar.locale = locale
        return calendar
    }

    func adding(days: Int) -> DSDay { Self.calendar.date(byAdding: .day, value: days, to: date).map(DSDay.init) ?? self }
    /// The same day `months` on, or the last one of a shorter month.
    func adding(months: Int) -> DSDay { Self.calendar.date(byAdding: .month, value: months, to: date).map(DSDay.init) ?? self }

    var firstOfMonth: DSDay { DSDay(year: year, month: month, day: 1) }
    var lastOfMonth: DSDay { firstOfMonth.adding(months: 1).adding(days: -1) }
    func isInMonth(of other: DSDay) -> Bool { year == other.year && month == other.month }

    /// How many days after the first one of its week it is.
    func placeInWeek(_ locale: Locale) -> Int {
        let calendar = Self.calendar(locale)
        return (calendar.component(.weekday, from: date) - calendar.firstWeekday + 7) % 7
    }

    /// Its month is a Gregorian one, also where the locale has another calendar.
    func formatted(_ locale: Locale, _ parts: (Date.FormatStyle) -> Date.FormatStyle) -> String {
        date.formatted(parts(Date.FormatStyle(locale: locale, calendar: Self.calendar(locale), timeZone: .gmt)))
    }
}

/// A time of day without a time zone.
public struct DSTime: Hashable, Sendable {
    public let hour, minute: Int

    public init(hour: Int, minute: Int) {
        self.hour = hour
        self.minute = minute
    }
}
