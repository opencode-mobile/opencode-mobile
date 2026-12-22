import FactoryKit
import SwiftUI

/// Every worktree of Home's projects, one group per project, with creating and removing one.
struct WorktreesView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var viewModel: WorktreesViewModel
    private let feed: HomeWorktreesFeed
    let homeShowsWorktrees: Bool
    let onOpenSession: (SessionListItem) -> Void

    init(
        feed: HomeWorktreesFeed,
        viewModel: WorktreesViewModel? = nil,
        homeShowsWorktrees: Bool,
        onOpenSession: @escaping (SessionListItem) -> Void
    ) {
        self.feed = feed
        _viewModel = State(initialValue: viewModel ?? Container.makeWorktreesViewModel(feed: feed))
        self.homeShowsWorktrees = homeShowsWorktrees
        self.onOpenSession = onOpenSession
    }

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "worktrees.title",
                subtitle: .verbatim(WorktreesCopy.subtitle(
                    worktrees: viewModel.worktreeCount,
                    projects: viewModel.projectCount
                )),
                leading: .back(action: { dismiss() }),
                // A text action: the icon catalog has no info glyph.
                actions: [.label(title: "settings.about.title", action: { viewModel.openAbout() })],
                showDivider: true
            )
            ScrollView {
                VStack(spacing: 12) {
                    ForEach(viewModel.groups) { group in
                        groupSection(group)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 16)
                .padding(.bottom, 88)
            }
            .openCodeReadableColumn()
        }
        .background(OpenCodeColors.backgroundBase)
        .toolbar(.hidden, for: .navigationBar)
        .overlay(alignment: .bottom) {
            OpenCodeSnackbarHost(
                message: viewModel.snackbar.map(Self.message),
                onDismissed: { viewModel.snackbarShown() },
                onAction: { _ in
                    if case let .failed(_, directory, _, _)? = viewModel.snackbar {
                        viewModel.retry(directory: directory)
                    }
                }
            )
        }
        .onAppear {
            viewModel.homeShowsWorktrees = homeShowsWorktrees
            viewModel.sync()
        }
        .onChange(of: feed.snapshot) { _, _ in viewModel.sync() }
        .onChange(of: viewModel.closeToken) { _, _ in dismiss() }
        .onChange(of: viewModel.sessionToOpen) { _, session in
            guard let session else { return }
            viewModel.consumeSessionToOpen()
            onOpenSession(session)
        }
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.worktrees,
                presentation: ProductAnalytics.Presentation.route
            )
        }
        .openCodeBottomSheet(
            isPresented: Binding(
                get: { viewModel.actions != nil },
                set: { if !$0 { viewModel.dismissActions() } }
            ),
            title: .verbatim(viewModel.actions?.name ?? ""),
            pinnedTop: {
                if let actions = viewModel.actions {
                    // The project and the whole server path, which shows nowhere else on the
                    // screen. No session count: Home loads a window of sessions.
                    VStack(alignment: .leading, spacing: 0) {
                        Text(verbatim: actions.projectName)
                        Text(verbatim: actions.directory)
                            .lineLimit(3)
                            .accessibilityIdentifier("worktreeActionsPath")
                    }
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .openCodeBottomSheetContentInset()
                }
            },
            content: { actionsSheet }
        )
        .openCodeBottomSheet(
            isPresented: Binding(
                get: { viewModel.createForm.isPresented },
                set: { if !$0 { viewModel.dismissCreate() } }
            ),
            title: OpenCodeText(WorktreeCreateCopy.formTitle),
            // Only the base list has somewhere to go back to; the form itself closes.
            leadingAction: viewModel.createForm.state?.basePickerVisible == true
                ? WorktreeCreateSheetChrome.backAction(viewModel.createForm)
                : nil,
            keyboard: WorktreeCreateSheetChrome.keyboard(viewModel.createForm)
        ) {
            WorktreeCreateForm(model: viewModel.createForm) {
                Task { await viewModel.submitCreate() }
            }
        }
        .openCodeBottomSheet(
            isPresented: Binding(
                get: { viewModel.aboutVisible },
                set: { if !$0 { viewModel.dismissAbout() } }
            ),
            title: "worktrees.about.title"
        ) {
            aboutSheet
        }
        .openCodeDialog(
            isPresented: Binding(
                get: { if case .confirm? = viewModel.dialog { true } else { false } },
                set: { if !$0 { viewModel.dismissDialog() } }
            ),
            title: .verbatim(WorktreesCopy.removeTitle(viewModel.dialog)),
            subtitle: .verbatim(WorktreesCopy.removeMessage(viewModel.dialog)),
            primaryOption: OpenCodeDialogOption(
                title: viewModel.dialog?.warnsAboutChanges == true ? "worktrees.remove.confirm_anyway" : "common.remove",
                destructive: true
            ) {
                Task { await viewModel.confirmRemove() }
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") { viewModel.dismissDialog() },
            notes: WorktreesCopy.removeNotes(viewModel.dialog)
        )
        .openCodeDialog(
            isPresented: Binding(
                get: { if case .blocked? = viewModel.dialog { true } else { false } },
                set: { if !$0 { viewModel.dismissDialog() } }
            ),
            title: .verbatim(WorktreesCopy.blockedTitle(viewModel.dialog)),
            subtitle: "worktrees.blocked.message",
            primaryOption: OpenCodeDialogOption(title: "worktrees.blocked.show_session") {
                viewModel.showRunningSession()
            },
            secondaryOption: OpenCodeDialogOption(title: "worktrees.blocked.ok") { viewModel.dismissDialog() }
        )
    }

    /// One project: its row, its worktrees, then "New worktree…". An empty project is the two outer rows.
    private func groupSection(_ group: WorktreesGroupItem) -> some View {
        OpenCodeListGroup(GroupRow.rows(of: group), id: \.id) { row in
            switch row {
            case .project:
                OpenCodeListItem(
                    title: .verbatim(group.displayName),
                    subtitle: "worktrees.main_checkout",
                    captionMark: OpenCodeListItemCaptionMark(icon: .lock, accessibilityLabel: "worktrees.cannot_remove"),
                    startDecorator: .badge(projectBadge(path: group.primaryPath, name: group.displayName))
                )
            case let .worktree(item):
                worktreeRow(item)
            case .newWorktree:
                NewWorktreeRow(
                    availability: group.newWorktree,
                    accessibilityIdentifier: "worktreesNewWorktree:\(group.projectKey)",
                    action: { viewModel.openCreate(projectKey: group.projectKey) }
                )
            }
        }
        .accessibilityIdentifier("worktreesGroup:\(group.projectKey)")
    }

    /// The rows of one project group, in order.
    private enum GroupRow {
        case project
        case worktree(WorktreeRowItem)
        case newWorktree

        var id: String {
            switch self {
            case .project: "project"
            case let .worktree(item): "worktree:\(item.directory)"
            case .newWorktree: "new"
            }
        }

        static func rows(of group: WorktreesGroupItem) -> [GroupRow] {
            [.project] + group.worktrees.map(GroupRow.worktree) + [.newWorktree]
        }
    }

    private func worktreeRow(_ row: WorktreeRowItem) -> some View {
        OpenCodeListItem(
            title: .verbatim(row.name),
            // Unknown until the server answers; the path is in the actions sheet.
            subtitle: row.isRemoving ? nil : row.changeCount.map { .verbatim(WorktreesCopy.changes($0)) },
            status: row.isRemoving
                ? OpenCodeListItemStatus(text: "worktrees.removing", tone: .stale)
                : row.isRunning ? OpenCodeListItemStatus(text: "session_list.status.running", tone: .interactive) : nil,
            enabled: !row.isRemoving,
            startDecorator: .icon(.callSplit),
            action: { viewModel.openActions(directory: row.directory) },
            trailing: {
                if row.isRemoving {
                    ProgressView()
                        .controlSize(.small)
                        .padding(.horizontal, 12)
                } else {
                    OpenCodeButton(
                        variant: .iconCircle(.moreVert, accessibilityLabel: .verbatim(WorktreesCopy.more(row.name))),
                        contrast: .low,
                        action: { viewModel.openActions(directory: row.directory) }
                    )
                }
            }
        )
        .accessibilityIdentifier("worktreeRow:\(row.directory)")
    }

    /// What a worktree is and what removing one does: the screen's former captions.
    private var aboutSheet: some View {
        VStack(alignment: .leading, spacing: 0) {
            OpenCodeFeatureItem(
                icon: .callSplit,
                title: "worktrees.about.copy_title",
                body: "worktrees.about.copy_body"
            )
            OpenCodeFeatureItem(
                icon: .delete,
                title: "worktrees.about.remove_title",
                body: "worktrees.about.remove_body"
            )
        }
        .openCodeBottomSheetContentInset()
        .accessibilityIdentifier("worktreesAbout")
    }

    @ViewBuilder
    private var actionsSheet: some View {
        if let actions = viewModel.actions {
            if actions.canShowOnHome {
                OpenCodeBottomSheetEntry(title: "worktrees.actions.show_on_home", startDecorator: .icon(.list)) {
                    viewModel.showOnHome(directory: actions.directory)
                }
            }
            OpenCodeBottomSheetEntry(title: "worktrees.actions.new_session", startDecorator: .icon(.add)) {
                viewModel.newSessionHere(directory: actions.directory)
            }
            OpenCodeBottomSheetEntry(
                title: "worktrees.actions.remove",
                destructive: true,
                startDecorator: .icon(.delete)
            ) {
                viewModel.requestRemove(directory: actions.directory)
            }
        }
    }

    private static func message(_ snackbar: WorktreesSnackbar) -> OpenCodeSnackbarMessage {
        switch snackbar {
        case let .removed(name, id):
            OpenCodeSnackbarMessage(text: WorktreesCopy.removed(name), id: id)
        case let .failed(name, _, message, id):
            OpenCodeSnackbarMessage(
                text: message.map { WorktreesCopy.removeFailed(name, message: $0) } ?? WorktreesCopy.removeFailedConnection(name),
                variant: .error,
                actionLabel: String(localized: "common.retry", defaultValue: "Retry"),
                id: id
            )
        }
    }
}

/// Worktrees copy; the keys match Android's `worktrees_*` strings.
enum WorktreesCopy {
    static func subtitle(worktrees: Int, projects: Int) -> String {
        let count = String(localized: LocalizedStringResource("worktrees.count", defaultValue: "\(worktrees) worktrees"))
        let projectCount = String(localized: LocalizedStringResource("home.project_count", defaultValue: "\(projects) projects"))
        return String(localized: LocalizedStringResource("worktrees.subtitle", defaultValue: "\(count) · \(projectCount)"))
    }

    static func changed(_ count: Int) -> String {
        String(localized: LocalizedStringResource("worktrees.changed", defaultValue: "\(count) changed"))
    }

    /// A worktree row's subtitle: "3 changed", or "No changes".
    static func changes(_ count: Int) -> String {
        count > 0 ? changed(count) : String(localized: "worktrees.no_changes", defaultValue: "No changes")
    }

    static func more(_ name: String) -> String {
        String(localized: LocalizedStringResource("worktrees.more", defaultValue: "More actions for \(name)"))
    }

    static func removeTitle(_ dialog: WorktreeRemoveDialog?) -> String {
        guard case let .confirm(_, name, _, _, _, _)? = dialog else { return "" }
        return String(localized: LocalizedStringResource("worktrees.remove.title", defaultValue: "Remove worktree “\(name)”?"))
    }

    static func removeMessage(_ dialog: WorktreeRemoveDialog?) -> String {
        guard case let .confirm(directory, _, _, _, _, _)? = dialog else { return "" }
        return String(localized: LocalizedStringResource("worktrees.remove.message", defaultValue: "Deletes \(directory) on the server."))
    }

    static func removeNotes(_ dialog: WorktreeRemoveDialog?) -> [OpenCodeDialogNote] {
        guard case let .confirm(_, _, changeCount, changesUnknown, hasSessions, changesUnchecked)? = dialog else {
            return []
        }
        var notes: [OpenCodeDialogNote] = []
        if let changes = changeCount, changes > 0 {
            notes.append(OpenCodeDialogNote(
                text: OpenCodeText(LocalizedStringResource(
                    "worktrees.remove.changes",
                    defaultValue: "\(changes) uncommitted changes will be lost."
                )),
                tone: .warning
            ))
        } else if changesUnknown {
            notes.append(OpenCodeDialogNote(text: "worktrees.remove.changes_unknown", tone: .warning))
        } else if changesUnchecked {
            notes.append(OpenCodeDialogNote(text: "worktrees.remove.changes_unchecked", tone: .warning))
        }
        if hasSessions {
            notes.append(OpenCodeDialogNote(text: "worktrees.remove.sessions_stay"))
        }
        return notes
    }

    static func blockedTitle(_ dialog: WorktreeRemoveDialog?) -> String {
        guard case let .blocked(name, _)? = dialog else { return "" }
        return String(localized: LocalizedStringResource("worktrees.blocked.title", defaultValue: "Can’t remove “\(name)” yet"))
    }

    static func removed(_ name: String) -> String {
        String(localized: LocalizedStringResource("worktrees.removed", defaultValue: "Removed worktree “\(name)”"))
    }

    static func removeFailed(_ name: String, message: String) -> String {
        String(localized: LocalizedStringResource("worktrees.remove_failed", defaultValue: "Couldn’t remove “\(name)”. \(message)"))
    }

    static func removeFailedConnection(_ name: String) -> String {
        String(localized: LocalizedStringResource(
            "worktrees.remove_failed_connection",
            defaultValue: "Couldn’t remove “\(name)”. Check the connection and try again."
        ))
    }

    /// ⋯ menu subtitle: "N across M projects", None, or nothing before Home listed worktrees.
    static func menuSubtitle(_ snapshot: HomeWorktreesSnapshot) -> String? {
        guard snapshot.worktreesLoaded else { return nil }
        let count = snapshot.worktreeCount
        guard count > 0 else { return String(localized: "worktrees.menu_none", defaultValue: "None") }
        let projects = snapshot.projectsWithWorktrees
        let projectCount = String(localized: LocalizedStringResource("home.project_count", defaultValue: "\(projects) projects"))
        return String(localized: LocalizedStringResource("worktrees.menu_subtitle", defaultValue: "\(count) across \(projectCount)"))
    }
}
