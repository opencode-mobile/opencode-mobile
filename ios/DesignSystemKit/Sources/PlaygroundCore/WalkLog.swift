import Foundation

/// The walks of the `walks` screen. They sort by their numbers and days, not by the words shown for them.
public struct WalkLog: Equatable, Sendable {
    public struct Walk: Equatable, Sendable {
        public let name: String
        public let month, day: Int
        public let kilometres: Double
        public let minutes, metres: Int

        public var speed: Double { kilometres / Double(minutes) * 60 }

        /// The words of each column.
        public var cells: [String] {
            [
                name, "\(day) \(month == 6 ? "Jun" : "May")", "\(Self.decimal(kilometres)) km",
                minutes < 60 ? "\(minutes) min" : "\(minutes / 60) h" + (minutes % 60 == 0 ? "" : " \(minutes % 60) min"),
                "\(metres) m", "\(Self.decimal(speed)) km/h",
            ]
        }

        fileprivate static func decimal(_ number: Double) -> String { number.formatted(.number.precision(.fractionLength(1)).locale(Locale(identifier: "en-GB"))) }

        fileprivate func comesBefore(_ other: Walk, by column: Int) -> Bool {
            switch column {
            case 0: name < other.name
            case 1: (month, day) < (other.month, other.day)
            case 2: kilometres < other.kilometres
            case 3: minutes < other.minutes
            case 4: metres < other.metres
            default: speed < other.speed
            }
        }
    }

    public static let columns = ["Walk", "Date", "Distance", "Time", "Climb", "Speed"]

    public static var total: String { "\(all.count) walks, \(Walk.decimal(all.map(\.kilometres).reduce(0, +))) km" }

    public static func sorted(by column: Int, isDescending: Bool) -> [Walk] {
        all.sorted { isDescending ? $1.comesBefore($0, by: column) : $0.comesBefore($1, by: column) }
    }

    private static let all: [Walk] = [
        ("Morning walk", 6, 14, 4.2, 52, 38), ("Bakery and back", 6, 13, 2.6, 31, 12), ("River bend", 6, 12, 3.6, 43, 25),
        ("Canal at dusk", 6, 10, 2.9, 36, 9), ("Hill path", 6, 9, 5.1, 80, 128), ("Old town loop", 6, 7, 6.8, 110, 74),
        ("Harbour and back", 6, 5, 2.9, 35, 8), ("Lake shore", 6, 3, 4.4, 55, 21), ("Lighthouse road", 6, 1, 7.2, 120, 96),
        ("Pine ridge", 5, 31, 8.3, 151, 240), ("Market round", 5, 29, 1.9, 26, 6), ("Two bridges", 5, 27, 3.8, 47, 18),
        ("Orchard lane", 5, 25, 5.6, 71, 63), ("Long way home", 5, 24, 9.4, 136, 87), ("Mill pond", 5, 22, 2.2, 29, 11),
        ("North beach", 5, 20, 6.1, 88, 15),
    ].map { Walk(name: $0.0, month: $0.1, day: $0.2, kilometres: $0.3, minutes: $0.4, metres: $0.5) }
}
