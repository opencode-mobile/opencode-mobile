import DesignSystemKit
import Foundation

public enum PlanWords {
    /// Such as "Sat 14 June, 09:30".
    public static func start(_ day: DSDay, _ time: DSTime) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .gmt
        let date = calendar.date(from: DateComponents(year: day.year, month: day.month, day: day.day, hour: time.hour, minute: time.minute)) ?? .distantPast
        let style = Date.VerbatimFormatStyle(
            format: "\(weekday: .abbreviated) \(day: .defaultDigits) \(month: .wide), \(hour: .twoDigits(clock: .twentyFourHour, hourCycle: .zeroBased)):\(minute: .twoDigits)",
            locale: Locale(identifier: "en-GB"), timeZone: .gmt, calendar: calendar
        )
        return date.formatted(style)
    }
}
