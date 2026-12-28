import DesignSystemKit
import Foundation

/// The screens this playground draws, opened with `-dsPage screen:<id>`. What they are called and which group they are in is
/// in `ScreenList`.
public enum SampleScreen: String, CaseIterable, Identifiable, Sendable {
    case signIn, home, route, stats, guide, walks, plan, settings, offline, photos, verify, saved, overlays
    case refHex
    case refLinear, refLinearReviews, refLinearIssues, refLinearInbox, refLinearHome
    case refSpotify, refSpotifySearch, refSpotifyHome
    case refWise, refWiseRecipients, refWiseHome, refWiseCurrency, refWiseInterest

    public var id: String { rawValue }
}

/// Every sample screen of the spec, in groups: those of the invented app, and those that follow the app of a style.
public struct ScreenList: Sendable {
    public struct Screen: Decodable, Identifiable, Equatable, Sendable {
        public let id, title, group: String
        private let wide, webOnly: Bool?
        /// The other screens are drawn at the size of a phone in any window.
        public var hasWideForm: Bool { wide ?? false }
        /// Only the web draws it.
        public var isWebOnly: Bool { webOnly ?? false }
    }

    public struct Group: Identifiable, Equatable, Sendable {
        /// `generic`, or the id of a style.
        public let id: String
        public let name: String
        public let screens: [Screen]

        public var spoken: String { "\(name), \(screens.count) \(screens.count == 1 ? "screen" : "screens")" }

        /// Says what is missing here.
        public var webOnlyNote: String? {
            let missing = screens.filter(\.isWebOnly).count
            guard missing > 0 else { return nil }
            if missing == screens.count { return "These screens are drawn on the web only." }
            return missing == 1 ? "1 more screen is drawn on the web only" : "\(missing) more screens are drawn on the web only"
        }
    }

    public static let generic = "generic"

    /// Generic first, then the styles in their order. A style without screens has none.
    public let groups: [Group]

    public init(_ library: DSLibrary = .shared) throws {
        try self.init(DSLibrary.screens(), styles: library.styles.map { ($0.id, $0.name) })
    }

    init(_ data: Data, styles: [(id: String, name: String)]) throws {
        struct File: Decodable { let screens: [Screen] }
        let screens = try JSONDecoder().decode(File.self, from: data).screens
        groups = ([(id: Self.generic, name: "Generic")] + styles).compactMap { id, name in
            let own = screens.filter { $0.group == id }
            return own.isEmpty ? nil : Group(id: id, name: name, screens: own)
        }
    }

    public func screen(_ id: String) -> Screen? { groups.lazy.flatMap(\.screens).first { $0.id == id } }
}
