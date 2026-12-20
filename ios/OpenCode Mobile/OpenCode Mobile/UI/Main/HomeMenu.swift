import Foundation

/// Home's top-bar ⋯ menu. Feature entries come first, in the order given;
/// Settings always closes the menu, after a divider when anything sits above it.
enum HomeMenu {
    static let settingsID = "homeMenuSettings"
    static let archivedSessionsID = "homeMenuArchivedSessions"
    static let markAllAsReadID = "homeMenuMarkAllAsRead"
    static let viewOptionsID = "homeMenuViewOptions"

    static func entries(
        features: [OpenCodeOverflowMenuEntry],
        openSettings: @escaping () -> Void
    ) -> [OpenCodeOverflowMenuEntry] {
        features + [
            OpenCodeOverflowMenuEntry(
                id: settingsID,
                title: "common.settings",
                icon: .settings,
                dividerAbove: !features.isEmpty,
                accessibilityIdentifier: settingsID,
                action: openSettings
            ),
        ]
    }

    /// Opens Home's View options sheet (#1250); the last feature entry, after Worktrees.
    static func viewOptionsEntry(action: @escaping () -> Void) -> OpenCodeOverflowMenuEntry {
        OpenCodeOverflowMenuEntry(
            id: viewOptionsID,
            title: "view_options.title",
            icon: .list,
            accessibilityIdentifier: viewOptionsID,
            action: action
        )
    }
}
