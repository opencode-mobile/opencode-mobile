import Foundation

/// Registry of remote feature flags (OPE-269). One shared snake_case key
/// namespace with Android; keys and bundled defaults must match on both
/// platforms. Feature code reads flags through `FeatureFlags`, never Firebase.
enum FeatureFlag: String, CaseIterable, Sendable {
    case sessionComposerDocked = "session_composer_docked"
    /// iOS only: Android back is the system gesture.
    case wideBackSwipe = "wide_back_swipe"

    var key: String { rawValue }

    /// Keys of removed flags, so Clear All Data still drops their stored overrides.
    static let retiredKeys = ["session_chat_chip_timeline", "push_notifications"]

    var title: String {
        switch self {
        case .sessionComposerDocked: "Docked composer"
        case .wideBackSwipe: "Wide back swipe"
        }
    }

    var flagDescription: String {
        switch self {
        case .sessionComposerDocked: "Session Composer becomes a full-width bar attached to the bottom edge"
        case .wideBackSwipe: "Swipe back from anywhere in the leading half of the screen (iOS 26+)"
        }
    }

    var defaultValue: Bool {
        switch self {
        case .sessionComposerDocked: false
        case .wideBackSwipe: false
        }
    }
}
