import Foundation

/// One entry of Session Chat's ⋯ menu for a created session.
nonisolated enum SessionOverflowItem: String, Sendable, Equatable, CaseIterable {
    case newSession
    case forkSession
    case renameSession
    case moveToWorktree
    case reviewChanges
    case sessionContext
    case copySessionID
    case viewOptions
    case reportProblem
    case archive
    case delete
}

/// A group of the ⋯ menu: the first two carry a heading, the others start after a divider.
nonisolated enum SessionOverflowGroup: Sendable, Equatable {
    case session
    case inspect
    case support
    case lifecycle

    var heading: LocalizedStringResource? {
        switch self {
        case .session: "session_chat.menu.section.session"
        case .inspect: "session_chat.menu.section.inspect"
        case .support, .lifecycle: nil
        }
    }
}

nonisolated struct SessionOverflowSection: Sendable, Equatable {
    let group: SessionOverflowGroup
    let items: [SessionOverflowItem]
}

enum SessionChatOverflowMenu {
    /// The menu's groups in order. Archive shows only when the server supports it.
    static func sections(supportsArchive: Bool) -> [SessionOverflowSection] {
        [
            SessionOverflowSection(group: .session, items: [.newSession, .forkSession, .renameSession, .moveToWorktree]),
            SessionOverflowSection(group: .inspect, items: [.reviewChanges, .sessionContext, .copySessionID]),
            SessionOverflowSection(group: .support, items: [.viewOptions, .reportProblem]),
            SessionOverflowSection(group: .lifecycle, items: supportsArchive ? [.archive, .delete] : [.delete]),
        ]
    }

    /// The typed command an item shares with the Commands sheet, when that command is available now.
    static func shortcut(_ item: SessionOverflowItem, visibleSlashActions: [ClientSlashAction]) -> String? {
        let action: ClientSlashAction
        switch item {
        case .newSession: action = .new
        case .forkSession: action = .fork
        default: return nil
        }
        return visibleSlashActions.contains(action) ? "/\(action.command)" : nil
    }

    /// Flattens grouped entries: each group's first entry carries its heading, or a divider for a
    /// group without one. The first group starts after a divider only when it follows caller entries.
    static func flatten(
        _ sections: [(group: SessionOverflowGroup, entries: [OpenCodeOverflowMenuEntry])],
        followsCallerEntries: Bool
    ) -> [OpenCodeOverflowMenuEntry] {
        sections.enumerated().flatMap { sectionIndex, section in
            section.entries.enumerated().map { index, entry in
                guard index == 0 else { return entry }
                let heading = section.group.heading.map(OpenCodeText.init)
                let divider = sectionIndex == 0 ? followsCallerEntries : heading == nil
                return entry.startingGroup(heading: heading, dividerAbove: divider)
            }
        }
    }
}
