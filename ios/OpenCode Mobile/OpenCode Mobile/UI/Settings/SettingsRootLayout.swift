import Foundation

/// A row of the Settings root (#1250).
enum SettingsRootRow: Hashable {
    /// Developer Tools pinned atop Settings (Developer Tools › Show at top of Settings).
    case pinnedDeveloperTools
    case servers
    /// Push notifications for every saved server (#1273).
    case notifications
    /// The active server's agents and their default models (#1278).
    case agents
    case appearance
    case language
    case home
    case sessionChat
    /// On-device dictation (#1347); only where this phone can dictate.
    case speechModels
    case privacySecurity
    case storage
    case sendFeedback
    case gitHubIssue
    case diagnosticLogs
    case whatsNew
    case about
}

/// A section of the Settings root: an optional header and its rows.
struct SettingsRootSection: Hashable {
    let header: OpenCodeText?
    let rows: [SettingsRootRow]
}

/// The Settings root, top to bottom. It holds app-wide options only; how Home and Session Chat
/// show content lives in their View options sheets, which the Home and Session Chat rows open.
enum SettingsRootLayout {
    static func sections(pinDeveloperTools: Bool, speechModels: Bool = false) -> [SettingsRootSection] {
        var sections: [SettingsRootSection] = []
        if pinDeveloperTools {
            sections.append(SettingsRootSection(header: nil, rows: [.pinnedDeveloperTools]))
        }
        sections += [
            SettingsRootSection(header: "settings.section.server", rows: [.servers, .notifications, .agents]),
            SettingsRootSection(
                header: "settings.section.app",
                rows: [.appearance, .language, .home, .sessionChat] + (speechModels ? [.speechModels] : []) + [.privacySecurity]
            ),
            SettingsRootSection(header: "settings.section.data", rows: [.storage]),
            SettingsRootSection(
                header: "settings.section.help",
                rows: [.sendFeedback, .gitHubIssue, .diagnosticLogs, .whatsNew, .about]
            ),
        ]
        return sections
    }

    static func rows(pinDeveloperTools: Bool, speechModels: Bool = false) -> [SettingsRootRow] {
        sections(pinDeveloperTools: pinDeveloperTools, speechModels: speechModels).flatMap(\.rows)
    }
}

/// Where Settings opens (#1250). Home's servers sheet asks for Servers ("Manage in Settings"):
/// the split selects it, compact pushes it over the Settings root so Back returns to the root.
enum SettingsOpening {
    static func route(initialDetail: SettingsDetail?, isSplit: Bool) -> (selected: SettingsDetail, push: SettingsDetail?) {
        let selected = initialDetail ?? .servers
        return (selected, isSplit ? nil : initialDetail)
    }
}
