import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SessionChatOverflowMenuTests {
    @Test func sections_withArchive_groupsSessionInspectSupportLifecycle() {
        let sections = SessionChatOverflowMenu.sections(supportsArchive: true)

        #expect(sections.map(\.group) == [.session, .inspect, .support, .lifecycle])
        #expect(sections.flatMap(\.items) == [
            .newSession, .forkSession, .renameSession, .moveToWorktree,
            .reviewChanges, .sessionContext, .copySessionID,
            .viewOptions, .reportProblem,
            .archive, .delete,
        ])
    }

    @Test func sections_withoutArchive_leavesDeleteAlone() {
        let lifecycle = SessionChatOverflowMenu.sections(supportsArchive: false).last

        #expect(lifecycle?.group == .lifecycle)
        #expect(lifecycle?.items == [.delete])
    }

    @Test func shortcut_showsTypedCommandOnlyWhileItIsAvailable() {
        let emptySession: [ClientSlashAction] = [.new, .terminal, .files, .mcp]
        let withMessages = emptySession + [.fork]

        #expect(SessionChatOverflowMenu.shortcut(.newSession, visibleSlashActions: emptySession) == "/new")
        #expect(SessionChatOverflowMenu.shortcut(.forkSession, visibleSlashActions: emptySession) == nil)
        #expect(SessionChatOverflowMenu.shortcut(.forkSession, visibleSlashActions: withMessages) == "/fork")
        #expect(SessionChatOverflowMenu.shortcut(.renameSession, visibleSlashActions: withMessages) == nil)
    }

    @Test func flatten_headsTheFirstTwoGroupsAndDividesTheRest() {
        func entry(_ id: String) -> OpenCodeOverflowMenuEntry {
            OpenCodeOverflowMenuEntry(id: id, title: .verbatim(id), icon: nil, action: {})
        }
        let entries = SessionChatOverflowMenu.flatten(
            [
                (group: .session, entries: [entry("new"), entry("fork")]),
                (group: .inspect, entries: [entry("review")]),
                (group: .support, entries: [entry("view")]),
                (group: .lifecycle, entries: [entry("delete")]),
            ],
            followsCallerEntries: false
        )

        #expect(entries.map(\.id) == ["new", "fork", "review", "view", "delete"])
        #expect(entries.map { $0.heading != nil } == [true, false, true, false, false])
        #expect(entries.map(\.dividerAbove) == [false, false, false, true, true])

        let afterCaller = SessionChatOverflowMenu.flatten(
            [(group: .session, entries: [entry("new")])],
            followsCallerEntries: true
        )
        #expect(afterCaller.first?.dividerAbove == true)
        #expect(afterCaller.first?.heading != nil)
    }

    @Test func spokenLabel_readsTheCountButNotTheShortcut() {
        let review = OpenCodeOverflowMenuEntry(
            title: .verbatim("Review changes"),
            icon: nil,
            trailing: .count(3, accessibilityLabel: .verbatim("3 uncommitted files")),
            action: {}
        )
        let new = OpenCodeOverflowMenuEntry(
            title: .verbatim("Start a new session"),
            icon: nil,
            trailing: .shortcut("/new"),
            action: {}
        )

        #expect(review.spokenLabel == "Review changes, 3 uncommitted files")
        #expect(new.spokenLabel == "Start a new session")
    }
}
