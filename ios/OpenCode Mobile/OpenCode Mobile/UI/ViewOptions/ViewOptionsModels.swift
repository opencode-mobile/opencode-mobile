import Foundation

/// Rows of Home's View options sheet, top to bottom (#1250).
enum HomeViewOptionsRow: String, CaseIterable, Hashable {
    case homeStyle
    case recentWindow
    case sessionRows
    case worktrees
    case shortPaths
    case textSize

    static let rows: [HomeViewOptionsRow] = allCases
}

/// Rows of Session Chat's View options sheet, top to bottom (#1250). Send while working sits
/// under a Composer header and is hidden on a server that cannot steer or queue (v1).
enum SessionChatViewOptionsRow: String, CaseIterable, Hashable {
    case timeline
    case groupTools
    case linkCards
    case textSize
    case sendWhileWorking

    static func rows(supportsFollowUpDelivery: Bool) -> [SessionChatViewOptionsRow] {
        allCases.filter { $0 != .sendWhileWorking || supportsFollowUpDelivery }
    }
}

/// Text shared by the View options sheets and the Settings rows that open them.
enum ViewOptionsText {
    /// Settings › Home subtitle: "Recents · Compact".
    static func homeSummary(style: HomeStyle, rows: HomeSessionRowStyle) -> OpenCodeText {
        .localized("\(style.settingsTitle.resolved) · \(rows.settingsTitle.resolved)")
    }

    /// Send while working subtitle: "Steer · Long-press Send to switch for one message".
    static func followUpSubtitle(_ mode: FollowUpDelivery) -> OpenCodeText {
        let hint: OpenCodeText = "settings.follow_up.long_press_hint"
        return .localized("\(mode.settingsTitle.resolved) · \(hint.resolved)")
    }
}

extension FollowUpDelivery {
    var settingsTitle: OpenCodeText {
        switch self {
        case .steer: "settings.follow_up.steer"
        case .queue: "settings.follow_up.queue"
        }
    }

    var settingsIcon: OpenCodeIcon {
        switch self {
        case .steer: .arrowWarmUp
        case .queue: .arrowUpward
        }
    }
}

extension SessionChatTimelineStyle {
    var settingsTitle: OpenCodeText {
        switch self {
        case .standard: "settings.timeline_style.standard.title"
        case .stepRail: "settings.timeline_style.step_rail.title"
        case .activityCard: "settings.timeline_style.activity_card.title"
        case .minimal: "settings.timeline_style.minimal.title"
        }
    }

    var settingsSubtitle: OpenCodeText {
        switch self {
        case .standard: "settings.timeline_style.standard.subtitle"
        case .stepRail: "settings.timeline_style.step_rail.subtitle"
        case .activityCard: "settings.timeline_style.activity_card.subtitle"
        case .minimal: "settings.timeline_style.minimal.subtitle"
        }
    }
}

extension HomeStyle {
    var settingsTitle: OpenCodeText {
        switch self {
        case .timeLadder: "settings.home_style.time_ladder.title"
        case .recents: "settings.home_style.recents.title"
        }
    }

    var settingsSubtitle: OpenCodeText {
        switch self {
        case .timeLadder: "settings.home_style.time_ladder.subtitle"
        case .recents: "settings.home_style.recents.subtitle"
        }
    }

    /// "Recommended" on Recents, the style Home offers to switch to; the same label the
    /// Timeline Style picker puts on its recommended style.
    var settingsTag: OpenCodeText? {
        switch self {
        case .timeLadder: nil
        case .recents: "session_chat_sheet.timeline_style_picker.recommended"
        }
    }
}

extension HomeSessionRowStyle {
    var settingsTitle: OpenCodeText {
        switch self {
        case .compact: "settings.session_rows.compact.title"
        case .classic: "settings.session_rows.classic.title"
        }
    }

    var settingsSubtitle: OpenCodeText {
        switch self {
        case .compact: "settings.session_rows.compact.subtitle"
        case .classic: "settings.session_rows.classic.subtitle"
        }
    }
}
